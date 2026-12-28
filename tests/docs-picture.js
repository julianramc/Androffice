// document: editors-engine/tests/documents/picture.docx
// save: docs-picture.docx
// A picture as Word writes them (stretched over its whole frame, described in the text's drawing)
function crop() { return JSON.parse(eoEngine.getCrop()); }
function near(a, b) { return Math.abs(a - b) < 0.05; }
function select() { click(0, 30, 30); }
// Where the page's picture is drawn, whole: [x, y, width, height], in its frame
function drawn() {
	var graphics = AscCommon.CNativeGraphics.prototype, bounds = graphics.put_TextureBounds, last = null;
	graphics.put_TextureBounds = function (x, y, w, h) {
		last = [x, y, w, h];
		return bounds.apply(this, arguments);
	};
	try {
		eoEngine.beginTile();
		eoEngine.drawTile(0, 800, 1100, 0, 0, 800, 1100);
	} finally {
		graphics.put_TextureBounds = bounds;
	}
	return last;
}
function isDrawn(name, x, y, w, h) {
	var last = drawn();
	t.ok(name + ": " + last, last && near(last[0], x) && near(last[1], y) && near(last[2], w) && near(last[3], h));
}
t.run("a picture of a file", function () {
	t.eq("nothing to save", t.state().modified, false);
	select();
	var whole = crop();
	isDrawn("whole", 0, 0, whole.width, whole.height);
	eoEngine.setCrop(0.25, 0, 0.75, 0.5);
	t.ok("half of it", near(crop().width, whole.width / 2) && near(crop().height, whole.height / 2));
	// The part that shows is as large as it was, not the whole picture squeezed into the frame
	isDrawn("the part", -whole.width / 4, 0, whole.width, whole.height);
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
