// document: document-templates/sample/sample.pptx
// save: slides-tools.pptx
// The side panels' tools on slides
function run() {
	eoEngine.runTool.apply(eoEngine, arguments);
	t.noError(Array.prototype.join.call(arguments, " "));
	return JSON.parse(eoEngine.takeToolResult());
}
function presentation() { return Asc.editor.WordControl.m_oLogicDocument; }
t.run("the foot of the slides", function () {
	var footer = JSON.parse(eoEngine.getSlideFooter());
	t.eq("asked", typeof footer.number, "boolean");
	run("slideFooter", { number: true, date: true, footer: "Our company", onTitle: true }, true);
	footer = JSON.parse(eoEngine.getSlideFooter());
	t.eq("there", [footer.number, footer.date, footer.footer].join("|"), "true|true|Our company");
	run("slideFooter", { number: true, date: false, footer: "", onTitle: true }, true);
	footer = JSON.parse(eoEngine.getSlideFooter());
	t.eq("only the number", [footer.number, footer.date, footer.footer].join("|"), "true|false|");
});
t.run("a slide's place", function () {
	eoEngine.addSlide(0);
	var count = eoEngine.getPageCount(), last = presentation().Slides[count - 1].Get_Id();
	eoEngine.gotoSlide(count - 1);
	run("slideToStart");
	t.eq("first", presentation().Slides[0].Get_Id(), last);
	run("slideToEnd");
	t.eq("last", presentation().Slides[count - 1].Get_Id(), last);
	run("resetSlide");
});
t.run("WordArt and shapes", function () {
	t.ok("its pictures", JSON.parse(eoEngine.previews("wordArt")).length > 5);
	run("wordArt", 3);
	t.ok("its text to type over", t.state().selection.length > 0);
	eoEngine.insertShape("rect");
	run("changeShape", "ellipse");
	run("shapeTextPlace", "top");
	t.eq("one shape can't be joined", run("mergeShapes", "unite"), false);
	eoEngine.addSlide(0);
	eoEngine.insertShape("rect");
	eoEngine.setDrawingSize(60, 60);
	eoEngine.insertShape("ellipse");
	eoEngine.setDrawingSize(30, 90);
	var tree = presentation().Slides[presentation().CurPage].cSld.spTree, before = tree.length;
	presentation().Slides[presentation().CurPage].graphicObjects.resetSelection();
	[tree[before - 2], tree[before - 1]].forEach(function (shape) { presentation().Slides[presentation().CurPage].graphicObjects.selectObject(shape, 0); });
	t.eq("two can", run("mergeShapes", "unite"), true);
	t.eq("one is left", presentation().Slides[presentation().CurPage].cSld.spTree.length, before - 1);
});
t.run("about the file", function () {
	run("setProperties", { title: "Slides" });
	t.eq("its title", JSON.parse(eoEngine.getProperties()).title, "Slides");
	run("removeInk");
	run("fitPictures");
	run("removeComments");
});
t.done();
