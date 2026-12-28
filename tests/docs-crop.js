// document: document-templates/new/en-US/new.docx
// save: docs-crop.docx
// The part of a picture that shows
function crop() { return JSON.parse(eoEngine.getCrop()); }
function near(a, b) { return Math.abs(a - b) < 0.05; }
t.run("a picture", function () {
	t.eq("none selected", crop(), null);
	eoEngine.insertImage("picture.png", 400, 200);
	var drawings = Asc.editor.WordControl.m_oLogicDocument.GetAllDrawingObjects();
	t.eq("one picture", drawings.length, 1);
	Asc.editor.WordControl.m_oLogicDocument.DrawingObjects.selectById(drawings[0].Get_Id(), 0);
	var whole = crop();
	t.ok("all of it: " + JSON.stringify(whole), whole && whole.left === 0 && whole.top === 0 && whole.right === 1 && whole.bottom === 1);
	t.eq("its file", whole.image, "picture.png");
	eoEngine.setCrop(0.25, 0.1, 0.75, 1);
	t.noError("a part");
	var part = crop();
	t.ok("the part: " + JSON.stringify(part), near(part.left, 0.25) && near(part.top, 0.1) && near(part.right, 0.75) && near(part.bottom, 1));
	t.ok("half as wide", near(part.width, whole.width / 2) && near(part.height, whole.height * 0.9));
	t.eq("still selected", t.state().drawings.length, 1);
	eoEngine.setCrop(0, 0, 1, 1);
	t.ok("whole again", near(crop().width, whole.width) && near(crop().height, whole.height));
	eoEngine.undo();
	t.ok("one step", near(crop().left, 0.25) && near(crop().width, whole.width / 2));
	eoEngine.setCrop(0.5, 0.5, 0.5, 0.6);
	t.ok("nothing left isn't a part", near(crop().left, 0.25));
});
t.done();
