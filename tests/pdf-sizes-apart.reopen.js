// The PDF pdf-sizes-apart.js saved: both pages are letters still, with their text where it was
t.run("as large, with the same in the same place", function () {
	var sizes = [0, 1].map(function (page) { return Math.round(eoEngine.getPageWidth(page) * 72 / 25.4) + "x" + Math.round(eoEngine.getPageHeight(page) * 72 / 25.4); });
	t.eq("sizes", sizes.join(), "612x792,612x792");
	var tops = [];
	for (var i = 0; i < 2; ++i) {
		eoEngine.find("Segunda", true, false, true);
		var found = t.state().selection[0];
		if (found)
			tops[found.page] = Math.min.apply(null, found.points.filter(function (value, i) { return i % 2 === 1; }));
	}
	eoEngine.endFind();
	// On an A4 it would be 17 mm away. The file has none of its fonts in it: the installed ones like
	// them sit about half a millimeter lower
	t.ok("the text of the edited page at " + tops[1] + ", as " + tops[0], Math.abs(tops[1] - tops[0]) < 1);
	var annots = Asc.editor.getPDFDoc().GetPageInfo(0).annots;
	t.ok("the link", annots.some(function (annot) { return annot.IsLink(); }));
	t.ok("the mark", annots.some(function (annot) { return annot.IsHighlight(); }));
});
t.done();
