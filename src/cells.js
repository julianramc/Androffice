// sdkjs draws sheets and slides on a canvas that isn't there after some commands; its gradients have to be
window["eoCanvas"] = function () {
	var canvas = document.createElement("canvas").getContext("2d"), gradient = { addColorStop: function () {} };
	["createLinearGradient", "createRadialGradient"].forEach(function (name) {
		Object.getPrototypeOf(canvas)[name] = function () { return gradient; };
	});
};

// What spreadsheets do with their data beyond sorting and filtering by values: filters by
// condition, lists and limits for cells, formats by value, sparklines, pivot tables and the colors
// of the sheets' tabs. All of it is sdkjs' own; this file gives the app plain commands for it.
//
// It runs before engine.js, whose spreadsheetEngine calls it with what the commands share:
//   view(): the sheet shown (WorksheetView), edit(fn): fn as a command that changes the sheet,
//   warn(id): tells the user, colorHex(color), ascColor(hex), filterAtCell(), filterOptions(filter)
window["eoCells"] = function (engine, api, shared) {
	window["eoCanvas"]();
	var view = shared.view, edit = shared.edit, warn = shared.warn;
	// Warnings of this file, as positive numbers (sdkjs' own ids are negative; 1 is engine.js')
	var LIST_TOO_LONG = 2, NO_PLACE = 3, NO_HEADINGS = 4, OVER_CELLS = 5, COMMA_IN_LIST = 6;
	// Longer lists typed into a cell's limits make files that Excel repairs
	var MAX_LIST = 255;

	function model() { return view().model; }
	function selected() { return model().selectionRange.getLast(); }
	function activeCell() { return model().selectionRange.activeCell; }
	function names(map) {
		var result = {};
		Object.keys(map).forEach(function (name) { result[map[name]] = name; });
		return result;
	}

	// ---------------------------------------------------------------------------------
	// Values typed for conditions, limits and formats, as the region writes them. sdkjs takes numbers
	// and formulas for these with a decimal point, whatever the region; dates it knows by itself.

	var NAMES = function () { return AscCommonExcel.cFormulaFunctionToLocale; };
	// A formula ("=...") with its numbers' decimal sign changed; as it is if it has a mistake
	function withSign(formula, regionFrom, regionTo) {
		var parsed = new AscCommonExcel.parserFormula(formula.slice(1), null, model());
		return parsed.parse(true, regionFrom) ? "=" + parsed.assembleLocale(NAMES(), regionTo) : formula;
	}
	function decimalSign() { return AscCommon.g_oDefaultCultureInfo.NumberDecimalSeparator; }
	// What sdkjs takes for text
	function typed(text) {
		text = String(text === undefined || text === null ? "" : text);
		if (text.charAt(0) === "=")
			return withSign(engine["localFormula"](text), true, false);
		return decimalSign() === "," && /^[-+]?\d*,\d+$/.test(text) ? text.replace(",", ".") : text;
	}
	// What was typed for a value of sdkjs: a number or a text in quotes without its "="
	function shown(value) {
		var text = String(value === undefined || value === null ? "" : value);
		var plain = /^=?([-+]?\d*[.,]?\d+(?:[eE][-+]?\d+)?)$/.exec(text), quoted = /^="((?:[^"]|"")*)"$/.exec(text);
		if (plain)
			return plain[1].replace(".", decimalSign());
		if (quoted)
			return quoted[1].replace(/""/g, "\"");
		return text.charAt(0) === "=" ? withSign(text, false, true) : text;
	}

	// ---------------------------------------------------------------------------------
	// The colors of tabs

	// Of the sheet at index: "RRGGBB" or ""
	engine["tabColor"] = function (index) {
		return shared.colorHex(api.asc_getWorksheetTabColor(index));
	};
	engine["setTabColor"] = edit(function (index, hex) {
		api.asc_setWorksheetTabColor(hex ? shared.ascColor(hex) : null, [index]);
	});

	// ---------------------------------------------------------------------------------
	// Filters by condition

	var FILTERS = {
		"equals": 1, "greater": 2, "greaterEqual": 3, "less": 4, "lessEqual": 5, "notEquals": 6,
		"begins": 7, "notBegins": 8, "ends": 9, "notEnds": 10, "contains": 11, "notContains": 12
	};
	var FILTER_NAMES = names(FILTERS);
	var DYNAMIC = Asc.c_oAscDynamicAutoFilter;
	var DYNAMIC_NAMES = names(DYNAMIC);

	// Whether most of a column's values are numbers, and whether those are dates
	function columnKind(filter) {
		var sheet = model(), col = filter.ref.c1 + filter.colId, numbers = 0, texts = 0, dates = 0;
		for (var row = filter.ref.r1 + 1; row <= Math.min(filter.ref.r2, filter.ref.r1 + 200); ++row) {
			var cell = sheet.getRange3(row, col, row, col);
			if (cell.isNullText())
				continue;
			if (cell.getType() !== AscCommon.CellValueType.Number) {
				++texts;
				continue;
			}
			++numbers;
			if (cell.getNumFormat().isDateTimeFormat())
				++dates;
		}
		return numbers <= texts ? "text" : dates * 2 > numbers ? "date" : "number";
	}
	// The condition of the active cell's column: {kind: text, number or date, and, first, second:
	// {op, value}, top: {count, percent, bottom}, dynamic: a name of Asc.c_oAscDynamicAutoFilter};
	// null without a filter there
	// Cells are compared with numbers, dates too
	function filterValue(text) {
		var parsed = AscCommon.g_oFormatParser.parse(String(text));
		return parsed ? String(parsed.value) : String(text);
	}
	// sdkjs gives dates with the month first in all regions: the number the filter has instead
	function dateNumbers(filter) {
		var model = view().model, autoFilter = filter.id === null ? model.AutoFilter : model.TableParts[filter.id].AutoFilter;
		var column = autoFilter.getFilterColumn(filter.colId, true), set = column && column.CustomFiltersObj;
		return (set && set.CustomFilters || []).map(function (condition) { return condition.Val; });
	}
	function shownFilterValue(value, kind) {
		if (kind === "date" && isFinite(value) && String(value) !== "") {
			var date = AscCommon.oNumFormatCache.get(AscCommon.getShortDateFormat()).format(parseFloat(value));
			return date && date[0] ? date.map(function (part) { return part.text; }).join("") : String(value);
		}
		return shown(value);
	}
	engine["getFilterCondition"] = function () {
		var filter = shared.filterAtCell();
		if (!filter)
			return JSON.stringify(null);
		var object = shared.filterOptions(filter).asc_getFilterObj(), set = object.asc_getFilter();
		var result = { "kind": columnKind(filter), "and": true, "first": null, "second": null, "top": null, "dynamic": null };
		var numbers = result["kind"] === "date" ? dateNumbers(filter) : [];
		switch (object.asc_getType()) {
			case Asc.c_oAscAutoFilterTypes.CustomFilters:
				var conditions = (set.asc_getCustomFilters() || []).map(function (item, index) {
					var number = numbers[index], isNumber = number !== undefined && number !== null && String(number) !== "" && isFinite(number);
					return { "op": FILTER_NAMES[item.asc_getOperator()] || "equals", "value": shownFilterValue(isNumber ? number : item.asc_getVal(), result["kind"]) };
				});
				result["and"] = !!set.asc_getAnd();
				result["first"] = conditions[0] || null;
				result["second"] = conditions[1] || null;
				break;
			case Asc.c_oAscAutoFilterTypes.Top10:
				result["top"] = { "count": set.asc_getVal(), "percent": !!set.asc_getPercent(), "bottom": set.asc_getTop() === false };
				break;
			case Asc.c_oAscAutoFilterTypes.DynamicFilter:
				result["dynamic"] = DYNAMIC_NAMES[set.asc_getType()] || null;
				break;
		}
		return JSON.stringify(result);
	};
	function applyFilter(type, set) {
		var filter = shared.filterAtCell();
		if (!filter)
			return;
		var options = shared.filterOptions(filter), object = options.asc_getFilterObj();
		object.asc_setType(type);
		object.asc_setFilter(set);
		api.asc_applyAutoFilter(options);
	}
	// As getFilterCondition gives it, with one of first (and second), top or dynamic
	engine["setFilterCondition"] = edit(function (condition) {
		if (condition["top"]) {
			var top = new Asc.Top10();
			top.asc_setVal(condition["top"]["count"]);
			top.asc_setPercent(!!condition["top"]["percent"]);
			top.asc_setTop(!condition["top"]["bottom"]);
			applyFilter(Asc.c_oAscAutoFilterTypes.Top10, top);
		} else if (condition["dynamic"]) {
			var dynamic = new Asc.DynamicFilter();
			dynamic.asc_setType(DYNAMIC[condition["dynamic"]]);
			applyFilter(Asc.c_oAscAutoFilterTypes.DynamicFilter, dynamic);
		} else {
			var custom = new Asc.CustomFilters();
			custom.asc_setAnd(!!condition["and"]);
			custom.asc_setCustomFilters([condition["first"], condition["second"]].filter(Boolean).map(function (item) {
				var one = new Asc.CustomFilter();
				one.asc_setOperator(FILTERS[item["op"]]);
				var isText = /ontains|egins|nds/.test(item["op"]);
				one.asc_setVal(isText ? item["value"] : filterValue(item["value"]));
				return one;
			}));
			applyFilter(Asc.c_oAscAutoFilterTypes.CustomFilters, custom);
		}
	});

	// ---------------------------------------------------------------------------------
	// Lists and limits for cells (data validation)

	var LIMITS = Asc.EDataValidationType;
	var LIMIT_TYPES = { "none": LIMITS.None, "custom": LIMITS.Custom, "date": LIMITS.Date, "decimal": LIMITS.Decimal,
		"list": LIMITS.List, "length": LIMITS.TextLength, "time": LIMITS.Time, "whole": LIMITS.Whole };
	var LIMIT_NAMES = names(LIMIT_TYPES);
	var LIMIT_OPS = { "between": 0, "notBetween": 1, "equals": 2, "notEquals": 3, "less": 4, "lessEqual": 5, "greater": 6, "greaterEqual": 7 };
	var LIMIT_OP_NAMES = names(LIMIT_OPS);

	function validationAt(cell) {
		return model().getDataValidation(cell.col, cell.row);
	}
	function choicesOf(validation) {
		var list = validation && validation.isListValues() ? validation.getListValues(model()) : null;
		return list && list[0] || null;
	}
	// Files separate a typed list with commas, whatever the region: its numbers have a point there
	function shownChoice(value) { return /^[-+]?\d*\.\d+$/.test(value) ? shown(value) : value; }
	// Whether the active cell has a list to choose from
	engine["hasChoices"] = function () {
		var validation = validationAt(activeCell());
		return !!validation && validation.isListValues();
	};
	engine["getChoices"] = function () {
		return JSON.stringify((choicesOf(validationAt(activeCell())) || []).map(shownChoice));
	};
	// The limits of the selected cells: {type (LIMIT_TYPES), op (LIMIT_OPS), value1, value2, values
	// (a typed list), blank, prompt, promptText, error, errorText, stop, mixed: the cells don't have the same}
	engine["getLimits"] = function () {
		var props = api.asc_getDataValidationProps(), mixed = typeof props === "number";
		if (mixed)
			props = api.asc_getDataValidationProps(null);
		var first = props.asc_getFormula1(), second = props.asc_getFormula2();
		var value1 = first ? shown(first.asc_getValue()) : "", type = LIMIT_NAMES[props.asc_getType()] || "none";
		return JSON.stringify({
			"type": type, "op": LIMIT_OP_NAMES[props.asc_getOperator()] || "between",
			"value1": value1, "value2": second ? shown(second.asc_getValue()) : "",
			"values": type === "list" && value1.charAt(0) !== "=" ? value1.split(AscCommon.FormulaSeparators.functionArgumentSeparator)
				.map(function (value) { return shownChoice(value.trim()); }) : [],
			"blank": !!props.asc_getAllowBlank(),
			"prompt": props.asc_getPromptTitle() || "", "promptText": props.asc_getPrompt() || "",
			"error": props.asc_getErrorTitle() || "", "errorText": props.asc_getError() || "",
			"stop": props.asc_getErrorStyle() === Asc.EDataValidationErrorStyle.Stop,
			"mixed": mixed
		});
	};
	engine["setLimits"] = edit(function (limits) {
		var props = new AscCommonExcel.CDataValidation();
		var type = limits["type"] || "none", value1 = typed(limits["value1"]), value2 = typed(limits["value2"]);
		function formula(text) {
			var result = new Asc.CDataFormula();
			result.asc_setValue(text);
			return result;
		}
		if (type === "list" && limits["values"] && limits["values"].length) {
			var values = limits["values"].map(typed);
			if (values.some(function (value) { return value.indexOf(",") >= 0; })) {
				warn(COMMA_IN_LIST);
				return;
			}
			value1 = values.join(AscCommon.FormulaSeparators.functionArgumentSeparator);
			if (value1.length > MAX_LIST) {
				warn(LIST_TOO_LONG);
				return;
			}
			// sdkjs doubles quotes only in a text that begins with one
			if (value1.charAt(0) !== '"')
				value1 = value1.replace(/"/g, '""');
		}
		props.asc_setType(LIMIT_TYPES[type]);
		props.asc_setOperator(LIMIT_OPS[limits["op"]] || 0);
		props.asc_setFormula1(type === "none" ? null : formula(value1));
		props.asc_setFormula2(value2 && (limits["op"] === "between" || limits["op"] === "notBetween") ? formula(value2) : null);
		props.asc_setAllowBlank(limits["blank"] !== false);
		props.asc_setShowDropDown(false);
		props.asc_setPromptTitle(limits["prompt"] || null);
		props.asc_setPrompt(limits["promptText"] || null);
		props.asc_setShowInputMessage(!!(limits["prompt"] || limits["promptText"]));
		props.asc_setErrorTitle(limits["error"] || null);
		props.asc_setError(limits["errorText"] || null);
		props.asc_setShowErrorMessage(type !== "none");
		props.asc_setErrorStyle(limits["stop"] === false ? Asc.EDataValidationErrorStyle.Warning : Asc.EDataValidationErrorStyle.Stop);
		if (type !== "none") {
			var error = props.asc_checkValid();
			if (error !== Asc.c_oAscError.ID.No) {
				warn(error);
				return;
			}
		}
		api.asc_setDataValidation(props);
	});
	// Why what was typed was refused by a cell's limits, once: {title, text} or null
	var refusal = null;
	// Whether the active cell takes a text (as sdkjs' fragments). sdkjs asks this in its cell editor
	// (saveValueCallback of WorksheetView.openCellEditor), which isn't open here.
	engine["takesText"] = function (fragments) {
		var place = activeCell(), sheet = model(), validation = validationAt(place), wrong = false, taken = true, cell;
		var text = AscCommonExcel.getFragmentsText(fragments);
		if (!validation || validation.asc_getErrorStyle() !== Asc.EDataValidationErrorStyle.Stop || validation.asc_getAllowBlank() && text === "")
			return true;
		AscFormat.ExecuteNoHistory(function () {
			cell = sheet.getCellForValidation(place.row, place.col, fragments, view()._isFormula(fragments) ? text : null, function (ok) { wrong = !ok; });
		}, null, []);
		// A mistake in a formula is told when it is entered
		if (wrong || !cell)
			return true;
		function check() {
			taken = !!validation.checkValue(cell, sheet);
		}
		if (validation.asc_getType() === LIMITS.Custom) {
			// Its formula reads the cell itself: it has the text meanwhile
			sheet.getRange3(place.row, place.col, place.row, place.col)._foreach(function (real) {
				var before = real.getValueData();
				real._setValueData(cell.getValueData().value);
				try {
					check();
				} finally {
					real._setValueData(before.value);
				}
			});
		} else {
			check();
		}
		if (!taken)
			refusal = { "title": validation.asc_getErrorTitle() || "", "text": validation.asc_getError() || "" };
		return taken;
	};
	engine["takeRefusal"] = function () {
		var result = refusal;
		refusal = null;
		return result;
	};
	// The message a cell shows when it is selected: {title, text} or null
	engine["cellPrompt"] = function () {
		var validation = validationAt(activeCell());
		if (!validation || !validation.asc_getShowInputMessage() || !(validation.asc_getPromptTitle() || validation.asc_getPrompt()))
			return null;
		return { "title": validation.asc_getPromptTitle() || "", "text": validation.asc_getPrompt() || "" };
	};

	// ---------------------------------------------------------------------------------
	// Formats by value (conditional formatting)

	var RULES = Asc.c_oAscCFType, RULE_NAMES = names(RULES);
	var OPERATORS = Asc.c_oAscCFOperator, RULE_OPS = {
		"equals": OPERATORS["equal"], "notEquals": OPERATORS["notEqual"], "greater": OPERATORS["greaterThan"], "less": OPERATORS["lessThan"],
		"greaterEqual": OPERATORS["greaterThanOrEqual"], "lessEqual": OPERATORS["lessThanOrEqual"],
		"between": OPERATORS["between"], "notBetween": OPERATORS["notBetween"]
	};
	var RULE_OP_NAMES = names(RULE_OPS);
	var PRESETS = Asc.c_oAscCFRuleTypeSettings;

	function rgbHex(rgb) {
		return rgb === undefined || rgb === null ? "" : ("00000" + rgb.toString(16)).slice(-6).toUpperCase();
	}
	function modelColorHex(color) {
		return color && color.getRgb ? rgbHex(color.getRgb() & 0xFFFFFF) : "";
	}
	// sdkjs' own presets, to choose from: {bars: [{color, gradient}], scales: [[color, …] from the
	// highest value], icons: [number of icons]}
	engine["getRulePresets"] = function () {
		var presets = api.asc_getCFPresets();
		return JSON.stringify({
			"bars": presets[PRESETS.dataBar].map(function (bar) { return { "color": rgbHex(bar[2]), "gradient": !!bar[3] }; }),
			"scales": presets[PRESETS.colorScale].map(function (scale) {
				return scale.map(function (stop) { return rgbHex(stop[2]); }).reverse();
			}),
			"icons": presets[PRESETS.icons].map(function (icons) { return icons.length; })
		});
	};
	function describeRule(rule) {
		var type = RULE_NAMES[rule.asc_getType()] || "", element = rule.asc_getColorScaleOrDataBarOrIconSetRule();
		var look = rule.asc_getDxf(), result = {
			"id": rule.asc_getId(), "type": type, "range": (rule.ranges || []).map(function (range) { return range.getName(); }).join(" "),
			"op": RULE_OP_NAMES[rule.asc_getOperator()] || "", "value1": "", "value2": "", "text": "",
			"rank": rule.asc_getRank() || 0, "percent": !!rule.asc_getPercent(), "bottom": !!rule.asc_getBottom(),
			"above": !!rule.asc_getAboveAverage(), "period": rule.asc_getTimePeriod() || "",
			"fill": look ? shared.colorHex(look.asc_getFillColor()) : "", "color": look ? shared.colorHex(look.asc_getFontColor()) : "",
			"bold": !!(look && look.asc_getFontBold()), "scale": [], "bar": "", "icons": -1
		};
		if (type === "colorScale" && element)
			result["scale"] = (element.aColors || []).map(modelColorHex);
		else if (type === "dataBar" && element)
			result["bar"] = modelColorHex(element.Color);
		else if (type === "iconSet" && element)
			result["icons"] = element.IconSet === null || element.IconSet === undefined ? 0 : element.IconSet;
		else if (type === "containsText" || type === "notContainsText" || type === "beginsWith" || type === "endsWith")
			result["text"] = String(rule.asc_getContainsText() || "");
		else if (type === "cellIs" || type === "expression") {
			result["value1"] = shown(rule.asc_getValue1());
			result["value2"] = shown(rule.asc_getValue2());
		}
		return result;
	}
	// The rules on the selected cells, or on all of the sheet, those that count first first
	engine["getRules"] = function (wholeSheet) {
		var scope = Asc.c_oAscSelectionForCFType[wholeSheet ? "worksheet" : "selection"];
		return JSON.stringify((api.asc_getCF(scope)[0] || []).map(describeRule));
	};
	// A preset of sdkjs for the selected cells: kind bars, scales or icons, index as in getRulePresets
	engine["addRulePreset"] = edit(function (kind, index) {
		api.asc_setCF(null, null, [PRESETS[{ "bars": "dataBar", "scales": "colorScale", "icons": "icons" }[kind]], index]);
	});
	// {type, op, value1, value2, text, rank, percent, bottom, above, period, fill, color, bold}: a
	// rule for the selected cells, as getRules gives them
	engine["addRule"] = edit(function (rule) {
		var type = rule["type"], result = new Asc.asc_CConditionalFormattingRule();
		result.asc_setType(RULES[type]);
		switch (type) {
			case "cellIs":
				result.asc_setOperator(RULE_OPS[rule["op"]]);
				result.asc_setValue1(typed(rule["value1"]));
				if (rule["op"] === "between" || rule["op"] === "notBetween")
					result.asc_setValue2(typed(rule["value2"]));
				break;
			case "expression":
				result.asc_setValue1(typed(rule["value1"]));
				break;
			case "containsText": case "notContainsText": case "beginsWith": case "endsWith":
				result.asc_setOperator(OPERATORS[type === "notContainsText" ? "notContains" : type]);
				result.asc_setContainsText(rule["text"]);
				break;
			case "top10":
				result.asc_setRank(rule["rank"]);
				result.asc_setPercent(!!rule["percent"]);
				result.asc_setBottom(!!rule["bottom"]);
				break;
			case "aboveAverage":
				result.asc_setAboveAverage(rule["above"] !== false);
				break;
			case "timePeriod":
				result.asc_setTimePeriod(rule["period"]);
				break;
		}
		var look = new Asc.asc_CellXfs();
		if (rule["fill"])
			look.asc_setFillColor(shared.ascColor(rule["fill"]));
		if (rule["color"])
			look.asc_setFontColor(shared.ascColor(rule["color"]));
		if (rule["bold"])
			look.asc_setFontBold(true);
		result.asc_setDxf(look);
		api.asc_setCF([result]);
	});
	engine["removeRule"] = edit(function (id) {
		api.asc_setCF(null, [id]);
	});
	engine["clearRules"] = edit(function (wholeSheet) {
		api.asc_clearCF(Asc.c_oAscSelectionForCFType[wholeSheet ? "worksheet" : "selection"]);
	});

	// ---------------------------------------------------------------------------------
	// Sparklines: small charts in cells

	function isFree(range) {
		var found = false;
		model().getRange3(range.r1, range.c1, range.r2, range.c2)._foreachNoEmpty(function (cell) {
			if (!cell.isNullText())
				found = true;
		});
		return !found && !model().inPivotTable(range);
	}
	// type: line, column or winLoss. One for each row of the selected numbers, in the first column
	// free after them; for numbers in one column only, in the cell under them
	engine["addSparklines"] = edit(function (type) {
		var data = selected().clone(), sheet = model(), place = null;
		data.r2 = Math.min(data.r2, Math.max(sheet.getRowsCount() - 1, data.r1));
		data.c2 = Math.min(data.c2, Math.max(sheet.getColsCount() - 1, data.c1));
		for (var step = 1; step <= 20 && !place; ++step) {
			var range = data.c1 === data.c2 ? new Asc.Range(data.c1, data.r2 + step, data.c1, data.r2 + step)
				: new Asc.Range(data.c2 + step, data.r1, data.c2 + step, data.r2);
			if (isFree(range))
				place = range;
		}
		if (!place || data.isOneCell()) {
			warn(NO_PLACE);
			return;
		}
		var name = AscCommon.parserHelp.get3DRef(sheet.getName(), data.getAbsName());
		api.asc_addSparklineGroup({ "line": 0, "column": 1, "winLoss": 2 }[type], name, place.getName());
	});
	engine["removeSparklines"] = edit(function () {
		api.asc_emptyCells(Asc.c_oAscCleanOptions.SparklineGroups);
	});
	engine["hasSparklines"] = function () {
		var range = selected();
		return model().aSparklineGroups.some(function (group) { return -1 !== group.intersectionSimple(range); });
	};

	// ---------------------------------------------------------------------------------
	// Pivot tables

	var FUNCTIONS = Asc.c_oAscDataConsolidateFunction, FUNCTION_NAMES = names(FUNCTIONS), VALUES = -2;

	function pivotHere() {
		var cell = activeCell();
		return model().getPivotTable(cell.col, cell.row);
	}
	// The name of the last one getPivot gave: with other fields it may leave the active cell
	var shownPivot = null;
	// The table around the active cell a pivot table would sum up: {range: "Sheet1!$A$1:$C$9",
	// fields: [{name, number: whether it has numbers}]}, without fields if it has no headings
	engine["pivotSource"] = function () {
		var options = api.asc_getAddPivotTableOptions(), range = options && options.asc_getRange();
		if (!range)
			return JSON.stringify({ "range": "", "fields": [] });
		if (range.indexOf("!") < 0)
			range = AscCommon.parserHelp.get3DRef(model().getName(), range);
		var fields = [];
		if (Asc.CT_pivotTableDefinition.prototype.isValidDataRef(range)) {
			var location = Asc.CT_pivotTableDefinition.prototype.parseDataRef(range), box = location.bbox, sheet = location.ws;
			for (var col = box.c1; col <= box.c2; ++col) {
				var heading = sheet.getRange3(box.r1, col, box.r1, col).getValueWithFormat(), number = false;
				for (var row = box.r1 + 1; row <= Math.min(box.r2, box.r1 + 50) && !number; ++row) {
					var cell = sheet.getRange3(row, col, row, col);
					number = !cell.isNullText() && cell.getType() === AscCommon.CellValueType.Number && !cell.getNumFormat().isDateTimeFormat();
				}
				fields.push({ "name": heading, "number": number });
			}
		}
		return JSON.stringify({ "range": range, "fields": fields });
	};
	// The pivot table of the active cell: {name, range (its data), fields: [{name}], rows, columns,
	// filters: [field], values: [{field, name, function}]} or null
	engine["getPivot"] = function () {
		var pivot = pivotHere();
		shownPivot = pivot ? pivot.asc_getName() : null;
		if (!pivot)
			return JSON.stringify(null);
		function indexes(list) {
			return (list || []).map(function (field) { return field.asc_getIndex(); }).filter(function (index) { return index !== VALUES; });
		}
		return JSON.stringify({
			"name": pivot.asc_getName(), "range": pivot.asc_getDataRef() || "",
			"fields": pivot.asc_getCacheFields().map(function (field) { return { "name": field.asc_getName() }; }),
			"rows": indexes(pivot.asc_getRowFields()), "columns": indexes(pivot.asc_getColumnFields()), "filters": indexes(pivot.asc_getPageFields()),
			"values": (pivot.asc_getDataFields() || []).map(function (field) {
				return { "field": field.asc_getIndex(), "name": field.asc_getName() || "", "function": FUNCTION_NAMES[field.asc_getSubtotal()] || "Sum" };
			})
		});
	};
	// The fields of a pivot table, as getPivot gives them
	function layOut(pivot, layout) {
		var placed = {};
		function each(name, action) {
			(layout[name] || []).forEach(function (index) {
				if (!placed[index])
					action(index);
				placed[index] = true;
			});
		}
		api._changePivotWithLockExt(pivot, false, true, function (sheet, table) {
			(table.asc_getDataFields() || []).slice().reverse().forEach(function (field) {
				table.removeDataFieldAndReIndex(field.asc_getIndex(), undefined, true);
			});
			table.asc_getCacheFields().forEach(function (field, index) { table.removeNoDataField(index, true); });
			table.removeValuesField(true);
			each("filters", function (index) { table.addPageField(index, undefined, true); });
			each("rows", function (index) { table.addRowField(index, undefined, true); });
			each("columns", function (index) { table.addColField(index, undefined, true); });
			(layout["values"] || []).forEach(function (value) {
				table.addDataFieldAndReIndex({ pivotIndex: value["field"], name: value["name"] || undefined, addToHistory: true });
				var fields = table.asc_getDataFields(), at = fields.length - 1;
				if (value["function"])
					fields[at].asc_setSubtotal(FUNCTIONS[value["function"]], table, at, true);
			});
			table.addValuesField(true);
		});
	}
	// On a new sheet: of the data at range (pivotSource's), with fields as getPivot gives them
	engine["insertPivot"] = edit(function (range, sheetName, layout) {
		if (!Asc.CT_pivotTableDefinition.prototype.isValidDataRef(range)) {
			warn(NO_HEADINGS);
			return;
		}
		AscCommon.History.Create_NewPoint();
		AscCommon.History.StartTransaction();
		try {
			var pivot = api.asc_insertPivotNewWorksheet(range, sheetName);
			if (pivot)
				layOut(pivot, layout);
		} finally {
			AscCommon.History.EndTransaction();
		}
	});
	engine["setPivot"] = edit(function (layout) {
		var pivot = pivotHere() || (model().pivotTables || []).filter(function (one) { return one.asc_getName() === shownPivot; })[0];
		if (pivot)
			layOut(pivot, layout);
	});
	engine["refreshPivots"] = edit(function () {
		api.asc_refreshAllPivots();
	});
	// sdkjs asks before a pivot table writes over cells with content: they stay
	api.asc_registerCallback("asc_onConfirmAction", function () { warn(OVER_CELLS); });

	// ---------------------------------------------------------------------------------
	// The region: how numbers and dates are written, and the names of functions

	// tag: "es-CO", ...: its decimal comma or point, dates and currency (another region of the
	// language if sdkjs doesn't know it, else as it was). names: functions' names in that language
	// by their English ones, with sdkjs' LocalFormulaOperands; null for English
	engine["setRegion"] = edit(function (tag, names) {
		var regions = AscCommon.g_aCultureInfos, language = tag.split("-")[0].toLowerCase(), found = null, similar = null;
		Object.keys(regions).forEach(function (id) {
			var name = String(regions[id].Name || "").toLowerCase();
			if (name === tag.toLowerCase())
				found = regions[id].LCID;
			else if (similar === null && name.split("-")[0] === language)
				similar = regions[id].LCID;
		});
		if (found !== null || similar !== null)
			api.asc_setLocale(found !== null ? found : similar);
		api.asc_setLocalization(names, names ? language : "en");
	});
	// {decimal, separator (between a function's arguments), functions: whether they have names of their own}
	engine["getRegion"] = function () {
		return JSON.stringify({
			"decimal": AscCommon.g_oDefaultCultureInfo.NumberDecimalSeparator,
			"separator": AscCommon.FormulaSeparators.functionArgumentSeparator,
			"functions": !!AscCommonExcel.cFormulaFunctionToLocale
		});
	};
	// A formula with English names of functions, in the region's names: both can be typed
	engine["localFormula"] = function (text) {
		var toLocal = AscCommonExcel.cFormulaFunctionToLocale, local = AscCommonExcel.cFormulaFunctionLocalized;
		if (!toLocal || text.charAt(0) !== "=")
			return text;
		var words = AscCommon.cBoolLocal || {};
		return text.replace(/"(?:[^"]|"")*(?:"|$)|'(?:[^']|'')*'|\[[^\]]*\]|[A-Za-z\u00C0-\u024F_][A-Za-z0-9\u00C0-\u024F_.]*\(?/g, function (word) {
			var name = word.toUpperCase();
			if (name.charAt(name.length - 1) === "(") {
				name = name.slice(0, -1);
				return !local[name] && toLocal[name] ? toLocal[name] + "(" : word;
			}
			return name === "TRUE" && words["t"] || name === "FALSE" && words["f"] || word;
		});
	};
	// A formula as files have it (English names, commas between arguments, decimal points), as the region types it
	engine["typedFormula"] = function (text) {
		var signs = AscCommon.FormulaSeparators, decimal = AscCommon.g_oDefaultCultureInfo.NumberDecimalSeparator, lists = 0;
		var parts = /"(?:[^"]|"")*(?:"|$)|'(?:[^']|'')*'|\[[^\]]*\]|\$?[A-Za-z\u00C0-\u024F_][A-Za-z0-9\u00C0-\u024F_.$]*|\d*\.\d+|[{},;]/g;
		return engine["localFormula"](text).replace(parts, function (part) {
			switch (part) {
				case "{": lists++; return part;
				case "}": lists--; return part;
				case ",": return lists > 0 ? signs.arrayColSeparator : signs.functionArgumentSeparator;
				case ";": return lists > 0 ? signs.arrayRowSeparator : signs.functionArgumentSeparator;
			}
			return /^\d*\.\d+$/.test(part) ? part.replace(".", decimal) : part;
		});
	};
	// What a formula in the active cell can be about: {cell: "F2", sheet, formula: its formula as in
	// files or "", range: "B2:E40" or "", header: whether its first row has titles, columns:
	// [{letter, title, samples: [text]}]}. The range: the cells around it, or the nearest ones on
	// its left or above
	engine["formulaContext"] = function () {
		var ws = model(), active = activeCell(), letter = function (col) { return AscCommon.g_oCellAddressUtils.colnumToColstr(col + 1); };
		function cellAt(row, col) { return ws.getRange3(row, col, row, col); }
		function isFilled(row, col) { return !cellAt(row, col).isNullText(); }
		function around(row, col) { return ws.autoFilters.expandRange(new Asc.Range(col, row, col, row), true); }
		var range = around(active.row, active.col), i;
		if (range.isOneCell()) {
			range = null;
			for (i = active.col - 1; i >= Math.max(0, active.col - 30) && !range; i--)
				range = isFilled(active.row, i) ? around(active.row, i) : null;
			for (i = active.row - 1; i >= Math.max(0, active.row - 200) && !range; i--)
				range = isFilled(i, active.col) ? around(i, active.col) : null;
		}
		var result = {
			"cell": letter(active.col) + (active.row + 1), "sheet": ws.getName(), "range": "", "header": false, "columns": [],
			"formula": cellAt(active.row, active.col).isFormula() ? "=" + cellAt(active.row, active.col).getFormula() : ""
		};
		if (!range || range.isOneCell() && range.c1 === active.col && range.r1 === active.row)
			return JSON.stringify(result);
		result["range"] = letter(range.c1) + (range.r1 + 1) + ":" + letter(range.c2) + (range.r2 + 1);
		// Titles are texts over something else
		var texts = 0, filled = 0, col, row;
		for (col = range.c1; col <= Math.min(range.c2, range.c1 + 25); col++) {
			if (!isFilled(range.r1, col))
				continue;
			filled++;
			if (cellAt(range.r1, col).getType() === AscCommon.CellValueType.String)
				texts++;
		}
		result["header"] = range.r2 > range.r1 && filled > 0 && texts === filled;
		for (col = range.c1; col <= Math.min(range.c2, range.c1 + 25); col++) {
			var samples = [];
			for (row = range.r1 + (result["header"] ? 1 : 0); row <= Math.min(range.r2, range.r1 + 30) && samples.length < 3; row++) {
				var text = isFilled(row, col) && !(row === active.row && col === active.col) ? cellAt(row, col).getValueWithFormat() : "";
				if (text && samples.indexOf(text) < 0)
					samples.push(text.slice(0, 40));
			}
			result["columns"].push({ "letter": letter(col), "title": result["header"] ? cellAt(range.r1, col).getValueWithFormat().slice(0, 60) : "", "samples": samples });
		}
		return JSON.stringify(result);
	};
	// The functions by their groups: [{group: sdkjs' name, functions: [{name, english}]}]
	engine["getFunctionGroups"] = function () {
		return JSON.stringify(api.asc_getFormulasInfo().map(function (group) {
			return { "group": group.asc_getGroupName(), "functions": group.asc_getFormulasArray().map(function (formula) {
				var english = formula.asc_getName();
				return { "name": api.asc_getFormulaLocaleName(english) || english, "english": english };
			}) };
		}));
	};

	// What the sheet's state says of all this
	return function (state) {
		state["choices"] = engine["hasChoices"]();
		state["prompt"] = engine["cellPrompt"]();
		state["refusal"] = engine["takeRefusal"]();
		state["pivot"] = !!pivotHere();
		state["sheets"].forEach(function (sheet, index) { sheet["color"] = engine["tabColor"](index); });
	};
};
