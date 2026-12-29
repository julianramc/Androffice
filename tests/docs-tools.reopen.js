// What the tools left in the saved document
var states = JSON.parse(eoEngine.getToolStates());
t.eq("line numbers", states.lineNumbers, true);
t.eq("hyphens", states.hyphenation, true);
eoEngine.keyDown(36, false, true);
t.eq("the first letter", JSON.parse(eoEngine.getToolStates()).dropCap, "text");
t.eq("the title", JSON.parse(eoEngine.getProperties()).title, "A title");
t.eq("things to fill in", Asc.editor.WordControl.m_oLogicDocument.GetAllContentControls().length, 4);
t.done();
