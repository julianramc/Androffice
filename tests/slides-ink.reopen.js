// The strokes slides-ink.js saved
var presentation = Asc.editor.WordControl.m_oLogicDocument;
[0, 1].forEach(function (slide) {
	t.eq("slide " + (slide + 1), presentation.Slides[slide].graphicObjects.getDrawingObjects(slide).filter(function (drawing) { return inkLines(drawing); }).length, 1);
});
t.done();
