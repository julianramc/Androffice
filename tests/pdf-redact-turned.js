// document: editors-engine/tests/documents/turned.pdf
// An area marked on a page turned in the file (/Rotate) deletes what is seen under it
function count(word) {
	eoEngine.find(word, false, false, true);
	var found = t.state().search.count;
	eoEngine.endFind();
	return found;
}
t.run("the title of the first page", function () {
	var titles = count("Turned"), lines = count("reads");
	t.ok("titles: " + titles, titles > 1);
	eoEngine.redactArea(0, 15, 20, 130, 34);
	t.eq("a mark", t.state().pdf.redactions, 1);
	eoEngine.applyRedactions();
	t.noError("applied");
	t.eq("deleted, and no other", count("Turned"), titles - 1);
	t.eq("the lines below stay", count("reads"), lines);
});
t.run("a text wherever it is", function () {
	var titles = count("Turned");
	t.eq("marks", eoEngine.redactText("reads", false, false), count("reads"));
	eoEngine.applyRedactions();
	t.noError("applied");
	t.eq("deleted", count("reads"), 0);
	t.eq("the titles stay", count("Turned"), titles);
});
t.done();
