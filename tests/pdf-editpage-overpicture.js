// document: $OUT_DIR/docs-pdf.pdf
// save: pdf-editpage-overpicture.pdf
// A page that would look different as text boxes, shapes and pictures: only its text becomes text
// boxes, over a picture of the rest that the engine draws
var doc = Asc.editor.getPDFDoc();
function drawings() { return doc.GetPageInfo(0).drawings || []; }
function text(drawing) {
	var content = drawing.getDocContent && drawing.getDocContent();
	return content ? content.GetText({ "ParaSeparator": " " }) : "";
}
t.run("needs the picture", function () {
	eoEngine.editPageOverPicture(0);
	t.eq("the app can tell why", eoEngine.editPageProblem(), "changed");
	t.eq("the page stays", eoEngine.pageOrigin(0), 0);
});
t.run("asks the engine for it", function () {
	eoEngine.preparePagePicture(0);
	t.ok("asked", window.eoPagePicture === true);
	t.eq("the page in the file", eoEngine.takePagePicture(), 0);
	t.ok("once", window.eoPagePicture === false);
	eoEngine.pagePictureWritten("page-1.png", 1654, 2339);
});
t.run("puts the text over it", function () {
	eoEngine.editPageOverPicture(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	t.eq("drawn by sdkjs", eoEngine.pageOrigin(0), -1);
	var first = drawings()[0], size = [eoEngine.getPageWidth(0), eoEngine.getPageHeight(0)];
	first.Recalculate();
	t.ok("the picture behind", first.IsImage() && first.getRasterImageId && first.getRasterImageId() === "page-1.png");
	t.ok("as big as the page", Math.abs(first.extX - size[0]) < 0.5 && Math.abs(first.extY - size[1]) < 0.5 && Math.abs(first.x) < 0.5 && Math.abs(first.y) < 0.5);
	t.ok("only text over it", drawings().length > 1 && drawings().slice(1).every(function (drawing) { return text(drawing).trim() !== ""; }));
	var state = t.state();
	t.ok("an undo step", state.interface.CanUndo === true);
	eoEngine.undo();
	t.eq("undone", eoEngine.pageOrigin(0), 0);
	eoEngine.redo();
	t.eq("done again", eoEngine.pageOrigin(0), -1);
});
t.run("edits its text", function () {
	var box = drawings().filter(function (drawing) { return text(drawing).indexOf("key tools") >= 0; })[0];
	box.Recalculate();
	click(0, box.x + 30, box.y + 3);
	eoEngine.commitText("Edited");
	t.noError("typing");
	t.ok("typed", text(box).indexOf("Edited") >= 0);
});
t.run("doesn't pick the picture up", function () {
	click(0, eoEngine.getPageWidth(0) - 2, eoEngine.getPageHeight(0) - 2);
	t.eq("nothing selected", t.state().drawings.length, 0);
});
t.done();
