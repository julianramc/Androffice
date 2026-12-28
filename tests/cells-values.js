// document: document-templates/new/en-US/new.xlsx
// save: cells-values.xlsx
// Filters by condition, lists and limits for cells, formats by value, sparklines and tab colors
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function sheet() { return Asc.editor.wb.getWorksheet().model; }
function text(col, row) { return sheet().getRange3(row, col, row, col).getValueWithFormat(); }
function shown() { return [1, 2, 3, 4, 5].filter(function (row) { return !sheet().getRowHidden(row); }).map(function (row) { return text(0, row); }).join(); }
function condition() { return JSON.parse(eoEngine.getFilterCondition()); }
var rows = [["Name", "City", "Jan", "Feb", "Mar"], ["Luz", "Cali", "30", "5", "9"], ["Ana", "Bello", "10", "6", "2"],
	["Juan", "Cali", "20", "7", "4"], ["Eva", "Bello", "40", "3", "8"], ["Leo", "Itagui", "25", "1", "7"]];
rows.forEach(function (row, r) { row.forEach(function (value, c) { put(c, r, value); }); });

t.run("filters by condition", function () {
	t.eq("without a filter", eoEngine.getFilterCondition(), "null");
	eoEngine.selectCells(2, 1, 2, 1);
	eoEngine.toggleFilter();
	t.eq("a column of numbers", condition().kind, "number");
	t.eq("no condition", JSON.stringify([condition().first, condition().top, condition().dynamic]), "[null,null,null]");
	eoEngine.setFilterCondition({ and: true, first: { op: "greaterEqual", value: "20" }, second: { op: "less", value: "40" } });
	t.noError("between");
	t.eq("rows between", shown(), "Luz,Juan,Leo");
	t.eq("the condition again", JSON.stringify([condition().and, condition().first, condition().second]),
		JSON.stringify([true, { op: "greaterEqual", value: "20" }, { op: "less", value: "40" }]));
	t.eq("its heading is marked", t.state().sheet.filter.ranges[0].filtered.join(), "2");
	eoEngine.setFilterCondition({ top: { count: 2, percent: false, bottom: false } });
	t.eq("the two greatest", shown(), "Luz,Eva");
	t.eq("read back", JSON.stringify(condition().top), JSON.stringify({ count: 2, percent: false, bottom: false }));
	eoEngine.setFilterCondition({ dynamic: "aboveAverage" });
	t.eq("above the average (25)", shown(), "Luz,Eva");
	t.eq("read back too", condition().dynamic, "aboveAverage");
	eoEngine.clearFilter();
	t.eq("all again", shown(), "Luz,Ana,Juan,Eva,Leo");
	eoEngine.selectCells(1, 1, 1, 1);
	t.eq("a column of text", condition().kind, "text");
	eoEngine.setFilterCondition({ and: false, first: { op: "contains", value: "ell" }, second: { op: "begins", value: "It" } });
	t.eq("text with one or the other", shown(), "Ana,Eva,Leo");
	t.eq("text read back", JSON.stringify([condition().first, condition().second]),
		JSON.stringify([{ op: "contains", value: "ell" }, { op: "begins", value: "It" }]));
	eoEngine.toggleFilter();
	t.eq("the filter off", shown(), "Luz,Ana,Juan,Eva,Leo");
});

t.run("a list for cells", function () {
	eoEngine.selectCells(6, 1, 6, 3);
	t.eq("none yet", JSON.parse(eoEngine.getLimits()).type, "none");
	eoEngine.setLimits({ type: "list", values: ["Yes", "No", "Perhaps \"soon\""], blank: true, prompt: "Answer", promptText: "Choose one", error: "No", errorText: "Only from the list" });
	t.noError("a typed list");
	var limits = JSON.parse(eoEngine.getLimits());
	t.eq("its type", limits.type, "list");
	t.eq("its values", limits.values.length, 3);
	eoEngine.selectCells(6, 2, 6, 2);
	t.eq("to choose from", eoEngine.getChoices(), JSON.stringify(["Yes", "No", "Perhaps \"soon\""]));
	t.eq("the state says so", t.state().sheet.choices, true);
	t.eq("the message", JSON.stringify(t.state().sheet.prompt), JSON.stringify({ title: "Answer", text: "Choose one" }));
	eoEngine.setCellText("No");
	t.eq("one of them", text(6, 2), "No");
	eoEngine.setCellText("Never");
	t.eq("another one is refused", text(6, 2), "No");
	t.eq("with its reason", JSON.stringify(t.state().sheet.refusal), JSON.stringify({ title: "No", text: "Only from the list" }));
	t.eq("told once", t.state().sheet.refusal, null);
	eoEngine.selectCells(7, 1, 7, 1);
	t.eq("no list beside it", t.state().sheet.choices, false);
	eoEngine.setLimits({ type: "list", value1: "=$B$2:$B$6" });
	t.noError("a list of cells");
	t.eq("their values once each", eoEngine.getChoices(), JSON.stringify(["Cali", "Bello", "Itagui"]));
	eoEngine.selectCells(6, 1, 7, 1);
	t.eq("different ones", JSON.parse(eoEngine.getLimits()).mixed, true);
	var before = AscCommon.History.Index;
	eoEngine.setLimits({ type: "list", values: [new Array(200).join("ab")] });
	t.eq("a list too long", t.state().sheet.warning, 2);
	t.eq("isn't set", AscCommon.History.Index, before);
});
t.run("limits for numbers", function () {
	eoEngine.selectCells(8, 1, 8, 1);
	eoEngine.setLimits({ type: "whole", op: "between", value1: "1", value2: "10" });
	t.noError("a range");
	eoEngine.setCellText("12");
	t.eq("too much", text(8, 1), "");
	eoEngine.setCellText("7");
	t.eq("inside", text(8, 1), "7");
	var limits = JSON.parse(eoEngine.getLimits());
	t.eq("read back", [limits.type, limits.op, limits.value1, limits.value2].join(), "whole,between,1,10");
	eoEngine.setLimits({ type: "whole", op: "between", value1: "10", value2: "1" });
	t.ok("the wrong way round is told", t.state().sheet.warning !== null);
	eoEngine.setLimits({ type: "none" });
	eoEngine.setCellText("12");
	t.eq("without limits", text(8, 1), "12");
	eoEngine.selectCells(9, 1, 9, 1);
	eoEngine.setLimits({ type: "custom", value1: "=J2>5" });
	eoEngine.setCellText("3");
	t.eq("a formula about the cell", text(9, 1), "");
	eoEngine.setCellText("6");
	t.eq("which is met", text(9, 1), "6");
	eoEngine.setLimits({ type: "none" });
	eoEngine.setCellText("");
	eoEngine.undo();
	eoEngine.undo();
	eoEngine.undo();
	eoEngine.undo();
	eoEngine.selectCells(8, 1, 8, 1);
	eoEngine.undo();
	eoEngine.undo();
	eoEngine.setCellText("99");
	t.eq("undone: the limits again", text(8, 1), "7");
	t.state();
});

t.run("formats by value", function () {
	var presets = JSON.parse(eoEngine.getRulePresets());
	t.eq("presets", [presets.bars.length, presets.scales.length, presets.icons.length].join(), "12,12,20");
	t.eq("a scale from the highest value", presets.scales[0].join(), "63BE7B,FFEB84,F8696B");
	t.eq("a bar", JSON.stringify(presets.bars[0]), JSON.stringify({ color: "638EC6", gradient: true }));
	eoEngine.selectCells(2, 1, 2, 5);
	eoEngine.addRule({ type: "cellIs", op: "greater", value1: "25", fill: "FFC7CE", color: "9C0006" });
	t.noError("a rule");
	var rules = JSON.parse(eoEngine.getRules(false));
	t.eq("one rule", rules.length, 1);
	t.eq("its parts", [rules[0].type, rules[0].op, rules[0].value1, rules[0].fill, rules[0].color, rules[0].range].join(), "cellIs,greater,=25,FFC7CE,9C0006,C2:C6");
	eoEngine.addRulePreset("scales", 0);
	eoEngine.addRulePreset("bars", 1);
	eoEngine.addRulePreset("icons", 0);
	t.noError("presets");
	rules = JSON.parse(eoEngine.getRules(false));
	t.eq("the newest first", rules.map(function (rule) { return rule.type; }).join(), "iconSet,dataBar,colorScale,cellIs");
	t.eq("the bar's color", rules[1].bar, presets.bars[1].color);
	t.eq("the scale's colors", rules[2].scale.slice().reverse().join(), presets.scales[0].join());
	eoEngine.removeRule(rules[1].id);
	t.eq("without the bar", JSON.parse(eoEngine.getRules(false)).map(function (rule) { return rule.type; }).join(), "iconSet,colorScale,cellIs");
	eoEngine.selectCells(0, 1, 0, 5);
	t.eq("none on other cells", JSON.parse(eoEngine.getRules(false)).length, 0);
	eoEngine.addRule({ type: "containsText", text: "a", fill: "C6EFCE", bold: true });
	eoEngine.addRule({ type: "duplicateValues", fill: "FFEB9C" });
	eoEngine.addRule({ type: "top10", rank: 3, percent: false, bottom: true, color: "9C0006" });
	eoEngine.addRule({ type: "aboveAverage", above: false, color: "9C0006" });
	eoEngine.addRule({ type: "timePeriod", period: "today", color: "9C0006" });
	eoEngine.addRule({ type: "expression", value1: "=$C2>20", fill: "C6EFCE" });
	t.noError("other kinds");
	rules = JSON.parse(eoEngine.getRules(false));
	t.eq("all of them", rules.map(function (rule) { return rule.type; }).join(), "expression,timePeriod,aboveAverage,top10,duplicateValues,containsText");
	t.eq("the text", rules[5].text + rules[5].bold, "atrue");
	t.eq("the least three", [rules[3].rank, rules[3].bottom].join(), "3,true");
	t.eq("the formula", rules[0].value1, "=$C2>20");
	t.eq("the whole sheet's", JSON.parse(eoEngine.getRules(true)).length, 9);
	eoEngine.clearRules(false);
	t.eq("cleared here", JSON.parse(eoEngine.getRules(false)).length, 0);
	t.eq("not elsewhere", JSON.parse(eoEngine.getRules(true)).length, 3);
	eoEngine.addRule({ type: "containsText", text: "u", fill: "C6EFCE" });
});

t.run("sparklines", function () {
	eoEngine.selectCells(2, 1, 4, 5);
	eoEngine.addSparklines("line");
	t.noError("one for each row");
	var groups = sheet().aSparklineGroups;
	t.eq("a group", groups.length, 1);
	t.eq("in the free column after them", groups[0].arrSparklines.map(function (one) { return one.sqRef.getName(); }).join(), "$F$2,$F$3,$F$4,$F$5,$F$6");
	eoEngine.selectCells(5, 1, 5, 5);
	t.eq("there", eoEngine.hasSparklines(), true);
	eoEngine.removeSparklines();
	t.eq("removed", sheet().aSparklineGroups.length, 0);
	eoEngine.undo();
	t.eq("back", sheet().aSparklineGroups.length, 1);
	eoEngine.selectCells(2, 1, 2, 5);
	eoEngine.addSparklines("column");
	t.eq("a column's under it", sheet().aSparklineGroups[1].arrSparklines[0].sqRef.getName(), "$C$7");
	eoEngine.selectCells(12, 12, 12, 12);
	eoEngine.addSparklines("line");
	t.eq("of one cell", t.state().sheet.warning, 3);
});

t.run("the tab's color", function () {
	t.eq("none", t.state().sheet.sheets[0].color, "");
	eoEngine.setTabColor(0, "C55A11");
	t.noError("a color");
	t.eq("set", t.state().sheet.sheets[0].color, "C55A11");
	eoEngine.addSheet("Second");
	eoEngine.setTabColor(1, "3F7D58");
	eoEngine.setTabColor(1, null);
	t.eq("removed", t.state().sheet.sheets[1].color, "");
	eoEngine.showSheet(0);
});
t.done();
