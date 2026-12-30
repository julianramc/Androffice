// The letters saved for each person of a list
t.run("saved", function () {
	var text = documentText();
	t.ok("one: " + text, text.indexOf("Dear Ana, your belt is blue.") >= 0 && text.indexOf("Dear Luis, your belt is green.") > 0);
	t.eq("nothing left to change", eoEngine.getListFields(), "[]");
	t.eq("the pages", eoEngine.getPageCount(), 4);
});
t.done();
