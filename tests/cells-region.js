// document: document-templates/new/en-US/new.xlsx
// save: cells-region.xlsx
// Numbers, dates and functions as another region writes them
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function cell(col, row) { return Asc.editor.wb.getWorksheet().model.getRange3(row, col, row, col); }
function shown(col, row) { return cell(col, row).getValueWithFormat(); }
function typed(col, row) {
	eoEngine.selectCells(col, row, col, row);
	return t.state().sheet.text;
}
t.run("before", function () {
	t.eq("English", JSON.parse(eoEngine.getRegion()).separator, ",");
	put(0, 0, "=SUM(1,2)");
	t.eq("a formula", shown(0, 0), "3");
});
t.run("a region", function () {
	eoEngine.setRegion("es-CO", { SUM: "SUMA", IF: "SI", YEAR: "AÑO", FIXED: "DECIMAL", DECIMAL: "CONV.DECIMAL",
		LocalFormulaOperands: { CONST_TRUE_FALSE: { t: "VERDADERO", f: "FALSO" } } });
	t.noError("set");
	t.eq("its signs", eoEngine.getRegion(), JSON.stringify({ decimal: ",", separator: ";", functions: true }));
	t.eq("the formula written before", typed(0, 0), "=SUMA(1;2)");
	put(1, 0, "1,5");
	t.eq("a decimal comma", cell(1, 0).getNumberValue(), 1.5);
	t.eq("shown with one", shown(1, 0), "1,5");
	put(1, 1, "28/12/2026");
	t.eq("the day first", cell(1, 1).getNumberValue(), 46384);
	put(1, 2, "=SUMA(B1;2,25)");
	t.eq("a function by its name", shown(1, 2), "3,75");
	put(1, 3, "=sum(B1;B3)");
	t.eq("by its English one too", shown(1, 3), "5,25");
	t.eq("which is changed", typed(1, 3), "=SUMA(B1;B3)");
	put(1, 4, "=IF(TRUE;\"SUM(1)\";SI(FALSO;1;2))");
	t.eq("not in a text", shown(1, 4), "SUM(1)");
	t.eq("true and false", typed(1, 4), "=SI(VERDADERO;\"SUM(1)\";SI(FALSO;1;2))");
	put(1, 5, "=AÑO(B2)");
	t.eq("a name with an accent", shown(1, 5), "2026");
	put(1, 6, "=MAX(1;2)");
	t.eq("one without another name", shown(1, 6), "2");
	eoEngine.selectCells(1, 7, 1, 7);
	put(2, 0, "4");
	put(2, 1, "5");
	eoEngine.selectCells(2, 2, 2, 2);
	eoEngine.insertSum("SUM");
	t.eq("a sum", typed(2, 2), "=SUMA(C1:C2)");
	var names = JSON.parse(eoEngine.getFunctions());
	t.ok("in the list of functions", names.indexOf("SUMA") >= 0 && names.indexOf("SUM") < 0);
	var groups = JSON.parse(eoEngine.getFunctionGroups());
	t.ok("in groups", groups.length > 5 && groups.some(function (group) {
		return group.functions.some(function (one) { return one.name === "SUMA" && one.english === "SUM"; });
	}));
});
t.run("a formula as files have it", function () {
	t.eq("in the region's way", eoEngine.typedFormula("=IF(B1>1.5,\"a,b 1.5\",SUM({1,2;3,4},'a,b'!C1,.5))"),
		"=SI(B1>1,5;\"a,b 1.5\";SUMA({1\\2;3\\4};'a,b'!C1;,5))");
	put(1, 7, eoEngine.typedFormula("=ROUND(SUM(B1,2.25)*10,0)/10"));
	t.eq("it counts", cell(1, 7).getNumberValue(), 3.8);
	eoEngine.clearCells();
});
t.run("limits, formats and conditions in the region's way", function () {
	eoEngine.selectCells(4, 0, 4, 0);
	eoEngine.setLimits({ type: "custom", value1: "=SUMA(E1;0,5)>5" });
	t.noError("a formula for a cell");
	eoEngine.setCellText("4");
	t.eq("not met", shown(4, 0), "");
	eoEngine.setCellText("4,75");
	t.eq("met", shown(4, 0), "4,75");
	eoEngine.setLimits({ type: "decimal", op: "between", value1: "1,5", value2: "3,5" });
	t.noError("a number with a comma");
	eoEngine.setCellText("9");
	t.eq("outside", shown(4, 0), "4,75");
	eoEngine.setCellText("2,5");
	t.eq("inside", shown(4, 0), "2,5");
	var limits = JSON.parse(eoEngine.getLimits());
	t.eq("read back as it was typed", [limits.value1, limits.value2].join(" "), "1,5 3,5");
	eoEngine.setLimits({ type: "list", values: ["1,5", "2,5"] });
	t.noError("a list with commas");
	t.eq("two of them", eoEngine.getChoices(), JSON.stringify(["1,5", "2,5"]));
	eoEngine.setCellText("1,5");
	t.eq("one chosen", cell(4, 0).getNumberValue(), 1.5);
	eoEngine.setLimits({ type: "list", values: ["Cali, Valle", "Bello"] });
	t.eq("other commas are the files'", t.state().sheet.warning, 6);
	eoEngine.selectCells(1, 0, 1, 3);
	eoEngine.addRule({ type: "cellIs", op: "greater", value1: "1,75", fill: "FFC7CE" });
	t.noError("a format");
	t.eq("its value", JSON.parse(eoEngine.getRules(false))[0].value1, "1,75");
	eoEngine.addRule({ type: "expression", value1: "=SUMA($B1;1)>3", fill: "C6EFCE" });
	t.noError("a format by a formula");
	t.eq("the formula", JSON.parse(eoEngine.getRules(false))[0].value1, "=SUMA($B1;1)>3");
	eoEngine.addRule({ type: "expression", value1: "=$B1>1,5", fill: "C6EFCE" });
	t.eq("with a number", JSON.parse(eoEngine.getRules(false))[0].value1, "=$B1>1,5");
	// A column with dates, filtered from one of them on
	["Date", "28/12/2026", "5/1/2027", "7/2/2027"].forEach(function (value, row) { put(6, row, value); });
	eoEngine.selectCells(6, 1, 6, 1);
	eoEngine.toggleFilter();
	t.eq("dates", JSON.parse(eoEngine.getFilterCondition()).kind, "date");
	eoEngine.setFilterCondition({ and: true, first: { op: "greater", value: "31/12/2026" } });
	var sheet = Asc.editor.wb.getWorksheet().model;
	t.eq("those after it", [1, 2, 3].filter(function (row) { return !sheet.getRowHidden(row); }).join(), "2,3");
	t.eq("the date read back", JSON.parse(eoEngine.getFilterCondition()).first.value, "31/12/2026");
	eoEngine.setFilterCondition({ and: true, first: { op: "greaterEqual", value: "7/2/2027" } });
	t.eq("the month second", JSON.parse(eoEngine.getFilterCondition()).first.value + "|" + [1, 2, 3].filter(function (row) { return !sheet.getRowHidden(row); }).join(), "7/02/2027|3");
	eoEngine.toggleFilter();
});
t.run("one sdkjs doesn't know", function () {
	eoEngine.setRegion("es-XX", null);
	t.eq("another of the language, functions in English", JSON.parse(eoEngine.getRegion()).functions, false);
	t.eq("the formula", typed(1, 3), "=SUM(B1;B3)");
	eoEngine.setRegion("xx", null);
	t.noError("an unknown language");
});
t.done();
