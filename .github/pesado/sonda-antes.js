(function () {
	var t0 = Date.now(), counts = {}, spent = {};
	function log(m) { console.log("@@ " + (Date.now() - t0) + " ms " + m); }
	var api = Asc.editor, doc = api.getPDFDoc(), file = doc.Viewer.file;
	function wrap(object, name, label, every) {
		var original = object && object[name];
		if (typeof original !== "function") { log("no " + label); return; }
		var depth = 0;
		object[name] = function () {
			counts[label] = (counts[label] || 0) + 1;
			if (every && counts[label] % every === 0) log(label + " x" + counts[label] + " " + new Error().stack.split("\n").slice(2, 9).map(function (l) { return l.trim().split(" ")[1]; }).join(" < "));
			var start = Date.now(); depth++;
			try { return original.apply(this, arguments); } finally { depth--; if (!depth) spent[label] = (spent[label] || 0) + Date.now() - start; if (!every && !depth) log(label + " " + (Date.now() - start) + " ms"); }
		};
	}
	wrap(doc, "EditPage", "EditPage"); wrap(file.nativeFile, "scanPage", "scanPage"); wrap(AscCommon, "sendImgUrls", "sendImgUrls");
	wrap(file.nativeFile, "getImageBase64", "getImageBase64"); wrap(AscCommon, "ResetNewUrls", "ResetNewUrls");
	wrap(doc, "AddDrawing", "AddDrawing", 500); wrap(AscCommon.History, "Add", "History.Add", 20000); wrap(doc, "FinalizeAction", "FinalizeAction");
	wrap(AscPDF.CPdfShape.prototype, "CheckTextOnOpen", "CheckTextOnOpen", 500); wrap(AscPDF.CPdfShape.prototype, "Recalculate", "ShapeRecalculate", 500);
	wrap(AscWord.Paragraph.prototype, "Recalculate_Page", "Paragraph.Recalculate_Page", 5000); wrap(AscCommonWord.ParaRun.prototype, "Remove_FromContent", "Run.Remove", 5000);
	wrap(AscCommonWord.ParaRun.prototype, "Recalculate_Range", "Run.Recalculate_Range", 20000); wrap(AscCommonWord.ParaRun.prototype, "Add_ToContent", "Run.Add", 5000);
	function step(name, f) { var s = Date.now(); try { f(); } catch (e) { log(name + " THROWS " + e + " " + e.stack); } log("== " + name + ": " + (Date.now() - s) + " ms"); }
	AscWord.CPdfRunText.prototype.IsPdfText = AscWord.CPdfRunSpace.prototype.IsPdfText = function () { return false; }; step("editPage como antes", function () { eoEngine.editPage(0); });
	var state; step("getState", function () { state = JSON.parse(eoEngine.getState()); });
	log("error " + state.error + " editable " + eoEngine.canEditPage(0) + " drawings " + doc.GetPageInfo(0).drawings.length + " counts " + JSON.stringify(counts) + " spent " + JSON.stringify(spent));
	step("tap", function () { eoEngine.mouse(0, 0, 60, 80, 1, false, false); eoEngine.mouse(2, 0, 60, 80, 1, false, false); eoEngine.getState(); });
	step("type", function () { eoEngine.enterText ? eoEngine.enterText("a") : eoEngine.commitText("a"); eoEngine.getState(); });
	log("spent " + JSON.stringify(spent) + " counts " + JSON.stringify(counts));
	return "PASS";
})();
