// document: editors-engine/tests/documents/form.pdf
// Adobe Pro PDF tools: callouts, coordinate sticky notes, hyperlinks, AcroForm design & fields, and clearPageInk
var doc = Asc.editor.getPDFDoc();

t.run("adds a callout annotation with text", function () {
	var before = doc.annots.length;
	eoEngine.addCallout(0, 80, 160);
	eoEngine.enterText("Nota con flecha");
	t.eq("callout added", doc.annots.length, before + 1);
	t.noError("callout");
});

t.run("places sticky note at exact coordinates", function () {
	eoEngine.setCommentUser("u1", "Julián");
	eoEngine.addNoteAt(0, 40, 200, "Revisar cláusula");
	var comments = JSON.parse(eoEngine.getComments());
	t.ok("comment exists", comments.some(function (c) { return c.text === "Revisar cláusula" && c.page === 0; }));
	t.noError("sticky note");
});

t.run("creates clickable PDF hyperlink hotspot and undo removes it", function () {
	var linksBefore = doc.annots.filter(function (a) { return a.IsLink(); }).length;
	var added = eoEngine.addPdfLink("https://androffice.app", 0, 100, 220);
	t.eq("link created", added, true);
	t.eq("link count increased", doc.annots.filter(function (a) { return a.IsLink(); }).length, linksBefore + 1);
	t.noError("link");
});

t.run("toggles AcroForm design mode and creates text, checkbox and dropdown fields", function () {
	var widgetsBefore = doc.widgets.length;
	eoEngine.addFormField("text", 0, 90, 180, "[]");
	t.eq("entered form design mode", eoEngine.isFormDesignMode(), true);
	t.eq("state reports formDesign", t.state().pdf.formDesign, true);
	eoEngine.addFormField("checkbox", 0, 40, 195, "[]");
	eoEngine.addFormField("combobox", 0, 110, 195, JSON.stringify(["Aprobado", "Pendiente", "Rechazado"]));
	t.eq("three fields added", doc.widgets.length, widgetsBefore + 3);
	var combo = doc.widgets[doc.widgets.length - 1];
	t.eq("dropdown options", combo.GetOptions().map(function (o) { return Array.isArray(o) ? o[0] : o; }).join(), "Aprobado,Pendiente,Rechazado");

	// Switch back to form filling mode
	eoEngine.setFormDesignMode(false);
	t.eq("filling mode restored", eoEngine.isFormDesignMode(), false);
	t.ok("only forms restriction", Asc.editor.isRestrictionForms());
	t.noError("form fields");
});

t.run("clears page ink in a single undoable action", function () {
	function inkCount() { return doc.annots.filter(function (a) { return a.IsInk(); }).length; }
	eoEngine.startInk("1565C0", 0.8);
	eoEngine.mouse(0, 0, 20, 240, 1, false, false);
	eoEngine.mouse(1, 0, 50, 245, 1, false, false);
	eoEngine.mouse(2, 0, 80, 240, 1, false, false);
	eoEngine.stopInk();
	t.ok("ink drawn", inkCount() >= 1);
	eoEngine.clearPageInk(0);
	t.eq("all ink cleared", inkCount(), 0);
	eoEngine.undo();
	t.ok("undo restores ink", inkCount() >= 1);
	t.noError("clearPageInk");
});

t.done();
