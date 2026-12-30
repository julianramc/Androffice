// document: editors-engine/tests/documents/text-below.pdf
// Text under a shape that it is seen through can be tapped to change it once its page is editable
var doc = Asc.editor.getPDFDoc();
t.run("puts the cursor in it", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	var drawings = doc.GetPageInfo(0).drawings, below = null, place = -1;
	drawings.forEach(function (drawing, i) {
		var content = drawing.getDocContent && drawing.getDocContent();
		if (content && content.GetText({}).indexOf("debajo") >= 0) {
			below = drawing;
			place = i;
		}
	});
	t.ok("the text", below !== null);
	t.ok("a shape over it", place < drawings.length - 1);
	below.Recalculate();
	click(0, below.x + below.extX / 2, below.y + below.extY / 2);
	t.ok("a cursor", t.state().cursor !== null);
	eoEngine.commitText("X");
	t.noError("typing");
	t.ok("typed", below.getDocContent().GetText({}).indexOf("X") >= 0);
});
t.run("the shape beside it", function () {
	click(0, 10, 100);
	click(0, 110, 58);
	t.eq("is selected", t.state().drawings.length, 1);
});
t.done();
