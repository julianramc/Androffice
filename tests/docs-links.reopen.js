// The links docs-links.js saved
var links = Asc.editor.WordControl.m_oLogicDocument.GetAllHyperlinks ? Asc.editor.WordControl.m_oLogicDocument.GetAllHyperlinks() : null;
t.ok("the texts", documentText().indexOf("See that page now") === 0 && documentText().indexOf("Mail me") > 0);
click(0, 45, 22);
t.done();
