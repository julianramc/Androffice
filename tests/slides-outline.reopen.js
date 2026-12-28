// The slides are in the file
var presentation = Asc.editor.WordControl.m_oLogicDocument;
t.eq("four slides", presentation.Slides.length, 4);
t.ok("their text", presentation.Slides[1].cSld.spTree.some(function (shape) {
	return shape.getDocContent && shape.getDocContent() && String(shape.getDocContent().GetText()).indexOf("Panels turn it") >= 0;
}));
t.done();
