// document: editors-engine/tests/documents/signature-stamp.pdf
// A signature and a stamp are drawn by the picture they have in the file, until they are changed
var doc = Asc.editor.getPDFDoc();
t.run("what is drawn by its picture", function () {
	t.ok("the signature: " + eoEngine.pictureFields(0), /^\d+$/.test(eoEngine.pictureFields(0)));
	t.ok("the stamp: " + eoEngine.pictureAnnotations(0), /^\d+$/.test(eoEngine.pictureAnnotations(0)));
	t.eq("on no other page", eoEngine.pictureFields(5) + eoEngine.pictureAnnotations(5), "");
});
t.run("not once it's changed", function () {
	var stamp = doc.GetPageInfo(0).annots.filter(function (annot) { return annot.IsStamp(); })[0];
	stamp.SetDrawFromStream(false);
	t.eq("the stamp", eoEngine.pictureAnnotations(0), "");
	t.eq("without error", t.state().error, null);
});
