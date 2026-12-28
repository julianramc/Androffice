// document: editors-engine/tests/documents/no-unicode.pdf
// A page whose file doesn't tell which letters its text has: it stays as it is, since in other
// fonts it would become other letters
var doc = Asc.editor.getPDFDoc();
t.ok("the page looks as if it could be edited", eoEngine.canEditPage(0));
t.run("leaves the page as it is", function () {
	eoEngine.editPage(0);
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
	t.eq("no text boxes", (doc.GetPageInfo(0).drawings || []).length, 0);
	t.ok("nothing to undo", state.interface.CanUndo !== true);
	t.ok("nothing to redo", state.interface.CanRedo !== true);
	t.ok("so the app can tell", eoEngine.canEditPage(0));
});
t.done();
