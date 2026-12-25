// document: document-templates/new/en-US/new.docx
// save: docs-format-tools.docx
// Copying a format, changing case, cell fills and borders, captions
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
t.run("a format goes to other text", function () {
	eoEngine.enterText("first");
	eoEngine.keyDown(36, true, false);
	eoEngine.setBold(true);
	eoEngine.setTextColor("E53935");
	eoEngine.setFontSize(20);
	eoEngine.copyFormat();
	eoEngine.keyDown(35, false, false);
	eoEngine.keyDown(13, false, false);
	eoEngine.setBold(false);
	eoEngine.setTextColor("000000");
	eoEngine.setFontSize(11);
	eoEngine.enterText("second text");
	eoEngine.keyDown(36, true, false);
	t.eq("other before", t.state().format.FontSize, 11);
	var language = logicDocument.GetCalculatedTextPr().Lang.Val;
	eoEngine.pasteFormat();
	t.noError("pasting");
	var state = t.state();
	t.eq("bold", state["interface"].Bold, true);
	t.eq("its size", state.format.FontSize, 20);
	t.eq("its color", state.format.Color, "E53935");
	t.ok("a language", typeof language === "number");
	t.eq("in its language", logicDocument.GetCalculatedTextPr().Lang.Val, language);
	t.ok("no text without one", JSON.stringify(state.spelling || {}).indexOf("[null") < 0);
	eoEngine.undo();
	t.eq("undone", t.state().format.FontSize, 11);
});
t.run("case", function () {
	eoEngine.changeCase(2);
	t.noError("upper");
	t.ok("upper", documentText().indexOf("SECOND TEXT") > 0);
	eoEngine.changeCase(3);
	t.ok("each word", documentText().indexOf("Second Text") > 0);
	eoEngine.changeCase(1);
	t.ok("lower", documentText().indexOf("second text") > 0);
});
t.run("cells", function () {
	eoEngine.keyDown(35, false, false);
	eoEngine.keyDown(13, false, false);
	eoEngine.insertTable(3, 2, "");
	eoEngine.enterText("cell");
	eoEngine.setTableCellFill("FFEB3B");
	t.noError("fill");
	var table = logicDocument.GetCurrentTable();
	var shd = table.GetRow(0).GetCell(0).Get_Shd();
	t.ok("filled", shd && shd.Value === 0);
	eoEngine.setTableBorders("all", "1E63D6", 2.25);
	t.noError("borders");
	t.ok("a border", table.GetRow(0).GetCell(0).Get_Borders().Left.Value === 1);
	eoEngine.setTableCellFill("");
	t.noError("no fill");
});
t.run("a caption", function () {
	eoEngine.addCaption("Table", "Results", true);
	t.noError("a caption");
	t.ok("numbered: " + documentText().slice(0, 60), /Table 1\. Results/.test(documentText()));
});
t.done();
