// document: document-templates/new/en-US/new.docx
// save: docs-drawing-layout.docx
// The place of a shape in the text, its size and turning it
function layout() { return JSON.parse(eoEngine.getDrawingLayout()); }
t.run("wrapping", function () {
	t.eq("nothing selected", layout(), null);
	eoEngine.enterText("Some text around the shape. ");
	eoEngine.insertShape("rect");
	t.eq("selected", t.state().drawings.length, 1);
	[0, 1, 4, 5, 6].forEach(function (wrap) {
		eoEngine.setDrawingWrap(wrap);
		t.noError("wrap " + wrap);
		t.eq("wrap " + wrap, layout().wrap, wrap);
	});
	t.eq("still selected", t.state().drawings.length, 1);
});
t.run("size and angle", function () {
	eoEngine.setDrawingSize(60, 30);
	t.noError("size");
	t.ok("wide " + layout().width, Math.abs(layout().width - 60) < 0.1);
	t.ok("high", Math.abs(layout().height - 30) < 0.1);
	eoEngine.rotateDrawing(90);
	t.noError("turning");
	t.eq("turned", layout().angle, 90);
	eoEngine.flipDrawing(true);
	t.noError("flipping");
	eoEngine.undo();
	eoEngine.undo();
	t.eq("undone", layout() ? layout().angle : 0, 0);
});
t.done();
