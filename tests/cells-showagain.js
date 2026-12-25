// document: document-templates/sample/sample.xlsx
// Another view takes the spreadsheet over: it gets the sheet's columns and rows, told once otherwise
t.run("tells the sheet's geometry again", function () {
	eoEngine.selectCells(0, 0, 0, 0);
	eoEngine.setCellText("Kept");
	t.state();
	t.eq("told once", t.state().sheet.geometry, undefined);
	eoEngine.showAgain();
	var state = t.state();
	t.eq("without error", state.error, null);
	t.ok("columns", state.sheet.geometry && state.sheet.geometry.cols.length > 1);
	t.ok("rows", state.sheet.geometry && state.sheet.geometry.rows.length > 1);
	t.eq("the cell", state.sheet.text, "Kept");
	t.ok("still modified", state.modified);
	t.ok("still to undo", state["interface"].CanUndo);
	t.eq("once more", t.state().sheet.geometry, undefined);
});
t.done();
