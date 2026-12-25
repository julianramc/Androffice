// document: document-templates/new/en-US/new.pptx
// Text with its format from other apps on slides, and copied for them (html.js)
var PICTURE = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAQAAAACCAIAAADwyuo0AAAAEElEQVR4nGP4z8AARwzIHABvqgf5gNwAKAAAAABJRU5ErkJggg==";
var presentation = Asc.editor.WordControl.m_oLogicDocument;
function shapes() { return presentation.Slides[0].cSld.spTree; }
t.run("as a text box", function () {
	var before = shapes().length;
	eoEngine.paste("one two", "", "<p>one <b>two</b></p>");
	t.eq("pasting", window.eoPasteError || null, null);
	t.noError("pasting");
	t.eq("a shape more", shapes().length, before + 1);
	var content = shapes()[before].getDocContent();
	t.eq("its text", content.GetText().trim(), "one two");
	var bold = [];
	content.Content[0].CheckRunContent(function (run) { if (run.Get_CompiledPr(false).Bold) bold.push(run.GetText()); });
	t.eq("bold", bold.join(""), "two");
	// A box whole goes to other apps as its text; its text selected, with its format
	eoEngine.insertTextBox(0, 100, 60);
	eoEngine.enterText("plain ");
	eoEngine.setBold(true);
	eoEngine.enterText("strong");
	eoEngine.selectAll();
	var copied = JSON.parse(eoEngine.copy());
	t.eq("copied", copied.text.trim(), "plain strong");
	t.ok("copied with format: " + copied.html, /<b>|bold/.test(copied.html));
});
t.run("a table and a picture", function () {
	var before = shapes().length;
	eoEngine.paste("a", "", "<table><tr><td>a</td><td>b</td></tr></table>");
	t.eq("pasting", window.eoPasteError || null, null);
	t.ok("a table", shapes().slice(before).some(function (shape) { return shape.isTable && shape.isTable(); }));
	before = shapes().length;
	eoEngine.paste("", "", "<img width=96 height=96 src='" + PICTURE + "'>");
	t.eq("pasting a picture", window.eoPasteError || null, null);
	t.ok("a picture", shapes().slice(before).some(function (shape) { return shape.isImage && shape.isImage(); }));
});
t.done();
