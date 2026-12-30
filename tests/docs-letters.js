// document: document-templates/new/en-US/new.docx
// save: docs-letters.docx
// The same letter for each person of a list
function result() { return JSON.parse(eoEngine.takeToolResult()); }
function doc() { return Asc.editor.WordControl.m_oLogicDocument; }
function end() { eoEngine.keyDown(35, false, true); }
function letters(rows) {
	eoEngine.runTool("lettersFor", rows);
	return result();
}
var people = [{ "Name": "Ana", "Belt": "blue" }, { "Name": "Luis", "Belt": "green" }, { "Name": "Eva" }];
t.run("what changes in each", function () {
	t.eq("nothing to change", letters(people), false);
	eoEngine.enterText("Dear ");
	eoEngine.runTool("listField", "Name");
	t.noError("a name");
	eoEngine.enterText(", your belt is ");
	eoEngine.runTool("listField", "Belt");
	eoEngine.enterText(".");
	t.eq("by its name", documentText().trim(), "Dear «Name», your belt is «Belt».");
	t.eq("the names used", eoEngine.getListFields(), '["Name","Belt"]');
});
t.run("a letter for each", function () {
	t.eq("written", letters(people), true);
	t.noError("letters");
	var text = documentText();
	t.ok("the first: " + text, text.indexOf("Dear Ana, your belt is blue.") >= 0);
	t.ok("the second", text.indexOf("Dear Luis, your belt is green.") > text.indexOf("Dear Ana"));
	t.ok("without what the list doesn't have", text.indexOf("Dear Eva, your belt is .") > 0);
	t.eq("each on its page", eoEngine.getPageCount(), 3);
	eoEngine.leaveLetters();
	t.eq("the letter is back", documentText().trim(), "Dear «Name», your belt is «Belt».");
	t.eq("on one page", eoEngine.getPageCount(), 1);
	eoEngine.redo();
	t.eq("for good", eoEngine.getPageCount(), 1);
	t.eq("the names are still there", eoEngine.getListFields(), '["Name","Belt"]');
});
t.run("a table first, and pages lying down", function () {
	end();
	eoEngine.keyDown(13, false, false);
	eoEngine.insertBreak("sectionNextPage");
	eoEngine.setPageSetup({ "landscape": true });
	eoEngine.enterText("For ");
	eoEngine.runTool("listField", "Name");
	var pages = eoEngine.getPageCount();
	t.eq("again", letters(people.slice(0, 2)), true);
	t.eq("twice the pages", eoEngine.getPageCount(), 2 * pages);
	var sizes = [];
	for (var page = 0; page < 2 * pages; page++) {
		var size = doc().Pages[page];
		sizes.push(size.Width > size.Height ? "wide" : "high");
	}
	t.eq("as they were", sizes.join(), "high,wide,high,wide");
	t.ok("both", documentText().indexOf("For Luis") > documentText().indexOf("For Ana"));
	// This is what is saved
});
t.done();
