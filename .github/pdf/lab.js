window.lab = {
	doc: Asc.editor.getPDFDoc(),
	drawings: function (p) { return this.doc.GetPageInfo(p).drawings || []; },
	content: function (d) { return d.getDocContent && d.getDocContent(); },
	fonts: function (p) { var f = {}; this.drawings(p).forEach(function (d) { d.getAllFonts && d.getAllFonts(f); }); return Object.keys(f); },
	stats: function (p) {
		var texts = 0, letters = 0, others = 0, unknown = 0, self = this;
		this.drawings(p).forEach(function (d) {
			var c = self.content(d), n = 0;
			if (!c) { others++; return; }
			c.CheckRunContent(function (run) { run.Content.forEach(function (i) { if (i.IsText && i.IsText()) { n++; if (i.Value < 32 || i.Value === 0xFFFD || i.Value >= 0xE000 && i.Value < 0xF900) unknown++; } }); return false; });
			if (n) { texts++; letters += n; } else others++;
		});
		return { texts: texts, letters: letters, others: others, unknown: unknown, fonts: this.fonts(p), map: Asc.editor.embeddedFontsMap || null };
	},
	tap: function (p) {
		var self = this, best = null, most = 0;
		this.drawings(p).forEach(function (d) {
			var c = self.content(d); if (!c) return;
			var n = c.GetText({ "ParaSeparator": " " }).length;
			if (n > most && !(d.rot)) { most = n; best = d; }
		});
		if (!best) return { cursor: null, none: true };
		best.Recalculate();
		var x = best.x + Math.min(best.extX / 2, 8), y = best.y + Math.min(best.extY / 2, 2.5);
		eoEngine.mouse(0, p, x, y, 1, false, false); eoEngine.mouse(2, p, x, y, 1, false, false);
		var s = JSON.parse(eoEngine.getState());
		var r = { cursor: !!s.cursor, before: this.content(best).GetText({ "ParaSeparator": " " }).slice(0, 40), error: s.error };
		eoEngine.commitText("QZX");
		s = JSON.parse(eoEngine.getState());
		r.typed = this.content(best).GetText({ "ParaSeparator": " " }).indexOf("QZX") >= 0; r.error = r.error || s.error;
		r.box = [best.x, best.y, best.extX, best.extY];
		return r;
	}
};
"ok"
