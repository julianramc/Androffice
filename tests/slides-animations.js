// document: document-templates/new/en-US/new.pptx
// save: slides-animations.pptx
// Shapes in line, the lines they are moved by, and their animations and how these play
var slide = Asc.editor.WordControl.m_oLogicDocument.Slides[0];
function shapes() { return slide.cSld.spTree.slice(-3); }
function animations() { return JSON.parse(eoEngine.getAnimations()); }
function show() { return JSON.parse(eoEngine.slideShow(0)); }
function center(drawing) { return [drawing.x + drawing.extX / 2, drawing.y + drawing.extY / 2]; }
function choose(index, add) {
	var place = center(shapes()[index]);
	eoEngine.mouse(0, 0, place[0], place[1], 1, !!add, false);
	eoEngine.mouse(2, 0, place[0], place[1], 1, !!add, false);
}
function place(index, x, y) {
	var drawing = shapes()[index];
	AscFormat.CheckSpPrXfrm(drawing);
	drawing.spPr.xfrm.setOffX(x);
	drawing.spPr.xfrm.setOffY(y);
	drawing.spPr.xfrm.setExtX(40);
	drawing.spPr.xfrm.setExtY(20);
	drawing.recalculate();
}
t.run("in line", function () {
	eoEngine.insertShape("rect");
	eoEngine.insertShape("ellipse");
	eoEngine.insertShape("rect");
	t.noError("shapes");
	place(0, 20, 100);
	place(1, 70, 120);
	place(2, 220, 150);
	choose(0);
	choose(1, true);
	choose(2, true);
	t.eq("three selected", t.state().drawings.length, 3);
	eoEngine.alignDrawings("top");
	t.noError("aligned");
	t.eq("at the top", shapes().map(function (drawing) { return Math.round(drawing.y); }).join(), "100,100,100");
	eoEngine.alignDrawings("across");
	t.eq("the same space between", shapes().map(function (drawing) { return Math.round(drawing.x); }).join(), "20,120,220");
	eoEngine.undo();
	t.eq("undone", Math.round(shapes()[1].x), 70);
	eoEngine.escape ? eoEngine.escape() : eoEngine.keyDown(27, false, false);
	choose(1);
	eoEngine.alignDrawings("center");
	var width = Asc.editor.WordControl.m_oLogicDocument.GetWidthMM();
	t.ok("one by the slide: " + center(shapes()[1])[0], Math.abs(center(shapes()[1])[0] - width / 2) < 0.1);
	eoEngine.undo();
});
t.run("lines while moving", function () {
	choose(1);
	var from = center(shapes()[1]);
	eoEngine.mouse(0, 0, from[0], from[1], 1, false, false);
	eoEngine.mouse(1, 0, from[0] + 3, from[1] + 30, 1, false, false);
	eoEngine.mouse(1, 0, from[0] + 3, from[1] + 0.3, 1, false, false);
	var guides = t.state().guides;
	t.ok("the others' height: " + JSON.stringify(guides), guides.some(function (guide) { return guide[0] === 1 && guide[1] >= 99 && guide[1] <= 121; }));
	eoEngine.mouse(2, 0, from[0] + 3, from[1] + 0.3, 1, false, false);
	t.eq("none afterwards", t.state().guides.length, 0);
});
t.run("animations", function () {
	t.eq("none", animations().length, 0);
	t.eq("a slide without any is one picture", JSON.stringify([show().layers, show().steps]), "[[null],[[]]]");
	choose(0);
	eoEngine.addAnimation("entrance", 10, 0);
	t.noError("fade");
	choose(1);
	eoEngine.addAnimation("entrance", 2, 8);
	t.noError("fly in");
	eoEngine.changeAnimation(1, { start: "after", duration: 1000, delay: 200 });
	t.noError("changed");
	choose(2);
	eoEngine.addAnimation("emphasis", 8, 0);
	eoEngine.addAnimation("exit", 1, 0);
	var all = animations();
	t.eq("in order", all.map(function (one) { return one.kind + one.preset; }).join(), "entrance10,entrance2,emphasis8,exit1");
	t.eq("the second", [all[1].start, all[1].duration, all[1].delay].join(), "after,1000,200");
	t.eq("whose", all.map(function (one) { return one.selected; }).join(), "false,false,true,true");
	eoEngine.moveAnimation(3, true);
	t.eq("earlier", animations().map(function (one) { return one.kind; }).join(), "entrance,entrance,exit,emphasis");
	eoEngine.undo();
	eoEngine.removeAnimation(3);
	t.eq("removed", animations().length, 3);
	eoEngine.undo();
	t.eq("undone", animations().length, 4);
});
t.run("playing", function () {
	var shown = show();
	t.eq("the slide, then each that moves", shown.layers.map(function (area) { return area ? "moves" : "stays"; }).join(), "stays,moves,moves,moves");
	t.eq("the start and three clicks", shown.steps.length, 4);
	t.eq("hidden at first", JSON.stringify(shown.steps[0]), JSON.stringify([[0, [[1, false, null, 1, null], [2, false, null, 1, null]]]]));
	var first = shown.steps[1], faded = first.filter(function (frame) { return frame[1].some(function (change) { return change[0] === 1 && change[5 - 1] && change[4][0] === "fade"; }); });
	t.ok("fades: " + faded.length + " " + JSON.stringify(first[1]), faded.length > 5);
	var flight = [];
	first.forEach(function (frame) { frame[1].forEach(function (change) { if (change[0] === 2 && change[2]) flight.push([frame[0], change[2][4], change[2][5]]); }); });
	t.ok("flies after it: " + JSON.stringify(flight.slice(0, 2)), flight.length > 10 && flight[0][0] > 600 && flight[0][2] !== flight[flight.length - 1][2]);
	var last = shown.steps[3], end = last[last.length - 1][1];
	t.eq("gone at the end", JSON.stringify(end), JSON.stringify([[3, false, null, 1, null]]));
	t.eq("the slide is as it was", animations().length + " " + t.state().modified, "4 true");
	// The parts are drawn by themselves
	eoEngine.setLayer(1);
	t.ok("a layer", eoEngine.slideShow(0) !== "null");
	eoEngine.setLayer(-1);
});
t.done();
