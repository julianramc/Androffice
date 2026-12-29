// document: document-templates/new/en-US/new.xlsx
// save: cells-tools.xlsx
// The side panels' tools in a sheet
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function model() { return Asc.editor.wb.getWorksheet().model; }
function text(col, row) { return model().getRange3(row, col, row, col).getValueWithFormat(); }
function states() { return JSON.parse(eoEngine.getToolStates()); }
function run() {
	eoEngine.runTool.apply(eoEngine, arguments);
	t.noError(Array.prototype.join.call(arguments, " "));
	return JSON.parse(eoEngine.takeToolResult());
}
[["Name", "City", "Amount"], ["Luz", "Cali", "30"], ["Ana", "Bello", "10"], ["Luz", "Cali", "30"], ["Eva", "Bello", "40"]]
	.forEach(function (row, r) { row.forEach(function (value, c) { put(c, r, value); }); });

t.run("rows that repeat", function () {
	eoEngine.selectCells(0, 1, 0, 1);
	t.eq("one goes", run("removeDuplicates"), 1);
	t.eq("the others stay", [1, 2, 3, 4].map(function (r) { return text(0, r); }).join(), "Luz,Ana,Eva,");
	eoEngine.undo();
	t.eq("undone", text(0, 4), "Eva");
	eoEngine.selectCells(8, 30, 8, 30);
	t.eq("nothing to look through", run("removeDuplicates"), -1);
});
t.run("sorting by two columns", function () {
	eoEngine.selectCells(0, 0, 0, 0);
	var columns = JSON.parse(eoEngine.getSortColumns());
	t.eq("the columns", columns && columns.headers + ":" + columns.columns.join(), "true:Name,City,Amount");
	t.eq("the selection stays", JSON.stringify(model().selectionRange.getLast().getName()), JSON.stringify("A1"));
	t.eq("sorted", run("sortBy", [{ column: 1, descending: false }, { column: 2, descending: true }]), true);
	t.eq("by city and amount", [1, 2, 3, 4].map(function (r) { return text(0, r); }).join(), "Eva,Ana,Luz,Luz");
	eoEngine.undo();
});
t.run("text to columns", function () {
	put(5, 0, "a,b,c");
	put(5, 1, "1,2,3");
	eoEngine.selectCells(5, 0, 5, 1);
	t.eq("split", run("textToColumns", "comma"), true);
	t.eq("in columns", [5, 6, 7].map(function (c) { return text(c, 0) + text(c, 1); }).join(), "a1,b2,c3");
	eoEngine.selectCells(5, 0, 6, 0);
	t.eq("of one column only", run("textToColumns", "comma"), false);
	eoEngine.undo();
});
t.run("groups", function () {
	eoEngine.selectCells(0, 1, 0, 3);
	run("group", true);
	t.eq("folded", run("foldGroups", true), true);
	t.ok("folded away", model().getRowHidden(1) && model().getRowHidden(2) && model().getRowHidden(3) && !model().getRowHidden(4));
	t.eq("none left to fold", run("foldGroups", true), false);
	t.eq("unfolded", run("foldGroups", false), true);
	t.ok("shown again", !model().getRowHidden(1) && !model().getRowHidden(2) && !model().getRowHidden(3));
	// The inner group first
	eoEngine.selectCells(0, 2, 0, 2);
	run("group", true);
	run("foldGroups", true);
	t.ok("only the inner one", !model().getRowHidden(1) && model().getRowHidden(2) && !model().getRowHidden(3));
	run("foldGroups", false);
	// Away from them, all
	eoEngine.selectCells(3, 20, 3, 20);
	run("foldGroups", true);
	t.ok("all of the sheet", model().getRowHidden(1) && model().getRowHidden(3));
	eoEngine.undo();
	t.ok("in one step", !model().getRowHidden(1) && !model().getRowHidden(3));
	run("ungroup", true);
	run("clearGroups");
});
t.run("a table", function () {
	eoEngine.selectCells(0, 0, 2, 4);
	t.eq("none", states().table, null);
	run("formatAsTable", "TableStyleMedium2");
	var table = states().table;
	t.eq("its style", table && table.style, "TableStyleMedium2");
	t.eq("its parts", table && [table.header, table.total, table.rows, table.filter].join(), "true,false,true,true");
	run("tablePart", "total", true);
	t.eq("with totals", states().table.total, true);
	run("tablePart", "total", false);
	run("tableToCells");
	t.eq("cells again", states().table, null);
});
t.run("printing", function () {
	eoEngine.selectCells(0, 0, 2, 4);
	run("printArea", "set");
	var area = model().workbook.getDefinesNames("Print_Area", model().getId());
	t.ok("the area: " + (area && area.ref), area && /\$A\$1:\$C\$5/.test(area.ref));
	run("printTitles", "first");
	run("printFit", 1, 0);
	t.eq("a page wide", states().fitWidth, 1);
	run("printMargins", "narrow");
	run("printCentered", true);
	run("printGridlines", true);
	run("printHeadings", true);
	var now = states();
	t.eq("all of it", [now.printCentered, now.printGridlines, now.printHeadings].join(), "true,true,true");
	run("printHeadings", false);
	run("printFit", 0, 0, 100);
	t.eq("its own size", states().fitWidth, 0);
	eoEngine.selectCells(0, 3, 0, 3);
	run("pageBreak", "insert");
	run("pageBreak", "remove");
	run("pageBreak", "clear");
});
t.run("what the sheet shows", function () {
	run("showFormulas", true);
	t.eq("formulas", states().showFormulas, true);
	run("showFormulas", false);
	run("showZeros", false);
	t.eq("no zeros", states().showZeros, false);
	run("showZeros", true);
	run("sheetRtl", true);
	t.eq("from the right", states().sheetRtl, true);
	run("sheetRtl", false);
	run("freeze", "row");
	t.ok("the first row", Asc.editor.wb.getWorksheet().topLeftFrozenCell && Asc.editor.wb.getWorksheet().topLeftFrozenCell.getRow0() === 1);
	run("freeze", "column");
	t.ok("the first column", Asc.editor.wb.getWorksheet().topLeftFrozenCell.getCol0() === 1);
	run("freeze", "");
	t.ok("neither", !Asc.editor.wb.getWorksheet().topLeftFrozenCell);
});
t.run("the value for a result", function () {
	put(9, 0, "2");
	put(9, 1, "=J1*3+1");
	var found = run("goalSeek", "J2", 31, "J1");
	t.ok("found: " + JSON.stringify(found), found && found.found && Math.abs(found.value - 10) < 0.01);
	t.ok("in its cell: " + text(9, 0), Math.abs(parseFloat(text(9, 0)) - 10) < 0.01);
	eoEngine.undo();
	t.eq("undone", text(9, 0), "2");
});
t.run("special pastes", function () {
	eoEngine.selectCells(9, 1, 9, 1);
	eoEngine.setBold(true);
	var copied = JSON.parse(eoEngine.copy());
	var internal = copied.internal || copied["internal"];
	t.ok("something copied", !!internal);
	eoEngine.selectCells(10, 5, 10, 5);
	run("pasteSpecial", internal, "values");
	t.eq("its value", text(10, 5), "7");
	t.eq("no formula", model().getRange3(5, 10, 5, 10).getFormula(), "");
	eoEngine.selectCells(10, 6, 10, 6);
	run("pasteSpecial", internal, "format");
	t.eq("only its format", text(10, 6) + model().getRange3(6, 10, 6, 10).getFont().getBold(), "true");
	eoEngine.selectCells(0, 0, 1, 1);
	copied = JSON.parse(eoEngine.copy());
	eoEngine.selectCells(12, 0, 12, 0);
	run("pasteSpecial", copied.internal, "transpose");
	t.eq("rows as columns", text(13, 0) + "," + text(12, 1), text(0, 1) + "," + text(1, 0));
});
t.run("cells", function () {
	put(11, 9, "note");
	eoEngine.selectCells(11, 9, 11, 9);
	run("cellIndent", 2);
	run("cellIndent", -1);
	t.eq("moved in", Asc.editor.asc_getCellInfo().asc_getXfs().asc_getIndent(), 1);
	run("cellBaseline", 2);
	run("cellBaseline", 0);
	eoEngine.selectCells(11, 9, 11, 11);
	run("fill", "down");
	t.eq("filled down", text(11, 11), "note");
	run("clear", "all");
	t.eq("empty", text(11, 9), "");
	put(11, 9, "0.256");
	eoEngine.selectCells(11, 9, 11, 9);
	run("numberFormat", "0.0%");
	t.eq("its format", text(11, 9), "25.6%");
	eoEngine.selectCells(11, 10, 11, 10);
	run("checkBox");
	t.eq("a box to tick", states().checkBox, true);
});
t.run("names", function () {
	eoEngine.selectCells(2, 1, 2, 4);
	t.eq("a name", run("nameCells", "Amounts"), true);
	t.ok("among the names: " + eoEngine.getNames(), JSON.parse(eoEngine.getNames()).some(function (each) { return each.name === "Amounts"; }));
	t.eq("not with spaces", run("nameCells", "two words"), false);
	eoEngine.selectCells(20, 20, 20, 20);
	t.eq("goes there", run("goTo", "Amounts"), true);
	t.eq("its cells", model().selectionRange.getLast().getName().replace(/\$/g, ""), "C2:C5");
	t.eq("or to a cell", run("goTo", "B7"), true);
	t.eq("the cell", model().selectionRange.getLast().getName().replace(/\$/g, ""), "B7");
	t.eq("or nowhere", run("goTo", "no such place"), false);
	put(3, 9, "=SUM(Amounts)");
	t.eq("used", text(3, 9), "110");
});
t.run("protecting", function () {
	eoEngine.selectCells(0, 1, 0, 1);
	run("lockCells", false);
	t.eq("a cell anyone can write in", states().locked, false);
	run("protectSheet", true);
	t.eq("protected", states()["protected"], true);
	eoEngine.selectCells(1, 1, 1, 1);
	eoEngine.setCellText("changed");
	t.eq("told so", t.state().sheet.warning, Asc.c_oAscError.ID.ChangeOnProtectedSheet);
	t.eq("the others stay", text(1, 1), "Cali");
	run("protectSheet", false);
	t.eq("open again", states()["protected"], false);
	run("protectSheet", true);
});
t.run("WordArt and shapes", function () {
	run("protectSheet", false);
	t.ok("its pictures", JSON.parse(eoEngine.previews("wordArt")).length > 5);
	var drawings = model().Drawings.length;
	run("wordArt", 1);
	t.eq("a drawing", model().Drawings.length, drawings + 1);
	eoEngine.insertShape("rect");
	run("changeShape", "ellipse");
	run("shapeTextPlace", "top");
	run("recalculate");
	run("protectSheet", true);
});
t.done();
