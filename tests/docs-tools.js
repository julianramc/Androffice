// document: document-templates/new/en-US/new.docx
// save: docs-tools.docx
// The side panels' tools in a text document
function states() { return JSON.parse(eoEngine.getToolStates()); }
function result() { return JSON.parse(eoEngine.takeToolResult()); }
function doc() { return Asc.editor.WordControl.m_oLogicDocument; }
function start() { eoEngine.keyDown(36, false, true); }
function end() { eoEngine.keyDown(35, false, true); }
t.run("a first letter", function () {
	eoEngine.enterText("Once upon a time there was a text with a large first letter.");
	t.eq("none at first", states().dropCap, "");
	eoEngine.runTool("dropCap", "text");
	t.noError("a drop cap");
	t.eq("in the text", states().dropCap, "text");
	eoEngine.runTool("dropCap", "margin");
	t.eq("in the margin", states().dropCap, "margin");
	eoEngine.runTool("dropCap", "");
	t.noError("without it");
	t.eq("gone", states().dropCap, "");
	t.eq("the text is whole", documentText().trim(), "Once upon a time there was a text with a large first letter.");
	eoEngine.runTool("dropCap", "text");
	end();
});
t.run("letters and lines", function () {
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("Spaced");
	eoEngine.keyDown(36, true, false);
	eoEngine.runTool("letterSpacing", 1);
	t.noError("spacing");
	t.ok("the spacing: " + states().letterSpacing, Math.abs(states().letterSpacing - 1) < 0.05);
	eoEngine.runTool("doubleStrikeout", true);
	t.eq("two lines through", states().doubleStrikeout, true);
	eoEngine.runTool("doubleStrikeout", false);
	eoEngine.runTool("paragraphBorders", ["left", "top", "right", "bottom"], "C00000", 1);
	t.noError("borders");
	var borders = doc().GetCurrentParagraph().Get_CompiledPr2(false).ParaPr.Brd;
	t.ok("around it", borders.Top.Value !== AscWord.BorderType.none && borders.Left.Value !== AscWord.BorderType.none && borders.Top.Color.r === 0xC0);
	eoEngine.runTool("paragraphBorders", ["bottom"]);
	borders = doc().GetCurrentParagraph().Get_CompiledPr2(false).ParaPr.Brd;
	t.ok("only below", borders.Top.Value === AscWord.BorderType.none && borders.Bottom.Value !== AscWord.BorderType.none);
	end();
});
t.run("the pages", function () {
	eoEngine.runTool("lineNumbers", true);
	t.noError("line numbers");
	t.eq("numbered", states().lineNumbers, true);
	eoEngine.runTool("lineNumbers", false);
	t.eq("not numbered", states().lineNumbers, false);
	eoEngine.runTool("lineNumbers", true);
	eoEngine.runTool("hyphenation", true);
	t.eq("hyphens", states().hyphenation, true);
	eoEngine.runTool("marks", true);
	t.eq("marks", states().marks, true);
	eoEngine.runTool("marks", false);
	var pages = eoEngine.getPageCount();
	eoEngine.runTool("blankPage");
	t.noError("a blank page");
	t.ok("more pages: " + eoEngine.getPageCount(), eoEngine.getPageCount() > pages);
	end();
	eoEngine.runTool("pageCount");
	t.noError("the number of pages");
	eoEngine.keyDown(13, false, false);
});
t.run("things to fill in", function () {
	eoEngine.runTool("checkBox");
	t.noError("a box to tick");
	eoEngine.keyDown(39, false, false);
	eoEngine.keyDown(35, false, false);
	eoEngine.keyDown(13, false, false);
	eoEngine.runTool("dropDown", ["Yes", "No", "Perhaps"]);
	t.noError("a list");
	end();
	eoEngine.keyDown(13, false, false);
	eoEngine.runTool("datePicker");
	t.noError("a date");
	end();
	eoEngine.keyDown(13, false, false);
	eoEngine.runTool("textField");
	t.noError("a place to write in");
	t.ok("four of them: " + doc().GetAllContentControls().length, doc().GetAllContentControls().length === 4);
	end();
	eoEngine.keyDown(13, false, false);
});
t.run("tables and text", function () {
	end();
	t.eq("nothing selected", (eoEngine.runTool("textToTable", "tab"), result()), false);
	eoEngine.enterText("a;b;c");
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("1;2;3");
	eoEngine.keyDown(38, true, false);
	eoEngine.keyDown(36, true, false);
	eoEngine.runTool("textToTable", "semicolon");
	t.noError("a table");
	t.eq("made", result(), true);
	var table = doc().GetAllTables()[0];
	t.ok("of two rows and three columns", table && table.GetRowsCount() === 2 && table.GetRow(0).GetCellsCount() === 3);
	table.GetRow(1).GetCell(2).GetContent().MoveCursorToStartPos();
	doc().SetDocPosType(0);
	eoEngine.runTool("cellPlace", "middle");
	t.noError("the text in the middle");
	eoEngine.runTool("tablePlace", 1);
	t.noError("the table in the middle");
	eoEngine.undo();
	eoEngine.undo();
});
t.run("headings", function () {
	end();
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("The first chapter");
	eoEngine.setStyle("Heading 1");
	eoEngine.keyDown(13, false, false);
	t.eq("their texts", eoEngine.getHeadings(), JSON.stringify(["The first chapter"]));
	eoEngine.runTool("crossReference", 0, "text");
	t.noError("a reference");
	t.ok("its text", documentText().split("The first chapter").length === 3);
	eoEngine.runTool("crossReference", 0, "page");
	t.noError("its page");
	eoEngine.runTool("updateFields");
	t.noError("up to date");
});
t.run("pictures of WordArt", function () {
	var styles = JSON.parse(eoEngine.previews("wordArt"));
	t.ok("styles: " + styles.length, styles.length > 5);
	eoEngine.runTool("wordArt", 2);
	t.noError("WordArt");
	t.ok("its text to type over", t.state().selection.length > 0);
	eoEngine.insertShape("rect");
	eoEngine.runTool("changeShape", "ellipse");
	t.noError("another shape");
	eoEngine.runTool("shapeTextPlace", "bottom");
	t.noError("its text below");
});
t.run("about the file", function () {
	eoEngine.runTool("setProperties", { title: "A title", creator: "Someone", subject: "Tests" });
	t.noError("properties");
	var properties = JSON.parse(eoEngine.getProperties());
	t.eq("kept", [properties.title, properties.creator, properties.subject, properties.keywords].join("|"), "A title|Someone|Tests|");
});
t.run("one that isn't there", function () {
	var failed = false;
	try {
		eoEngine.runTool("nothing");
	} catch (e) {
		failed = true;
	}
	t.ok("fails", failed);
});
t.done();
