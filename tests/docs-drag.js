// document: document-templates/new/en-US/new.docx
// Text dragged to another place, and the place that something dragged from elsewhere goes to
function place(page, x, y) {
	var json = eoEngine.dropPlace(page, x, y);
	return json ? JSON.parse(json) : null;
}
function middle(cursor) { return (cursor.y1 + cursor.y2) / 2; }
var start, end;
t.run("two paragraphs", function () {
	start = t.state().cursor;
	eoEngine.enterText("one two three");
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("four five");
	end = t.state().cursor;
	t.eq("the text", documentText().trim(), "one two three\nfour five");
});
t.run("the place under a finger", function () {
	var last = place(end.page, end.x1 + 60, middle(end));
	t.ok("the end of the line", last && Math.abs(last.x1 - end.x1) < 0.01 && Math.abs(last.y1 - end.y1) < 0.01);
	t.ok("as high as the text", last && Math.abs((last.y2 - last.y1) - (end.y2 - end.y1)) < 0.5);
	var first = place(start.page, start.x1 - 5, middle(start));
	t.ok("the start", first && Math.abs(first.x1 - start.x1) < 0.01 && first.y1 < end.y1);
	t.ok("the cursor stays where it was", Math.abs(t.state().cursor.x1 - end.x1) < 0.01);
});
t.run("moving the selected word", function () {
	// "two " selected
	eoEngine.keyDown(36, false, true);
	for (var i = 0; i < 4; ++i) eoEngine.keyDown(39, false, false);
	for (var j = 0; j < 4; ++j) eoEngine.keyDown(39, true, false);
	eoEngine.moveSelectionTo(end.page, end.x1 + 60, middle(end));
	t.noError("moving");
	t.eq("it is in the other paragraph", documentText().trim().replace(/\s+/g, " "), "one three four fivetwo");
	t.ok("it stays selected", t.state().selection.length > 0);
	eoEngine.undo();
	t.eq("one step back", documentText().trim(), "one two three\nfour five");
});
t.run("dropped on itself", function () {
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(35, true, false);
	eoEngine.moveSelectionTo(start.page, start.x1 + 4, middle(start));
	t.noError("staying");
	t.eq("the text stays", documentText().trim(), "one two three\nfour five");
	t.eq("nothing is selected", t.state().selection.length, 0);
});
t.run("the cursor goes where something is dropped", function () {
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(35, true, false);
	eoEngine.dropAt(end.page, end.x1 + 60, middle(end));
	t.noError("dropping");
	t.eq("nothing is selected", t.state().selection.length, 0);
	eoEngine.enterText("!");
	t.eq("typed there", documentText().trim(), "one two three\nfour five!");
});
t.done();
