// The document docs-paste-html.js saved
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
t.ok("the text", documentText().indexOf("one two three") >= 0);
t.eq("the table", logicDocument.GetAllTables().length, 1);
var drawings = logicDocument.GetAllDrawingObjects();
t.eq("the picture", drawings.length, 1);
t.ok("its name: " + drawings[0].GraphicObj.getImageUrl(), /\.png$/.test(drawings[0].GraphicObj.getImageUrl()));
t.done();
