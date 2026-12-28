// document: editors-engine/tests/documents/links.pdf
// Links that describe themselves (as word processors write them) aren't comments
var doc = Asc.editor.getPDFDoc();
t.run("links aren't comments", function () {
	t.eq("the links", doc.annots.filter(function (annot) { return annot.IsLink(); }).length, 2);
	t.eq("no comments", eoEngine.getComments(), "[]");
	eoEngine.setCommentUser("1", "Ana");
	eoEngine.mouse(0, 0, 60, 80, 1, false, false);
	eoEngine.mouse(2, 0, 60, 80, 1, false, false);
	eoEngine.addComment("one");
	t.eq("a comment is", JSON.parse(eoEngine.getComments()).map(function (comment) { return comment.text; }).join(), "one");
});
t.noError("after it");
t.done();
