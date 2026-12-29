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
		if (!s.cursor) r.instead = { is: (function (a, c) { return [a === best, a && self.content(a) ? self.content(a).GetText({}).slice(0, 20) : null, best.hitInTextRect(x, y), best.hitInInnerArea(x, y), AscFormat.canSelectDrawing(best), best.contentWidth, best.contentHeight, c && c.curState && Object.keys(c.curState).join(), !!(c && c.getTargetTextObject()), best.IsShape(), best.GetPage()]; })(this.doc.activeDrawing, this.doc.GetController()), drawings: (s.drawings || []).length, url: s.openUrl, navigate: s.navigate, annot: s.pdf && s.pdf.annotation, field: s.pdf && s.pdf.field, box: [best.x, best.y, best.extX, best.extY], over: this.drawings(p).filter(function (d) { return d !== best && x > d.x && x < d.x + d.extX && y > d.y && y < d.y + d.extY; }).map(function (d) { return (self.content(d) ? "text" : d.IsImage && d.IsImage() ? "image" : "shape") + (self.drawings(p).indexOf(d) > self.drawings(p).indexOf(best) ? " above" : " below"); }).slice(0, 6), field_at: (this.doc.GetPageInfo(p).fields || []).length };
		eoEngine.commitText("QZX");
		s = JSON.parse(eoEngine.getState());
		r.typed = this.content(best).GetText({ "ParaSeparator": " " }).indexOf("QZX") >= 0; r.error = r.error || s.error;
		r.box = [best.x, best.y, best.extX, best.extY];
		return r;
	}
};
"ok"
