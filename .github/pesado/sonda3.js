(function () {
	var t0 = Date.now(), api = Asc.editor, doc = api.getPDFDoc(), native = doc.Viewer.file.nativeFile;
	function log(m) { console.log("@@ " + (Date.now() - t0) + " ms " + m); }
	var scan = native.scanPage; native.scanPage = function () { var s = Date.now(); var r = scan.apply(this, arguments); log("scanPage " + (Date.now() - s) + " ms, " + (r && r.length)); return r; };
	function step(name, f) { var s = Date.now(); try { f(); } catch (e) { log(name + " THROWS " + e + " " + (e && e.stack)); } log("== " + name + ": " + (Date.now() - s) + " ms; problem " + eoEngine.editPageProblem() + ", drawings " + doc.GetPageInfo(0).drawings.length + ", undo " + JSON.parse(eoEngine.getState()).interface.CanUndo); }
	step("editPage 3 s", function () { eoEngine.editPage(0, 3000); });
	step("editPage", function () { eoEngine.editPage(0, 90000); });
	if (!eoEngine.canEditPage(0)) { step("undo", function () { eoEngine.undo(); }); step("redo", function () { eoEngine.redo(); }); }
	return "PASS";
})();
