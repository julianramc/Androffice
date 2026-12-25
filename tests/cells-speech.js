// document: document-templates/sample/sample.xlsx
// Reading aloud: rows of cells as they are shown; what is selected, or the sheet from the active cell
function rows(r1, r2, c1, c2) {
	return JSON.parse(eoEngine.speechRows(r1, r2, c1, c2)).map(function (row) {
		return row.row + ":" + row.cells.map(function (cell) { return cell.col + "=" + cell.text; }).join(",");
	}).join("|");
}
t.run("rows", function () {
	eoEngine.addSheet("Speech");
	[["Name", "Price"], ["Bread", "2.5"], [], ["Milk", "=B2*2"]].forEach(function (row, r) {
		row.forEach(function (text, c) {
			eoEngine.selectCells(c, r, c, r);
			eoEngine.setCellText(text);
		});
	});
	t.eq("filled cells", rows(0, 10, 0, 10), "0:0=Name,1=Price|1:0=Bread,1=2.5|3:0=Milk,1=5");
	t.eq("some of them", rows(1, 3, 1, 1), "1:1=2.5|3:1=5");
	eoEngine.selectCells(1, 1, 1, 1);
	eoEngine.setNumberFormat("0.00%");
	t.eq("as shown", rows(1, 1, 1, 1), "1:1=250.00%");
	eoEngine.undo();
	eoEngine.selectCells(0, 1, 0, 1);
	eoEngine.hideRows(true);
	t.eq("without hidden rows", rows(0, 3, 0, 0), "0:0=Name|3:0=Milk");
	eoEngine.undo();
});
t.run("what to read", function () {
	eoEngine.selectCells(1, 1, 1, 1);
	var range = JSON.parse(eoEngine.speechRange());
	t.eq("the sheet from the active row", [range.c1, range.r1, range.r2, range.row].join(), "0,0,3,1");
	t.ok("all its columns", range.c2 >= 1);
	eoEngine.selectCells(0, 0, 1, 1);
	range = JSON.parse(eoEngine.speechRange());
	t.eq("the cells selected", [range.c1, range.r1, range.c2, range.r2, range.row].join(), "0,0,1,1,0");
	eoEngine.selectCells(0, 0, 16383, 1048575);
	range = JSON.parse(eoEngine.speechRange());
	t.eq("no further than what is filled", [range.c1, range.r1, range.r2, range.row].join(), "0,0,3,0");
	eoEngine.selectCells(5, 50, 5, 50);
	t.eq("from the start when nothing follows", JSON.parse(eoEngine.speechRange()).row, 0);
});
t.done();
