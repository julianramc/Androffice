// document: editors-engine/tests/documents/scanned.pdf
// A scanned page, with the text a program read from it unseen over the picture: there are no letters
// to change, so it stays as it is and the app can tell why
var doc = Asc.editor.getPDFDoc();
t.ok("the page looks as if it could be edited", eoEngine.canEditPage(0));
t.run("leaves the page as it is", function () {
	eoEngine.editPage(0);
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("the app can tell why", eoEngine.editPageProblem(), "picture");
	t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
	t.eq("nothing added", (doc.GetPageInfo(0).drawings || []).length, 0);
	t.ok("nothing to undo", state.interface.CanUndo !== true);
	t.eq("no text boxes", eoEngine.textBoxFrames(), "[]");
});
t.done();
