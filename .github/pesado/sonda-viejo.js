// What the version before the first fix did: the installed font's name, and the file's glyph numbers
(function () {
	var api = Asc.editor, doc = api.getPDFDoc(), viewer = doc.Viewer, page = 0;
	var prefix = AscFonts.getEmbeddedFontPrefix();
	function installed(name) { if (typeof name !== "string" || name.indexOf(prefix) !== 0) return name; var map = api.embeddedFontsMap; return map && map[name] || name.substring(prefix.length); }
	viewer.currentPage = page;
	var before = (doc.GetPageInfo(page).drawings || []).slice(), loaded = null;
	api.pre_Paste = function (fonts, images, callback) { loaded = callback; };
	viewer.thumbnails = { _repaintPage: function () {} };
	api.asc_EditPage();
	(doc.GetPageInfo(page).drawings || []).forEach(function (drawing) {
		if (before.indexOf(drawing) >= 0) return;
		var contents = [];
		(function collect(object) {
			if (object.spTree) object.spTree.forEach(collect);
			else if (object.txBody && object.txBody.content) contents.push(object.txBody.content);
		})(drawing);
		contents.forEach(function (content) { content.CheckRunContent(function (run) {
			var fonts = run.Pr && run.Pr.RFonts; if (!fonts) return false;
			var changed = fonts.Copy(), replaced = false;
			["Ascii", "EastAsia", "HAnsi", "CS"].forEach(function (slot) { var font = changed[slot]; if (font && installed(font.Name) !== font.Name) { changed[slot] = { Name: installed(font.Name), Index: -1 }; replaced = true; } });
			if (replaced) run.Set_RFonts(changed);
			return false;
		}); });
	});
	loaded(); delete api.pre_Paste; viewer.thumbnails = null;
	console.log("@@ viejo: " + JSON.stringify(api.embeddedFontsMap));
	return "PASS";
})();
