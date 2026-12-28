// What was blacked out on turned pages isn't in the saved file, and the rest is
function count(word) {
	eoEngine.find(word, false, false, true);
	var found = t.state().search.count;
	eoEngine.endFind();
	return found;
}
t.eq("the title of the first page", count("Turned"), 2);
t.eq("the word", count("reads"), 0);
t.ok("the rest of their lines", count("line") + count("page") > 0);
t.done();
