// document: document-templates/sample/sample.pptx
// save: slides-format-tools.pptx
// Links, equations, sizes and copied formats on slides
function layout() { return JSON.parse(eoEngine.getDrawingLayout()); }
t.run("a text box with a link and an equation", function () {
	eoEngine.insertTextBox(0, 100, 100);
	eoEngine.enterText("See ");
	var target = JSON.parse(eoEngine.getLinkTarget());
	t.eq("a new link", target && target.exists, false);
	eoEngine.setLink("https://example.com", "this");
	t.noError("a link");
	eoEngine.enterText(" and ");
	eoEngine.setEquation("\\frac{a}{b}");
	t.noError("an equation");
	eoEngine.enterText(" end");
	t.noError("typing on");
});
t.run("a shape's size and angle", function () {
	eoEngine.insertShape("ellipse");
	eoEngine.setDrawingSize(50, 40);
	t.noError("size");
	t.ok("wide", layout() && Math.abs(layout().width - 50) < 0.1);
	eoEngine.rotateDrawing(90);
	t.noError("turning");
	t.eq("turned", layout().angle, 90);
	eoEngine.flipDrawing(false);
	t.noError("flipping");
	eoEngine.copyFormat();
	eoEngine.insertShape("rect");
	eoEngine.pasteFormat();
	t.noError("a shape's format");
});
t.done();
