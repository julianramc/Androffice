// document: editors-engine/tests/documents/default-width.pdf
// save: pdf-editpage-widths.pdf
// A font that only tells how wide its letters are once for all of them ("DW", as fixed width ones
// do): once a page is edited and saved, its letters are where they were
t.run("edits a line", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	var box = Asc.editor.getPDFDoc().GetPageInfo(0).drawings.filter(function (drawing) { return drawing.getDocContent().GetText({}).indexOf("Nota") >= 0; })[0];
	box.Recalculate();
	click(0, box.x + box.extX / 2, box.y + box.extY - 2);
	eoEngine.keyDown(35, false, true);
	eoEngine.commitText(" 89");
	t.noError("typing");
});
t.done();
