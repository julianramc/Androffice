// The strokes docs-ink.js saved: still ink, which the eraser takes
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
function inks() { return logicDocument.DrawingObjects.getDrawingObjects(0).filter(function (drawing) { return inkLines(drawing); }); }
t.ok("the strokes", inks().length >= 2);
t.ok("round ends", inks().some(function (drawing) { return drawing.pen && drawing.pen.cap === 1; }));
var count = inks().length;
eoEngine.eraseInk(0, [80, 190, 80, 220], 1.5);
t.eq("erased", inks().length, count - 2);
t.done();
