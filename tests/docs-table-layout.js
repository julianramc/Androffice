// document: document-templates/new/en-US/new.docx
// save: docs-table-layout.docx
// Tables' widths, heights, header rows, splitting and moving their borders
function table() { return JSON.parse(eoEngine.getTableLayout()); }
function borders() { return t.state()["structure"]["table"]; }
function near(name, actual, expected) { t.ok(name + ": " + actual + ", expected " + expected, Math.abs(actual - expected) < 0.2); }
function widths(list) { return list.slice(1).map(function (x, i) { return x - list[i]; }); }
t.run("outside of a table", function () {
	t.eq("no layout", table(), null);
	t.eq("no borders", borders(), null);
});
eoEngine.insertTable(3, 3, "");
eoEngine.keyDown(36, false, true); // Ctrl+Home: the first cell
t.run("a column's width and a row's height", function () {
	t.eq("its borders", [borders()["columns"].length, borders()["rows"].length, borders()["page"]].join(), "4,4,0");
	eoEngine.setTableColumnWidth(30);
	t.noError("width");
	near("wide", table()["columnWidth"], 30);
	near("its border", widths(borders()["columns"])[0], 30);
	eoEngine.setTableRowHeight(15);
	t.noError("height");
	near("high", table()["rowHeight"], 15);
	eoEngine.undo();
	eoEngine.undo();
});
t.run("the first rows are repeated on each page", function () {
	t.eq("not yet", table()["headerRow"], false);
	eoEngine.setTableHeaderRow(true);
	t.eq("repeated", table()["headerRow"], true);
	eoEngine.setTableHeaderRow(false);
	t.eq("not any more", table()["headerRow"], false);
});
t.run("the parts a style formats", function () {
	var last = table()["look"]["LastRow"];
	eoEngine.setTableLook("LastRow", !last);
	t.eq("changed", table()["look"]["LastRow"], !last);
	t.eq("the others stay", table()["look"]["FirstRow"], true);
});
t.run("moving borders by hand", function () {
	var before = borders();
	eoEngine.moveTableBorder(true, 1, 12);
	t.noError("a border between");
	var after = borders();
	near("the first is wider", widths(after["columns"])[0], widths(before["columns"])[0] + 12);
	near("the second narrower", widths(after["columns"])[1], widths(before["columns"])[1] - 12);
	near("the table as wide", after["columns"][3], before["columns"][3]);
	eoEngine.moveTableBorder(true, 3, -20);
	near("the last one", borders()["columns"][3], before["columns"][3] - 20);
	eoEngine.moveTableBorder(false, 1, 10);
	t.noError("a row's");
	near("higher", widths(borders()["rows"])[0], widths(before["rows"])[0] + 10);
	eoEngine.moveTableBorder(true, 1, -500);
	t.ok("not less than nothing", widths(borders()["columns"])[0] > 1);
	for (var i = 0; i < 4; ++i)
		eoEngine.undo();
	near("undone", borders()["columns"][1], before["columns"][1]);
	near("in one step each", borders()["rows"][1], before["rows"][1]);
});
t.run("as wide as each other", function () {
	eoEngine.setTableColumnWidth(20);
	eoEngine.tableAction("select");
	eoEngine.distributeTableCells(true);
	t.noError("columns");
	eoEngine.keyDown(36, false, true);
	var all = widths(borders()["columns"]);
	near("the first and the last", all[0], all[2]);
});
t.run("splitting a cell", function () {
	eoEngine.keyDown(36, false, true);
	t.eq("it can be", table()["canSplit"], true);
	eoEngine.splitTableCells(3, 2);
	t.noError("split");
	t.eq("a row more, two cells more", [borders()["columns"].length, borders()["rows"].length].join(), "6,5");
});
t.done();
