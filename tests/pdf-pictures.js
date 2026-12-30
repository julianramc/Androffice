// document: editors-engine/tests/documents/signature-stamp.pdf
// A signature and a stamp are drawn by the picture they have in the file, until they are changed
var doc = Asc.editor.getPDFDoc();
t.run("what is drawn by its picture", function () {
	t.ok("the signature: " + eoEngine.pictureFields(0), /^\d+$/.test(eoEngine.pictureFields(0)));
	// 220 to 370 of 420 points, and 60 to 100 of 595 from the bottom
	t.eq("the stamp", eoEngine.stampAreas(0), "5238 8319 8810 8992");
	t.eq("a signed document", eoEngine.isSigned(), true);
	t.eq("on no other page", eoEngine.pictureFields(5) + eoEngine.stampAreas(5), "");
});
t.run("also once the page's text is editable", function () {
	eoEngine.editPage(0);
	t.eq("made editable", eoEngine.pageOrigin(0) + eoEngine.editPageProblem(), "-1");
	t.eq("still from the file's page", eoEngine.fileOrigin(0), 0);
	t.ok("the signature", /^\d+$/.test(eoEngine.pictureFields(0)));
	t.eq("the stamp", eoEngine.stampAreas(0), "5238 8319 8810 8992");
	eoEngine.undo();
});
t.run("not once it's changed", function () {
	var stamp = doc.GetPageInfo(0).annots.filter(function (annot) { return annot.IsStamp(); })[0];
	stamp.SetDrawFromStream(false, true);
	t.eq("the stamp", eoEngine.stampAreas(0), "");
	t.eq("without error", t.state().error, null);
});
t.done();
