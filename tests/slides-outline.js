// document: document-templates/new/en-US/new.pptx
// save: slides-outline.pptx
// Slides from an outline: their titles and points, with one step to undo
var presentation = Asc.editor.WordControl.m_oLogicDocument;
var outline = { title: "Solar energy", slides: [
	{ title: "What it is", points: [{ text: "Light of the sun", level: 0 }, { text: "Panels turn it into electricity", level: 1 }] },
	{ title: "What it costs", points: [{ text: "Smaller bills", level: 0 }] }
] };
function texts(index) {
	return presentation.Slides[index].cSld.spTree.map(function (shape) {
		var content = shape.getDocContent && shape.getDocContent();
		return content ? content.Content.map(function (paragraph) { return (paragraph.Pr.Lvl || 0) + String(paragraph.GetText()).trim(); }).join("/") : "";
	}).filter(function (text) { return text !== "0"; }).join("|");
}
eoEngine.addOutline(outline);
t.noError("added");
t.eq("three slides", presentation.Slides.length, 3);
t.eq("the first one has the title", texts(0), "0Solar energy");
t.eq("the second", texts(1), "0What it is|0Light of the sun/1Panels turn it into electricity");
t.eq("the third", texts(2), "0What it costs|0Smaller bills");
t.eq("the first new one is shown", t.state().currentPage, 1);
eoEngine.undo();
t.eq("undone at once", presentation.Slides.length + texts(0), "1");
eoEngine.redo();
t.eq("done again", presentation.Slides.length, 3);
eoEngine.gotoSlide(2);
eoEngine.addOutline({ title: "Other", slides: [{ title: "More", points: [] }] });
t.eq("after the current one, with the first as it was", presentation.Slides.length + texts(3) + texts(0), "40More0Solar energy");
t.done();
