// document: document-templates/sample/sample.pptx
t.run("print", function () {
	t.eq("slides", JSON.stringify(JSON.parse(eoEngine.getSlides()).map(function (s) { return s.transition; })), "");
	t.eq("raw", String(Asc.editor.WordControl.m_oLogicDocument.Slides[0].transition.SlideAdvanceOnMouseClick), "");
});
t.done();
