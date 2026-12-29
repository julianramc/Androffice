// document: editors-engine/tests/documents/links.pdf
// Text that is a link can be tapped to change it once its page is editable
var doc = Asc.editor.getPDFDoc();
t.run("puts the cursor in the text of a link", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	var links = doc.GetPageInfo(0).annots.filter(function (annot) { return annot.IsLink(); });
	t.ok("links", links.length > 0);
	links.forEach(function (link, i) {
		var rect = link._rect, scale = 25.4 / 72;
		click(0, (rect[0] + rect[2]) / 2 * scale, (rect[1] + rect[3]) / 2 * scale);
		t.ok("a cursor in link " + (i + 1), t.state().cursor !== null);
		eoEngine.commitText("X");
		t.noError("typing");
	});
	var typed = 0;
	doc.GetPageInfo(0).drawings.forEach(function (drawing) {
		var content = drawing.getDocContent && drawing.getDocContent();
		typed += content ? content.GetText({}).split("X").length - 1 : 0;
	});
	t.ok("typed in them: " + typed, typed >= links.length);
});
t.done();
