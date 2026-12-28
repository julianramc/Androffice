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
t.run("one sdkjs doesn't know", function () {
	eoEngine.setRegion("es-XX", null);
	t.eq("another of the language, functions in English", JSON.parse(eoEngine.getRegion()).functions, false);
	t.eq("the formula", typed(1, 3), "=SUM(B1;B3)");
	eoEngine.setRegion("xx", null);
	t.noError("an unknown language");
});
t.done();
