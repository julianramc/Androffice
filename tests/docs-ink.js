// document: document-templates/sample/sample.docx
// save: docs-ink.docx
// Ink the app drew with a pen: strokes added whole, erased, undone; the text stays where it was
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
function inks() { return logicDocument.DrawingObjects.getDrawingObjects(0).filter(function (drawing) { return inkLines(drawing); }); }
// A wave from (x, y), 40 mm wide
var wave = function (x, y) { return [x, y, x + 5, y - 8, x + 10, y - 8, x + 15, y, x + 20, y + 8, x + 25, y + 8, x + 40, y]; };
var before = inks().length;

t.run("adds a stroke", function () {
	click(0, 42, 100);
	var cursor = t.state().cursor;
	eoEngine.addInk(0, wave(60, 200), "1E63D6", 0.7, 1);
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("one more", inks().length, before + 1);
	t.ok("modified", state.modified);
	t.ok("its page to draw again", state.dirtyPages[0] === true);
	t.eq("nothing selected", state.drawings.length, 0);
	t.ok("the cursor stays in the text", !!state.cursor && Math.abs(state.cursor.y1 - cursor.y1) < 1);
	t.eq("the pen is off", Asc.editor.isInkDrawerOn(), false);
});
t.run("with a chart selected", function () {
	click(0, 60, 150);
	t.eq("the chart", t.state().drawings.length, 1);
	eoEngine.addInk(0, wave(60, 230), "1E63D6", 0.7, 1);
	t.eq("deselected", t.state().drawings.length, 0);
	t.ok("the cursor is in the text", !!t.state().cursor);
	eoEngine.undo();
	t.eq("undone", inks().length, before + 1);
	click(0, 42, 100);
});
t.run("where it was drawn", function () {
	var lines = inkLines(inks()[before]);
	t.eq("a line", lines.length, 1);
	var line = lines[0], last = line.length - 2;
	t.ok("its start", Math.hypot(line[0] - 60, line[1] - 200) < 0.2);
	t.ok("its end", Math.hypot(line[last] - 100, line[last + 1] - 200) < 0.2);
	t.ok("its curves", Math.min.apply(null, line.filter(function (value, i) { return i % 2; })) < 196);
	var pen = inks()[before].pen;
	t.ok("its width", Math.abs(pen.w / 36000 - 0.7) < 0.01);
	t.eq("round ends", pen.cap, 1);
});
t.run("a dot", function () {
	eoEngine.addInk(0, [120, 200, 120.05, 200.05, 120.1, 200.1, 120.15, 200.15], "000000", 0.7, 1);
	t.noError("a dot");
	t.eq("added", inks().length, before + 2);
});
t.run("a marker", function () {
	eoEngine.addInk(0, [60, 215, 70, 215, 90, 215, 100, 215], "FFEB3B", 5, 0.4);
	t.noError("a marker");
	t.eq("added", inks().length, before + 3);
	t.eq("see-through", inks()[before + 2].pen.Fill.transparent, 102);
});
t.run("undo takes a stroke at a time", function () {
	eoEngine.undo();
	t.eq("the marker", inks().length, before + 2);
	eoEngine.redo();
	t.eq("again", inks().length, before + 3);
});
t.run("typing goes on in the text", function () {
	eoEngine.enterText("AfterInk");
	t.ok("in the text", documentText().indexOf("AfterInk") >= 0);
	t.eq("the strokes stay", inks().length, before + 3);
});
t.run("erases what the eraser touches", function () {
	eoEngine.eraseInk(0, [60, 180, 100, 180], 1.5);
	t.eq("nothing far from it", inks().length, before + 3);
	eoEngine.eraseInk(0, [80, 190, 80, 220], 1.5);
	t.noError("erasing");
	t.eq("the wave and the marker", inks().length, before + 1);
	eoEngine.undo();
	t.eq("back at once", inks().length, before + 3);
	eoEngine.eraseInk(0, [120, 199, 120, 201], 1.5);
	t.eq("the dot", inks().length, before + 2);
});
t.run("ready-made lines aren't ink", function () {
	eoEngine.insertShape("line");
	var count = logicDocument.DrawingObjects.getDrawingObjects(0).length;
	var line = logicDocument.DrawingObjects.getSelectedArray()[0];
	eoEngine.eraseInk(0, [line.x, line.y, line.x + line.extX, line.y + line.extY], 3);
	t.eq("the line stays", logicDocument.DrawingObjects.getDrawingObjects(0).length, count);
	eoEngine.undo();
});
t.run("many strokes", function () {
	var start = Date.now();
	for (var i = 0; i < 60; ++i)
		eoEngine.addInk(0, wave(20 + (i % 4) * 42, 30 + i * 4), "2E9E44", 0.5, 1);
	t.eq("all of them", inks().length, before + 62);
	console.log("60 strokes: " + (Date.now() - start) + " ms");
	for (i = 0; i < 60; ++i)
		eoEngine.undo();
	t.eq("undone", inks().length, before + 2);
});
t.done();
