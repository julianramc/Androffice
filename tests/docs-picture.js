// document: editors-engine/tests/documents/picture.docx
// save: docs-picture.docx
// A picture as Word writes them (stretched over its whole frame, described in the text's drawing)
function crop() { return JSON.parse(eoEngine.getCrop()); }
function near(a, b) { return Math.abs(a - b) < 0.05; }
function select() { click(0, 30, 30); }
// Where the page's picture is drawn, whole (core fits it to the path), and what cuts it, in its frame:
// [x, y, width, height] each
function drawn() {
	var graphics = AscCommon.CNativeGraphics.prototype, kept = {}, path = [], cut = null, result = null;
	function spy(name, before) {
		kept[name] = graphics[name];
		graphics[name] = function () {
			before.apply(null, arguments);
			return kept[name].apply(this, arguments);
		};
	}
	spy("_s", function () { path = []; });
	spy("_m", function (x, y) { path.push([x, y]); });
	spy("_l", function (x, y) { path.push([x, y]); });
	spy("SaveGrState", function () { cut = null; });
	spy("AddClipRect", function (x, y, w, h) { cut = [x, y, w, h]; });
	spy("put_brushTexture", function () {
		var xs = path.map(function (at) { return at[0]; }), ys = path.map(function (at) { return at[1]; });
		var left = Math.min.apply(null, xs), top = Math.min.apply(null, ys);
		result = { place: [left, top, Math.max.apply(null, xs) - left, Math.max.apply(null, ys) - top], cut: cut };
	});
	try {
		eoEngine.beginTile();
		eoEngine.drawTile(0, 800, 1100, 0, 0, 800, 1100);
	} finally {
		Object.keys(kept).forEach(function (name) { graphics[name] = kept[name]; });
	}
	return result;
}
function isAt(name, area, x, y, w, h) {
	t.ok(name + ": " + area, area && near(area[0], x) && near(area[1], y) && near(area[2], w) && near(area[3], h));
}
t.run("a picture of a file", function () {
	t.eq("nothing to save", t.state().modified, false);
	select();
	var whole = crop();
	isAt("whole", drawn().place, 0, 0, whole.width, whole.height);
	eoEngine.setCrop(0.25, 0, 0.75, 0.5);
	t.ok("half of it", near(crop().width, whole.width / 2) && near(crop().height, whole.height / 2));
	// The part that shows is as large as it was, not the whole picture squeezed into the frame
	var part = drawn();
	isAt("the part", part.place, -whole.width / 4, 0, whole.width, whole.height);
	isAt("in its frame", part.cut, 0, 0, whole.width / 2, whole.height / 2);
	// Commands whose changes sdkjs doesn't report by itself: they were lost when the file was closed
	t.eq("a crop is a change to save", t.state().modified, true);
	t.eq("to undo", t.state().interface.CanUndo, true);
	eoEngine.undo();
	t.eq("undone, nothing to save", t.state().modified, false);
	t.eq("nor to undo", t.state().interface.CanUndo, false);
	// In the text below the picture
	click(0, 30, 124);
	eoEngine.addBookmark("Place");
	t.eq("a bookmark is a change to save", t.state().modified, true);
	t.eq("nothing to do again", t.state().interface.CanRedo, false);
	select();
	eoEngine.addBookmark("Picture");
	t.eq("one where a selected picture is", JSON.parse(eoEngine.getBookmarks()).sort().join(), "Picture,Place");
	eoEngine.beforeSave();
	eoEngine.afterSave(true);
	t.eq("saved", t.state().modified, false);
	select();
	eoEngine.setCrop(0.25, 0, 0.75, 0.5);
	t.eq("changed again", t.state().modified, true);
});
t.ok("its description in Markdown: " + eoEngine.toMarkdown(), eoEngine.toMarkdown().indexOf("\n![A test picture]()\n") === 0);
t.done();
