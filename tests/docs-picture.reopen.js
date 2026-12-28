// The part of the picture that shows is in the file docs-picture.js saved
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
logicDocument.DrawingObjects.selectById(logicDocument.GetAllDrawingObjects()[0].Get_Id(), 0);
var part = JSON.parse(eoEngine.getCrop());
t.eq("the part", [part.left, part.top, part.right, part.bottom].join(), "0.25,0,0.75,0.5");
t.eq("the bookmark", eoEngine.getBookmarks(), JSON.stringify(["Place"]));
t.done();
