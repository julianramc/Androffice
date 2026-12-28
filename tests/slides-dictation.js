// document: document-templates/sample/sample.pptx
// What is dictated goes into the text of a slide that is edited, and is taken back as a whole
function text() {
	var shape = Asc.editor.WordControl.m_oLogicDocument.Slides[1].cSld.spTree.slice(-1)[0];
	return shape.getDocContent().Content.map(function (paragraph) { return paragraph.GetText().replace(/[\r\n]+$/, ""); }).join("|");
}
eoEngine.gotoSlide(1);
eoEngine.insertTextBox(1, 100, 60);
eoEngine.enterText("One");
eoEngine.dictate(" and more\nto see");
t.noError("dictated");
t.eq("written", text(), "One and more|to see");
eoEngine.undoDictated();
t.eq("taken back", text(), "One");
t.done();
