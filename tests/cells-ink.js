// document: document-templates/sample/sample.xlsx
// save: cells-ink.xlsx
// Ink on a sheet, in sheet millimeters: added, erased, undone; the cells stay selected
function inks() {
	return Asc.editor.wb.getWorksheet().objectRender.controller.getDrawingObjects(0).filter(function (drawing) { return inkLines(drawing); });
}
t.run("adds a stroke", function () {
	eoEngine.selectCells(1, 2, 1, 2);
	var before = t.state().sheet.objects.length;
	eoEngine.addInk(0, [40, 60, 50, 50, 60, 50, 70, 60], "1E63D6", 0.7, 1);
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("ink", inks().length, 1);
	t.ok("modified", state.modified);
	t.eq("a drawing of the sheet", state.sheet.objects.length, before + 1);
	t.ok("the sheet to draw again", state.dirtyPages[0] === true);
	t.eq("nothing selected", state.drawings.length, 0);
	t.eq("the cell stays selected", [state.sheet.col, state.sheet.row].join(), "1,2");
	var line = inkLines(inks()[0])[0];
	t.ok("in its place", Math.hypot(line[0] - 40, line[1] - 60) < 0.3);
});
t.run("erases and undoes", function () {
	eoEngine.eraseInk(0, [55, 45, 55, 65], 1);
	t.noError("erasing");
	t.eq("erased", inks().length, 0);
	eoEngine.undo();
	t.eq("back", inks().length, 1);
});
t.run("typing goes into the cell", function () {
	eoEngine.setCellText("AfterInk");
	t.eq("the cell", t.state().sheet.text, "AfterInk");
});
t.done();
