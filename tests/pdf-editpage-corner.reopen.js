// The PDF pdf-editpage-corner.js saved: the three pages still look the same
function corner(points) {
	var xs = points.filter(function (value, i) { return i % 2 === 0; }), ys = points.filter(function (value, i) { return i % 2 === 1; });
	return [Math.min.apply(null, xs), Math.min.apply(null, ys)];
}
function same(name, corners) {
	[1, 2].forEach(function (page) {
		t.ok(name + " of page " + page + ": " + corners[page] + ", as " + corners[0], !!corners[page] && corners[page].every(function (value, i) { return Math.abs(value - corners[0][i]) < 0.3; }));
	});
}
t.run("where they were", function () {
	var texts = [], areas = [];
	for (var i = 0; i < 3; ++i) {
		eoEngine.find("Nota", true, false, true);
		var found = t.state().selection[0];
		if (found)
			texts[found.page] = corner(found.points);
	}
	eoEngine.endFind();
	t.eq("on each page", texts.filter(function (text) { return !!text; }).length, 3);
	t.ok("60 points from the left: " + texts[0], Math.abs(texts[0][0] * 72 / 25.4 - 60) < 2);
	same("the text", texts);
	[0, 1, 2].forEach(function (page) {
		eoEngine.editPage(page);
		var area = Asc.editor.getPDFDoc().GetPageInfo(page).drawings.filter(function (drawing) { return !drawing.getDocContent || !drawing.getDocContent() || !drawing.getDocContent().GetText({}).trim(); })[0];
		areas[page] = area && [area.spPr.xfrm.offX, area.spPr.xfrm.offY];
	});
	t.ok("its area: " + areas[0], !!areas[0]);
	same("the area", areas);
});
t.done();
