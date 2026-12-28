// document: document-templates/new/en-US/new.docx
// What is dictated: lines with Enter between them, each piece taken back as a whole
function paragraphs() {
	return Asc.editor.WordControl.m_oLogicDocument.Content.map(function (paragraph) { return paragraph.GetText().replace(/[\r\n]+$/, ""); }).join("|");
}
eoEngine.commitText("Dear Ann, ");
eoEngine.dictate("thanks for everything.");
t.noError("dictated");
t.eq("after what was typed", paragraphs(), "Dear Ann, thanks for everything.");
eoEngine.dictate(" See you\nA hug\n");
t.eq("lines", paragraphs(), "Dear Ann, thanks for everything. See you|A hug|");
t.eq("the cursor after them", JSON.parse(eoEngine.getTextContext()).text, "");
eoEngine.dictate("John");
eoEngine.undoDictated();
t.eq("the last piece", paragraphs(), "Dear Ann, thanks for everything. See you|A hug|");
eoEngine.undoDictated();
t.eq("the one before, with its lines", paragraphs(), "Dear Ann, thanks for everything.");
eoEngine.undoDictated();
t.eq("not what was typed", paragraphs(), "Dear Ann, ");
eoEngine.dictate("thanks");
eoEngine.commitText("!");
eoEngine.undoDictated();
t.eq("only the last step after typing", paragraphs(), "Dear Ann, thanks");
t.done();
