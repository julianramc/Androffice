// document: editors-engine/tests/documents/sizes-apart.pdf
// save: pdf-sizes-apart.pdf
// Pages whose sizes are kept apart in the file, as iLovePDF leaves them. Core's writer ended the app
// when a link or an annotation of theirs was saved, and made their paper an A4
t.run("marks a page with a link, edits the other", function () {
	eoEngine.find("Segunda", true, false, true);
	eoEngine.markup("highlight", "FFEB3B");
	t.noError("marking");
	eoEngine.endFind();
	eoEngine.editPage(1);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
});
t.done();
