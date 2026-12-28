// document: editors-engine/tests/documents/turned.pdf
// save: pdf-editpage-turned.pdf
// Pages turned in the file (/Rotate), as printers write landscape ones: their text is where it was
// once it's editable, and reads from left to right
var doc = Asc.editor.getPDFDoc();
function placed(page) {
	var found = {};
	(doc.GetPageInfo(page).drawings || []).forEach(function (drawing) {
		var content = drawing.getDocContent && drawing.getDocContent();
		// As drawn: by the object's own transform (mm), then the page's
		drawing.recalculateTransform();
		var m = drawing.transform, turn = eoEngine.objectRotation(page), info = doc.Viewer.file.pages[page];
		var w = info.W * 25.4 / info.Dpi, h = info.H * 25.4 / info.Dpi;
		function seen(x, y) {
			var px = m.TransformPointX(x, y), py = m.TransformPointY(x, y);
			return turn === 90 ? [h - py, px] : turn === 180 ? [w - px, h - py] : turn === 270 ? [py, w - px] : [px, py];
		}
		var start = seen(0, 0), end = seen(drawing.extX, 0);
		found[content ? content.GetText().trim().split(/\s/)[0] : "box"] = { x: start[0], y: start[1], right: Math.abs(end[1] - start[1]) < 0.5 && end[0] > start[0] };
	});
	return found;
}
[90, 180, 270].forEach(function (turn, page) {
	t.run("a page turned " + turn + " degrees", function () {
		eoEngine.editPage(page);
		t.eq("made editable", eoEngine.editPageProblem(), "");
		var objects = placed(page), title = objects["Turned"], line = objects["This"] || title;
		t.ok("its title is text: " + Object.keys(objects).join(), !!title);
		t.ok("it reads from left to right", title && title.right);
		// 60 points from the left; the baseline of the title 80 points from the top
		t.ok("at its place (" + JSON.stringify(title) + ")", title && Math.abs(title.x - 60 / 72 * 25.4) < 2 && title.y > 15 && title.y < 30);
		t.eq("without error", t.state().error, null);
	});
});
t.done();
