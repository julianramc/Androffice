// The saved file has the pivot table, which can be changed and refreshed again
function text(col, row) {
	var ws = Asc.editor.wb.getWorksheet().model;
	return ws.getRange3(row, col, row, col).getValueWithFormat();
}
t.run("reopened", function () {
	eoEngine.showSheet(0);
	eoEngine.selectCells(0, 3, 0, 3);
	var pivot = JSON.parse(eoEngine.getPivot());
	t.ok("still a pivot table", !!pivot);
	t.eq("its rows", pivot.rows.join(), "0");
	t.eq("its value", text(1, 4), "155");
	eoEngine.setPivot({ rows: [1], columns: [], filters: [], values: [{ field: 2, function: "Sum", name: "Total sales" }] });
	t.noError("changed");
	eoEngine.selectCells(0, 3, 0, 3);
	t.eq("other rows", JSON.parse(eoEngine.getPivot()).rows.join(), "1");
});
t.done();
