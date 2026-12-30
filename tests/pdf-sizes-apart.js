// document: editors-engine/tests/documents/sizes-apart.pdf
// save: pdf-sizes-apart.pdf
// Pages whose sizes are kept apart in the file, as iLovePDF leaves them. Core's writer ended the app
// when a link or an annotation of theirs was saved, and made their paper an A4
t.run("marks a page with a link, edits the other", function () {
	eoEngine.find("Segunda", true, false, true);
	// What is found isn't selected yet
	var match = t.state().selection[0], xs = match.points.filter(function (value, i) { return i % 2 === 0; }), ys = match.points.filter(function (value, i) { return i % 2 === 1; });
	eoEngine.endFind();
	t.eq("on the first page", match.page, 0);
	var middle = (Math.min.apply(null, ys) + Math.max.apply(null, ys)) / 2;
	eoEngine.select(0, Math.min.apply(null, xs) + 0.2, middle, 0, Math.max.apply(null, xs) - 0.2, middle);
	eoEngine.markup("highlight", "FFEB3B");
	t.noError("marking");
	t.ok("marked", Asc.editor.getPDFDoc().GetPageInfo(0).annots.some(function (annot) { return annot.IsHighlight(); }));
	eoEngine.editPage(1);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
});
t.done();
