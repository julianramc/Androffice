// document: editors-engine/tests/documents/form.pdf
// Text with its format from other apps on a PDF's page (html.js)
t.run("as a text box", function () {
	var document = Asc.editor.getPDFDoc();
	var before = document.GetPageInfo(0).drawings.length;
	eoEngine.paste("one two", "", "<p>one <b>two</b></p>");
	t.eq("pasting", window.eoPasteError || null, null);
	t.noError("pasting");
	var drawings = document.GetPageInfo(0).drawings;
	t.eq("a text box", drawings.length, before + 1);
	t.eq("its text", drawings[before].GetDocContent().GetText().trim(), "one two");
});
t.done();
