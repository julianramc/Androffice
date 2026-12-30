// document: editors-engine/tests/documents/turned.pdf
// Text on pages turned in the file (/Rotate): it's found, selected and copied where it is seen.
// Each has a title 28 mm from the top and a line 42 mm from it, both from 21 mm on
function area() {
	var points = (t.state().selection[0] || { points: [] }).points, xs = [], ys = [];
	for (var i = 0; i < points.length; i += 2) {
		xs.push(points[i]);
		ys.push(points[i + 1]);
	}
	return { left: Math.min.apply(null, xs), right: Math.max.apply(null, xs), top: Math.min.apply(null, ys), bottom: Math.max.apply(null, ys) };
}
function isAt(what, left, right, top, bottom) {
	var a = area();
	t.ok(what + ": " + [a.left, a.right, a.top, a.bottom].map(Math.round).join(" "), a.left > left && a.right < right && a.top > top && a.bottom < bottom);
}
t.run("finds it", function () {
	eoEngine.find("reads", false, false, true);
	t.eq("on the three pages", t.state().search.count, 3);
	isAt("where it's seen", 30, 60, 35, 47);
	eoEngine.endFind();
});
for (var page = 0; page < 3; ++page) (function (page) {
	t.run("reads page " + (page + 1) + " to screen readers", function () {
		var block = JSON.parse(eoEngine.textBlocks(page)).filter(function (block) { return block.text.indexOf("Turned") >= 0; })[0];
		t.ok("where it's seen: " + JSON.stringify(block), block && block.left > 19 && block.left < 23 && block.right > block.left + 15 && block.top > 17 && block.bottom < 34);
	});
	t.run("selects a word of page " + (page + 1), function () {
		eoEngine.mouse(0, page, 30, 26, 2, false, false);
		eoEngine.mouse(2, page, 30, 26, 2, false, false);
		t.eq("the one under the finger", JSON.parse(eoEngine.copy()).text.trim(), "Turned");
		isAt("where it's seen", 19, 55, 17, 34);
	});
})(page);
t.done();
