(function () {
	var t0 = Date.now(), api = Asc.editor, doc = api.getPDFDoc(), native = doc.Viewer.file.nativeFile;
	function log(m) { console.log("@@ " + (Date.now() - t0) + " ms " + m); }
	function step(name, f) { log("-> " + name); var s = Date.now(); try { f(); } catch (e) { log(name + " THROWS " + e + " " + (e && e.stack)); } log("== " + name + ": " + (Date.now() - s) + " ms; problem " + (eoEngine.editPageProblem ? eoEngine.editPageProblem() : "?") + ", drawings " + doc.GetPageInfo(0).drawings.length + ", undo " + JSON.parse(eoEngine.getState()).interface.CanUndo); }
	step("readPage", function () { eoEngine.readPage(0); });
	step("editPage", function () { eoEngine.editPage(0, 60000); });
	var letters = 0, text = "";
	doc.GetPageInfo(0).drawings.forEach(function (d) { var c = d.GetDocContent && d.GetDocContent(); if (c) c.CheckRunContent(function (run) { run.Content.forEach(function (i) { letters++; if (text.length < 200) text += i.Value ? String.fromCodePoint(i.Value) : "|"; }); return false; }); });
	log("letters " + letters + ": " + JSON.stringify(text));
	step("tap", function () { eoEngine.mouse(0, 0, 60, 80, 1, false, false); eoEngine.mouse(2, 0, 60, 80, 1, false, false); });
	if (!eoEngine.canEditPage(0)) { step("undo", function () { eoEngine.undo(); }); step("redo", function () { eoEngine.redo(); }); }
	return "PASS";
})();
