// document: document-templates/sample/sample.pptx
// save: slides-ink.pptx
// Ink on slides: added to the slide drawn on, erased, undone
var presentation = Asc.editor.WordControl.m_oLogicDocument;
function inks(slide) { return presentation.Slides[slide].graphicObjects.getDrawingObjects(slide).filter(function (drawing) { return inkLines(drawing); }); }
t.run("adds strokes to the slide drawn on", function () {
	eoEngine.gotoSlide(0);
	t.ok("not modified yet", !t.state().modified);
	eoEngine.addInk(0, [40, 40, 50, 30, 60, 30, 70, 40], "E53935", 0.7, 1);
	t.noError("a stroke");
	t.eq("on the first", inks(0).length, 1);
	// The app asks to save only what is reported
	t.ok("modified", t.state().modified);
	t.ok("can be undone", t.state().interface.CanUndo);
	eoEngine.addSlide();
	eoEngine.gotoSlide(0);
	eoEngine.addInk(1, [40, 60, 50, 50, 60, 50, 70, 60], "E53935", 0.7, 1);
	var state = t.state();
	t.eq("on the second", inks(1).length, 1);
	t.eq("which is the current one", state.currentPage, 1);
	t.ok("to draw again", state.dirtyPages[1] === true);
	t.eq("nothing selected", state.drawings.length, 0);
	var line = inkLines(inks(1)[0])[0];
	t.ok("in its place", Math.hypot(line[0] - 40, line[1] - 60) < 0.2);
});
t.run("erases and undoes", function () {
	eoEngine.eraseInk(1, [40, 45, 70, 65], 1);
	t.noError("erasing");
	t.eq("erased", inks(1).length, 0);
	t.eq("the other slide's stays", inks(0).length, 1);
	eoEngine.undo();
	t.eq("back", inks(1).length, 1);
	eoEngine.undo();
	t.eq("undone", inks(1).length, 0);
	eoEngine.redo();
	t.eq("again", inks(1).length, 1);
});
t.done();
