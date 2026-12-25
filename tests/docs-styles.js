// document: document-templates/new/en-US/new.docx
// save: docs-styles.docx
// Changing what a style is like changes all its paragraphs
function style(name) { return JSON.parse(eoEngine.getStyleFormat(name)); }
function format() { return t.state()["format"]; }
eoEngine.commitText("One");
eoEngine.setStyle("Heading 1");
eoEngine.keyDown(13, false, false);
eoEngine.setStyle("Normal");
eoEngine.commitText("text");
eoEngine.keyDown(13, false, false);
eoEngine.commitText("Two");
eoEngine.setStyle("Heading 1");
t.run("what a style is like", function () {
	t.eq("none", style("No such style"), null);
	t.eq("the size on the page", style("Heading 1")["size"], format()["FontSize"]);
	t.eq("its color", style("Heading 1")["color"], format()["Color"]);
	t.eq("its font", style("Heading 1")["font"], format()["FontName"]);
});
t.run("changing it for all", function () {
	eoEngine.setStyleFormat("Heading 1", { "size": 33, "color": "1E63D6", "bold": true, "italic": true, "align": 2, "after": 5, "font": "Liberation Serif" });
	t.noError("changing");
	var now = style("Heading 1");
	t.eq("kept", [now["size"], now["color"], now["bold"], now["italic"], now["align"], now["font"]].join(), "33,1E63D6,true,true,2,Liberation Serif");
	t.ok("the space after", Math.abs(now["after"] - 5) < 0.01);
	t.eq("the last heading", [format()["FontSize"], format()["Color"], format()["FontName"]].join(), "33,1E63D6,Liberation Serif");
	eoEngine.keyDown(36, false, true);
	t.eq("the first one too", [format()["FontSize"], format()["Color"]].join(), "33,1E63D6");
	eoEngine.keyDown(40, false, false);
	t.ok("not the text", format()["FontSize"] < 33 && format()["Color"] !== "1E63D6");
	eoEngine.undo();
	eoEngine.keyDown(36, false, true);
	t.ok("undone in one step", format()["FontSize"] !== 33);
	eoEngine.redo();
	eoEngine.keyDown(36, false, true);
	t.eq("and back", format()["FontSize"], 33);
});
t.run("with the theme's colors", function () {
	var theme = JSON.parse(eoEngine.getThemeColors()).theme;
	eoEngine.setStyleFormat("Heading 1", { "color": "theme:24" });
	t.noError("changing");
	t.eq("the style's", style("Heading 1")["color"], theme[24]);
	eoEngine.keyDown(36, false, true);
	t.eq("the text's", format()["Color"], theme[24]);
	eoEngine.setStyleFormat("Heading 1", { "color": "1E63D6" });
	t.eq("and one of its own again", style("Heading 1")["color"], "1E63D6");
});
t.run("the usual text", function () {
	eoEngine.setStyleFormat("Normal", { "size": 14 });
	t.noError("changing");
	eoEngine.keyDown(36, false, true);
	eoEngine.keyDown(40, false, false);
	t.eq("the text", format()["FontSize"], 14);
});
t.run("from a text's own format", function () {
	eoEngine.keyDown(36, true, false);
	eoEngine.keyDown(35, true, false);
	eoEngine.setFontSize(19);
	eoEngine.styleFromSelection("Test style");
	t.noError("a new style");
	t.eq("the text has it", format()["Style"], "Test style");
	t.eq("as it was", style("Test style")["size"], 19);
	t.ok("in the list", eoEngine.getStyles().indexOf("Test style") > 0);
});
t.done();
