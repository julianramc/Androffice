// document: $OUT_DIR/docs-pdf.pdf
// save: pdf-ink.pdf
// Ink on a PDF, as annotations: added, erased, undone
var doc = Asc.editor.getPDFDoc();
function inks() { return doc.annots.filter(function (annot) { return annot.IsInk(); }); }
var before = inks().length;
t.run("adds a stroke", function () {
	eoEngine.addInk(0, [40, 60, 50, 50, 60, 50, 70, 60], "1E63D6", 0.7, 1);
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("an annotation", inks().length, before + 1);
	t.ok("modified", state.modified);
	t.ok("the page to draw again", state.dirtyPages[0] === true);
	t.eq("the pen is off", state.pdf.ink, false);
	var path = inks()[before].GetInkPoints()[0], last = path.length - 2, mm = 25.4 / 72;
	t.ok("in its place", Math.hypot(path[0] * mm - 40, path[1] * mm - 60) < 0.2);
	t.ok("to its end", Math.hypot(path[last] * mm - 70, path[last + 1] * mm - 60) < 0.2);
	t.ok("a smooth line", path.length > 12);
});
t.run("erases and undoes", function () {
	eoEngine.addInk(0, [40, 80, 50, 80, 60, 80, 70, 80], "FFEB3B", 5, 0.4);
	t.eq("a marker's", inks().length, before + 2);
	eoEngine.eraseInk(0, [55, 100, 65, 100], 1);
	t.eq("nothing far from it", inks().length, before + 2);
	eoEngine.eraseInk(0, [55, 45, 55, 85], 1);
	t.noError("erasing");
	t.eq("both", inks().length, before);
	eoEngine.undo();
	t.eq("back at once", inks().length, before + 2);
});
t.done();
