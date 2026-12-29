// document: $OUT_DIR/docs-pdf.pdf
// save: pdf-pages.pdf
// The side panels' tools on a PDF: its pages, shapes and pictures on them
var count = eoEngine.getPageCount();
t.run("a blank page", function () {
	eoEngine.insertPage(1);
	t.noError("after the first one");
	t.eq("one more", eoEngine.getPageCount(), count + 1);
	eoEngine.insertPage(0);
	t.noError("before the first one");
	t.eq("two more", eoEngine.getPageCount(), count + 2);
	eoEngine.deletePage(0);
	t.noError("without it");
	t.eq("one more again", eoEngine.getPageCount(), count + 1);
});
t.run("a page turned", function () {
	eoEngine.rotatePage(1, 90);
	t.noError("to the right");
	eoEngine.rotatePage(1, 270);
	t.noError("and to the left");
	eoEngine.rotatePage(1, 90);
	eoEngine.undo();
	t.noError("undone");
	eoEngine.redo();
	t.noError("again");
	t.eq("as many", eoEngine.getPageCount(), count + 1);
});
t.run("shapes on a page", function () {
	eoEngine.setCurrentPage(0);
	eoEngine.insertShape("rect");
	t.noError("a rectangle");
	t.eq("selected", t.state().drawings.length, 1);
	eoEngine.setShapeFill("FFCC00");
	t.noError("its colour");
	eoEngine.insertShape("ellipse");
	eoEngine.insertShape("line");
	t.noError("others");
	eoEngine.deleteSelection();
	t.noError("one less");
});
t.done();
