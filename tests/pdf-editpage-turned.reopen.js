// The saved pages: still turned, with their text
var doc = Asc.editor.getPDFDoc();
t.run("reopened", function () {
	t.eq("pages", doc.Viewer.file.pages.map(function (page) { return page.Rotate; }).join(), "90,180,270");
	[90, 180, 270].forEach(function (turn, page) {
		eoEngine.editPage(page);
		t.eq("editable again", eoEngine.editPageProblem(), "");
		var text = doc.GetPageInfo(page).drawings.map(function (drawing) { var content = drawing.getDocContent && drawing.getDocContent(); return content ? content.GetText() : ""; }).join(" ");
		t.ok("its text: " + text, text.indexOf("Turned page " + turn) >= 0);
	});
});
t.done();
