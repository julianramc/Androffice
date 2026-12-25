// document: document-templates/sample/sample.docx
// Another view takes the document over: it gets the pages and the word being composed stays
t.run("tells the layout again", function () {
	eoEngine.keyDown(36, false, true);
	eoEngine.commitText("Kept ");
	eoEngine.setComposingText("hal");
	t.state();
	t.eq("told once", t.state().layoutChanged, false);
	eoEngine.showAgain();
	var state = t.state();
	t.eq("without error", state.error, null);
	t.ok("the layout", state.layoutChanged);
	t.ok("the text", documentText().indexOf("Kept hal") === 0);
	t.ok("still modified", state.modified);
	t.ok("still to undo", state["interface"].CanUndo);
	t.ok("the cursor", state.cursor !== null);
	eoEngine.commitText("f");
	t.ok("composing ended", documentText().indexOf("Kept half") === 0);
});
t.done();
