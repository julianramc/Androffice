// document: editors-engine/tests/documents/turned.pdf
// save: pdf-redact-turned.pdf
// An area marked on a page turned in the file (/Rotate) deletes what is seen under it, and shows where it is
function count(word) {
	eoEngine.find(word, false, false, true);
	var found = t.state().search.count;
	eoEngine.endFind();
	return found;
}
// Where the page has black, in its millimeters as in the file: [left, top, right, bottom]
function black(page) {
	var graphics = AscCommon.CNativeGraphics.prototype, area = null, color = graphics.b_color1, names = ["_m", "_l"], kept = {}, isBlack = false;
	graphics.b_color1 = function (r, g, b, a) {
		isBlack = !r && !g && !b && a === 255;
		return color.apply(this, arguments);
	};
	names.forEach(function (name) {
		kept[name] = graphics[name];
		graphics[name] = function (x, y) {
			if (isBlack)
				area = area ? [Math.min(area[0], x), Math.min(area[1], y), Math.max(area[2], x), Math.max(area[3], y)] : [x, y, x, y];
			return kept[name].apply(this, arguments);
		};
	});
	try {
		eoEngine.beginTile();
		eoEngine.drawTile(page, 600, 800, 0, 0, 600, 800);
	} finally {
		graphics.b_color1 = color;
		names.forEach(function (name) { graphics[name] = kept[name]; });
	}
	return area;
}
var titles = count("Turned"), lines = count("reads");
t.run("the title of the first page", function () {
	t.eq("a title on each", titles, 3);
	t.eq("nothing black", black(0), null);
	eoEngine.redactArea(0, 15, 20, 130, 34);
	t.eq("a mark", t.state().pdf.redactions, 1);
	eoEngine.applyRedactions();
	t.noError("applied");
	t.eq("deleted, and no other", count("Turned"), titles - 1);
	t.eq("the lines below stay", count("reads"), lines);
	// Turned 90 degrees: what is seen from the left is from the bottom of the file's page, 210 mm high
	var area = black(0);
	t.eq("covered", area && area.map(Math.round).join(), "20,80,34,195");
	t.eq("only there", black(1), null);
});
t.run("undoes and does again", function () {
	eoEngine.undo();
	t.eq("undone", count("Turned"), titles);
	t.eq("uncovered", black(0), null);
	eoEngine.redo();
	t.eq("and done again", count("Turned"), titles - 1);
});
t.run("a text wherever it is", function () {
	t.eq("marks", eoEngine.redactText("reads", false, false), lines);
	eoEngine.applyRedactions();
	t.noError("applied");
	t.eq("deleted", count("reads"), 0);
	t.eq("the titles stay", count("Turned"), titles - 1);
	t.ok("covered on all: " + black(2), black(1) && black(2));
});
t.done();
