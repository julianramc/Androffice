// document: editors-engine/tests/documents/polygon-note.pdf
// An annotation that sdkjs can't read doesn't keep the PDF from opening: the others are there
var doc = Asc.editor.getPDFDoc();
t.eq("the PDF editor", eoEngine.kind, "pdf");
t.eq("its page", eoEngine.getPageCount(), 1);
t.eq("the note", JSON.parse(eoEngine.getComments()).map(function (comment) { return comment.text; }).join(), "Una nota");
t.eq("read whole", eoEngine.getState().length > 0 && doc.Viewer.IsOpenAnnotsInProgress, false);
t.run("can be edited", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
});
t.done();
