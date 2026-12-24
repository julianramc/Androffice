// document: document-templates/new/en-US/new.docx
// save: docs-links.docx
// Links: on new text, on selected text, changed and removed
function target() { return JSON.parse(eoEngine.getLinkTarget()); }
t.run("a link with its text at the cursor", function () {
	eoEngine.enterText("See ");
	t.eq("a new one", target().exists, false);
	t.eq("without text", target().text, "");
	eoEngine.setLink("https://example.com/a", "the page");
	t.noError("adding");
	t.ok("its text", documentText().indexOf("See the page") === 0);
	eoEngine.enterText(" now");
	t.ok("typing goes on after it", documentText().indexOf("See the page now") === 0);
});
t.run("the link at the cursor", function () {
	for (var i = 0; i < 6; ++i)
		eoEngine.keyDown(37, false, false);
	var link = target();
	t.eq("exists", link.exists, true);
	t.eq("its address", link.url, "https://example.com/a");
	t.eq("its text", link.text, "the page");
	eoEngine.setLink("https://example.com/b", "that page");
	t.noError("changing");
	eoEngine.keyDown(37, false, false);
	t.eq("a new address", target().url, "https://example.com/b");
	t.ok("a new text", documentText().indexOf("See that page now") === 0);
	eoEngine.undo();
	t.ok("undone", documentText().indexOf("See the page now") === 0);
	eoEngine.redo();
});
t.run("on selected text", function () {
	eoEngine.keyDown(35, false, true);
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("Mail me");
	eoEngine.keyDown(36, true, false);
	t.eq("the selected text", target().text, "Mail me");
	eoEngine.setLink("mailto:a@example.com", "Mail me");
	t.noError("adding");
	t.ok("the text stays", documentText().indexOf("Mail me") > 0);
});
t.run("removed", function () {
	eoEngine.keyDown(35, false, false);
	eoEngine.keyDown(13, false, false);
	eoEngine.setLink("https://example.com/c", "gone");
	eoEngine.keyDown(37, false, false);
	t.eq("there", target().exists, true);
	eoEngine.removeLink();
	t.noError("removing");
	t.eq("no longer", target().exists, false);
	t.ok("its text stays", documentText().indexOf("gone") > 0);
});
t.done();
