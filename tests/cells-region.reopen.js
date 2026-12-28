// The file is the same everywhere: English signs and names again
function typed(col, row) {
	eoEngine.selectCells(col, row, col, row);
	return t.state().sheet.text;
}
t.run("reopened", function () {
	t.eq("a number", typed(1, 0), "1.5");
	t.eq("a formula", typed(1, 3), "=SUM(B1,B3)");
	t.eq("with a text", typed(1, 4), "=IF(TRUE,\"SUM(1)\",IF(FALSE,1,2))");
});
t.done();
