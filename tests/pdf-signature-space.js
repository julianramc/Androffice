// document: editors-engine/tests/documents/signature-space.pdf
// save: pdf-signature-space.pdf
// A page with an empty space to sign: sdkjs can't write such a field (it has no WriteToBinary), so
// the file with something changed on its page couldn't be saved
var doc = Asc.editor.getPDFDoc();
function textBox(part) {
	return doc.GetPageInfo(0).drawings.filter(function (drawing) {
		var content = drawing.getDocContent && drawing.getDocContent();
		return content && content.GetText({ "ParaSeparator": " " }).indexOf(part) >= 0;
	})[0];
}
t.ok("a space to sign", doc.widgets.some(function (field) { return field.GetType() === AscPDF.FIELD_TYPES.signature && !field.IsFilled(); }));
t.eq("so it isn't signed", eoEngine.isSigned(), false);
t.run("edits its text", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	var box = textBox("Contrato");
	box.Recalculate();
	click(0, box.x + 3, box.y + box.extY / 2);
	eoEngine.keyDown(36, false, true);
	eoEngine.commitText("Nuevo ");
	t.noError("typing");
	t.ok("typed", textBox("Nuevo Contrato") !== undefined);
});
t.done();
