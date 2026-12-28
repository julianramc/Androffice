// document: editors-engine/tests/documents/subset-fonts.pdf
// A page made editable that the app doesn't want so (it looks different) goes back to the file's
var doc = Asc.editor.getPDFDoc();
function drawings() { return (doc.GetPageInfo(0).drawings || []).length; }
t.run("the page goes back to how it was", function () {
	eoEngine.editPage(0);
	t.eq("made editable", eoEngine.editPageProblem(), "");
	t.ok("with text boxes", drawings() > 0 && !eoEngine.canEditPage(0));
	eoEngine.leavePage();
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("the app can tell why", eoEngine.editPageProblem(), "changed");
	t.eq("no text boxes", drawings(), 0);
	t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
	t.ok("nothing to undo", state.interface.CanUndo !== true);
	t.ok("nothing to redo", state.interface.CanRedo !== true);
	t.ok("it can be tried again", eoEngine.canEditPage(0));
});
t.run("only right after it", function () {
	eoEngine.leavePage();
	t.eq("without error", t.state().error, null);
	eoEngine.editPage(0);
	var count = drawings();
	t.ok("made editable again", count > 0);
	eoEngine.addFreeText(0, 20, 20);
	eoEngine.leavePage();
	t.ok("not once something else was done", !eoEngine.canEditPage(0) && drawings() >= count);
});
t.done();
