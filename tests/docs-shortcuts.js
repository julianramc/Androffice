// document: document-templates/sample/sample.docx
// The desktop editors' shortcuts that are keys for sdkjs: styles, lists, sizes, breaks, format
function pressed(keyCode, shift, ctrl, alt) { eoEngine.keyDown(keyCode, !!shift, !!ctrl, !!alt); }
function format() { return t.state()["format"]; }
eoEngine.keyDown(36, false, true); // Ctrl+Home
eoEngine.commitText("Heading of the test");
eoEngine.keyDown(13, false, false);
eoEngine.commitText("More text");
t.run("Ctrl+Alt+1 to 3 are headings, Ctrl+Shift+N the usual text", function () {
	eoEngine.keyDown(36, false, true);
	pressed(49, false, true, true);
	t.eq("first", format()["Style"], "Heading 1");
	pressed(50, false, true, true);
	t.eq("second", format()["Style"], "Heading 2");
	pressed(51, false, true, true);
	t.eq("third", format()["Style"], "Heading 3");
	pressed(78, true, true);
	t.eq("normal", format()["Style"], "Normal");
});
t.run("Ctrl+Shift+L is a list with bullets", function () {
	pressed(76, true, true);
	t.eq("bullets", format()["List"], 0);
	eoEngine.undo();
	t.eq("undone", format()["List"], -1);
});
t.run("Ctrl+] and Ctrl+[ change the size", function () {
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(39, true, true); // a word
	var size = format()["FontSize"];
	pressed(221, false, true);
	t.ok("larger", format()["FontSize"] > size);
	pressed(219, false, true);
	t.eq("as before", format()["FontSize"], size);
	pressed(188, false, true); // Ctrl+,
	t.eq("superscript", format()["VertAlign"], AscCommon.vertalign_SuperScript);
	pressed(32, false, true); // Ctrl+Space: the style's format
	t.eq("without it", format()["VertAlign"], 0);
});
t.run("Ctrl+E, R, J, L align", function () {
	var aligns = [69, 82, 74, 76].map(function (keyCode) {
		pressed(keyCode, false, true);
		return t.state()["interface"]["PrAlign"];
	});
	t.eq("four alignments", aligns.filter(function (value, i) { return aligns.indexOf(value) === i; }).length, 4);
});
t.run("the format of a text goes to another with Ctrl+Alt+C and Ctrl+Alt+V", function () {
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(39, true, true);
	eoEngine.setBold(true);
	pressed(67, false, true, true);
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(40, false, false); // the line below
	eoEngine.keyDown(39, true, true);
	t.eq("not bold yet", !!t.state()["interface"]["Bold"], false);
	pressed(86, false, true, true);
	t.eq("bold", !!t.state()["interface"]["Bold"], true);
});
t.run("Ctrl+Enter breaks the page", function () {
	var pages = eoEngine.getPageCount();
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(35, false, false); // the line's end
	pressed(13, false, true);
	t.ok("one more page", eoEngine.getPageCount() > pages);
});
t.noError("shortcuts");
t.done();
