// document: editors-engine/tests/documents/subset-fonts.pdf
// A page that takes too long to be made editable, or fails halfway, stays as it was, and the
// document can go on being edited and saved. The engine has one thread: nothing else could end it
var doc = Asc.editor.getPDFDoc();
function asItWas(problem) {
	var state = t.state();
	t.eq("the app can tell why", eoEngine.editPageProblem(), problem);
	t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
	t.eq("no text boxes", (doc.GetPageInfo(0).drawings || []).length, 0);
	t.ok("nothing to undo", state.interface.CanUndo !== true);
	t.ok("nothing to redo", state.interface.CanRedo !== true);
	t.ok("no action left open", !doc.Action.Start);
	t.ok("it can be saved", Asc.editor.canSave === true);
	t.ok("it can be tried again", eoEngine.canEditPage(0));
	t.eq("changes are recorded", AscCommon.History.TurnOffHistory, 0);
	t.ok("with their objects", AscCommon.g_oTableId.m_bTurnOff === false);
	return state;
}
function slowFrom(object, method, text) {
	t.run("stops while " + text, function () {
		var original = object[method], calls = 0;
		object[method] = function () {
			for (var start = Date.now(); Date.now() - start < 40;) {}
			calls++;
			return original.apply(this, arguments);
		};
		var start = Date.now();
		try {
			eoEngine.editPage(0, 60);
		} finally {
			object[method] = original;
		}
		t.ok("it was reached (" + calls + ")", calls > 0);
		t.ok("soon (" + (Date.now() - start) + " ms)", Date.now() - start < 1500);
		t.eq("without error", asItWas("slow").error, null);
	});
}
t.run("stops at once without time", function () {
	eoEngine.editPage(0, 1);
	t.eq("without error", asItWas("slow").error, null);
});
slowFrom(AscFormat.CGraphicObjectBase.prototype, "setBDeleted", "its objects are read");
slowFrom(AscCommonWord.ParaRun.prototype, "Add_ToContent", "its letters are read");
slowFrom(AscWord.Paragraph.prototype, "Recalculate_Page", "its text is laid out");
t.run("stops at lines that don't end", function () {
	var range = AscCommonWord.ParaRun.prototype.Recalculate_Range, calls = 0, inside = false;
	AscCommonWord.ParaRun.prototype.Recalculate_Range = function () {
		if (inside)
			return;
		inside = true;
		try {
			while (++calls < 1e6)
				AscCommonWord.ParaRun.prototype.Recalculate_Range.apply(this, arguments);
		} finally {
			inside = false;
		}
	};
	try {
		eoEngine.editPage(0);
	} finally {
		AscCommonWord.ParaRun.prototype.Recalculate_Range = range;
	}
	t.ok("before the memory is full (" + calls + ")", calls > 100 && calls < 1e5);
	t.eq("without error", asItWas("slow").error, null);
});
t.run("fails", function () {
	var recalculate = AscPDF.CPdfShape.prototype.Recalculate;
	AscPDF.CPdfShape.prototype.Recalculate = function () { throw new Error("cannot lay it out"); };
	var error = "";
	try {
		eoEngine.editPage(0);
	} catch (e) {
		error = String(e);
	} finally {
		AscPDF.CPdfShape.prototype.Recalculate = recalculate;
	}
	t.ok("tells it (" + error + ")", error.indexOf("cannot lay it out") >= 0);
	asItWas("failed");
});
t.run("what was done before is there, and can be undone", function () {
	eoEngine.addFreeText(0, 60, 60);
	eoEngine.commitText("nota");
	var annots = doc.annots.length;
	t.ok("it was recorded", t.state().interface.CanUndo === true);
	eoEngine.editPage(0, 1);
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("the app can tell why", eoEngine.editPageProblem(), "slow");
	t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
	t.eq("the text box", doc.annots.length, annots);
	t.ok("something to undo", state.interface.CanUndo === true);
	for (var i = 0; i < 10 && t.state().interface.CanUndo; i++)
		eoEngine.undo();
	t.eq("undone", doc.annots.length, annots - 1);
	t.eq("without error", t.state().error, null);
});
t.run("with enough time it is made editable", function () {
	var file = doc.Viewer.file.nativeFile, scanPage = file.scanPage, reads = 0;
	file.scanPage = function () { reads++; return scanPage.apply(this, arguments); };
	eoEngine.readPage(0);
	eoEngine.editPage(0);
	t.eq("read once", reads, 1);
	file.scanPage = scanPage;
	t.eq("without error", t.state().error, null);
	t.eq("no problem", eoEngine.editPageProblem(), "");
	t.ok("text boxes", doc.GetPageInfo(0).drawings.length > 0);
	t.ok("not again", !eoEngine.canEditPage(0));
});
t.done();
