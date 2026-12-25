// document: document-templates/sample/sample.xlsx
// The keyboard on cells: Ctrl with the arrows, Ctrl+End, filling down and right, today's date
function at() { var sheet = t.state()["sheet"]; return [sheet["col"], sheet["row"]].join(); }
function selected() { var sheet = t.state()["sheet"]; return [sheet["c1"], sheet["r1"], sheet["c2"], sheet["r2"]].join(); }
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function valueAt(col, row) { return Asc.editor.wb.getWorksheet().model.getCell3(row, col).getValue(); }
eoEngine.addSheet("Keyboard test");
// B2:B4 filled, B8 too; C2 filled
[[1, 1, "1"], [1, 2, "2"], [1, 3, "3"], [1, 7, "8"], [2, 1, "=B2*2"]].forEach(function (cell) { put(cell[0], cell[1], cell[2]); });
t.run("jumps to where the filled cells end", function () {
	eoEngine.selectCells(1, 1, 1, 1);
	eoEngine.jumpSelection(0, 1, false);
	t.eq("the last of the three", at(), "1,3");
	eoEngine.jumpSelection(0, 1, false);
	t.eq("over the empty ones", at(), "1,7");
	eoEngine.jumpSelection(0, 1, false);
	t.eq("the last row", at(), "1,1048575");
	eoEngine.jumpSelection(0, -1, false);
	t.eq("back", at(), "1,7");
	eoEngine.selectCells(0, 1, 0, 1);
	eoEngine.jumpSelection(1, 0, false);
	t.eq("from an empty cell to the next filled one", at(), "1,1");
	eoEngine.jumpSelection(-1, 0, false);
	t.eq("the first column", at(), "0,1");
});
t.run("passes over hidden rows", function () {
	eoEngine.selectRows(3, 3);
	eoEngine.hideRows(true);
	eoEngine.selectCells(1, 1, 1, 1);
	eoEngine.jumpSelection(0, 1, false);
	t.eq("the last one shown", at(), "1,2");
	eoEngine.undo();
});
t.run("extends the selection", function () {
	eoEngine.selectCells(1, 1, 1, 1);
	eoEngine.jumpSelection(0, 1, true);
	t.eq("the column's cells", selected(), "1,1,1,3");
	t.eq("the active cell stays", at(), "1,1");
	eoEngine.jumpSelection(1, 0, true);
	t.ok("to the right too", selected().indexOf("1,1,") === 0 && selected() !== "1,1,1,3");
});
t.run("goes to the last cell", function () {
	eoEngine.selectLastCell(false);
	t.eq("the corner", at(), "2,7");
	eoEngine.selectCells(0, 0, 0, 0);
	eoEngine.selectLastCell(true);
	t.eq("all to it", selected(), "0,0,2,7");
});
t.run("fills down and right", function () {
	eoEngine.selectCells(2, 1, 2, 3);
	eoEngine.fillCells(true);
	t.eq("the formula follows its row", [valueAt(2, 1), valueAt(2, 2), valueAt(2, 3)].join(), "2,4,6");
	eoEngine.selectCells(1, 7, 3, 7);
	eoEngine.fillCells(false);
	t.eq("the value to the right", [valueAt(1, 7), valueAt(2, 7), valueAt(3, 7)].join(), "8,8,8");
	eoEngine.undo();
	t.eq("undone", valueAt(3, 7), "");
});
t.run("writes the date and the time", function () {
	eoEngine.selectCells(5, 0, 5, 0);
	eoEngine.insertDate(false);
	t.ok("a date is a number", Number(valueAt(5, 0)) > 40000);
	eoEngine.selectCells(5, 1, 5, 1);
	eoEngine.insertDate(true);
	var time = Number(valueAt(5, 1));
	t.ok("a time is part of a day", time >= 0 && time < 1);
});
t.noError("keyboard");
t.done();
