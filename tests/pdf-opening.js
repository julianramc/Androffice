// document: editors-engine/tests/documents/many-words.pdf
// within: 40
// A PDF opens at once, whatever is on its pages: they aren't converted to find out what it is
var doc = Asc.editor.getPDFDoc();
t.run("opened in the PDF editor", function () {
	t.eq("a page", doc.Viewer.file.pages.length, 1);
	t.ok("its text can be made editable", eoEngine.canEditPage(0));
});
t.run("so many lines aren't all for screen readers", function () {
	var count = JSON.parse(eoEngine.textBlocks(0)).length;
	t.ok("some, not all: " + count, count > 100 && count <= 1000);
});
t.done();
