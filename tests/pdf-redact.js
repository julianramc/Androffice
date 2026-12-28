// document: editors-engine/tests/documents/subset-fonts.pdf
// save: pdf-redact.pdf
// What is redacted isn't in the PDF any more: marked by selection, by area and by a word
function count(word) {
	eoEngine.find(word, false, false, true);
	var found = t.state().search.count;
	eoEngine.endFind();
	return found;
}
var word = "texto", before = 0;
t.run("marks", function () {
	before = count(word);
	t.ok("the word is there: " + before, before > 0);
	var marked = eoEngine.redactText(word, false, false);
	t.noError("marked");
	t.eq("all of them", marked, before);
	t.ok("marks: " + t.state().pdf.redactions, t.state().pdf.redactions > 0);
	t.eq("only marked, still there", count(word), before);
	t.eq("nothing deleted yet", eoEngine.isRedacted(), false);
});
t.run("clears the marks", function () {
	eoEngine.clearRedactions();
	t.eq("no marks", t.state().pdf.redactions, 0);
});
t.run("applies them", function () {
	eoEngine.redactText(word, false, false);
	// The title, as it's seen on the page (mm)
	t.eq("the title is there", count("CERTIFICADO"), 1);
	eoEngine.redactArea(0, 20, 17, 95, 28);
	eoEngine.applyRedactions();
	t.noError("applied");
	t.eq("no marks left", t.state().pdf.redactions, 0);
	t.eq("deleted", eoEngine.isRedacted(), true);
	t.eq("the word is gone", count(word), 0);
	t.eq("the title too", count("CERTIFICADO"), 0);
	t.ok("and nothing else", count("Nombre") > 0);
});
t.run("undoes and does again", function () {
	eoEngine.undo();
	t.eq("undone", count(word), before);
	eoEngine.redo();
	t.eq("and done again", count(word), 0);
});
t.done();
