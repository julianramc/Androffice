// document: document-templates/new/en-US/new.docx
// save: docs-paste-html.docx
// Text with its format from other apps (html.js), and copied for them
var PICTURE = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAQAAAACCAIAAADwyuo0AAAAEElEQVR4nGP4z8AARwzIHABvqgf5gNwAKAAAAABJRU5ErkJggg==";
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
function last(back) { return logicDocument.Content[logicDocument.Content.length - (back || 1)]; }
// The formats of a paragraph's text: "bold red [Arial 20] two"
function runs(paragraph) {
	var result = [];
	paragraph.CheckRunContent(function (run) {
		var text = run.GetText();
		if (!text)
			return;
		var pr = run.Get_CompiledPr(false);
		result.push((pr.Bold ? "b" : "") + (pr.Italic ? "i" : "") + (pr.Underline ? "u" : "") + (pr.Strikeout ? "s" : "") +
			":" + (pr.Color && !pr.Color.Auto ? [pr.Color.r, pr.Color.g, pr.Color.b].join(",") : "") + ":" + pr.FontSize + ":" + text);
	});
	return result.join("|");
}
function paste(html, text) {
	window.eoPasteError = null;
	eoEngine.paste(text || "plain", "", html);
	t.eq("pasting " + html.substring(0, 40), window.eoPasteError, null);
	t.noError("pasting " + html.substring(0, 40));
}
var base = 11;
t.run("words", function () {
	eoEngine.enterText("Start: ");
	base = logicDocument.GetCalculatedTextPr().FontSize;
	paste("<p>one <b>two</b> <span style=\"color:#ff0000;font-size:20pt;font-style:italic\">three</span></p>");
	t.eq("the text", documentText().trim(), "Start: one two three");
	var all = logicDocument.Content.map(runs).join("//");
	t.ok("bold: " + all, all.indexOf("b::" + base + ":two") >= 0);
	t.ok("red, 20 and italic: " + all, all.indexOf("i:255,0,0:20:three") >= 0);
	t.ok("the rest as the document: " + all, all.indexOf("::" + base + ":one") >= 0);
	eoEngine.undo();
	t.eq("undone at once", documentText().trim(), "Start:");
	eoEngine.redo();
});
t.run("paragraphs and a heading", function () {
	eoEngine.keyDown(35, true, false);
	eoEngine.keyDown(13, false, false);
	paste("<h2>Title</h2><p style='text-align:center'>middle</p><p>end &amp; more</p>");
	var titles = logicDocument.Content.filter(function (element) { return element.GetText && element.GetText().trim() === "Title"; });
	t.eq("one title", titles.length, 1);
	t.eq("a heading's style", logicDocument.GetStyles().Get(titles[0].GetParagraphStyle()).GetName(), "Heading 2");
	var middle = logicDocument.Content.filter(function (element) { return element.GetText && element.GetText().trim() === "middle"; })[0];
	t.eq("centered", middle.GetParagraphAlign(), 2);
	t.ok("all: " + documentText(), documentText().indexOf("end & more") > 0);
});
t.run("lists", function () {
	eoEngine.keyDown(35, true, false);
	eoEngine.keyDown(13, false, false);
	paste("<ul><li>apples</li><li>pears<ol><li>green</li></ol></li></ul>");
	var items = logicDocument.Content.filter(function (element) { return element.GetNumPr && element.GetNumPr(); });
	t.eq("items", items.map(function (item) { return item.GetText({ "Numbering": false }).trim() + item.GetNumPr().Lvl; }).join(), "apples0,pears0,green1");
});
t.run("a table", function () {
	eoEngine.keyDown(35, true, false);
	eoEngine.keyDown(13, false, false);
	paste("<style>.x{background:#ffeb3b}</style><table border=1><tr><th>Name</th><th colspan=2>Age</th></tr><tr><td class=x>Ana</td><td>3</td><td>4</td></tr></table><p>after</p>");
	var tables = logicDocument.GetAllTables();
	t.eq("a table", tables.length, 1);
	var table = tables[0];
	t.eq("rows and cells", table.GetRowsCount() + "," + table.GetRow(0).GetCellsCount() + "," + table.GetRow(1).GetCellsCount(), "2,2,3");
	t.eq("a cell", table.GetRow(1).GetCell(0).Content.GetText().trim(), "Ana");
	var shd = table.GetRow(1).GetCell(0).Get_Shd();
	t.eq("filled", shd && shd.Color ? [shd.Color.r, shd.Color.g, shd.Color.b].join() : "", "255,235,59");
	t.eq("a border", table.GetRow(1).GetCell(0).Get_Borders().Left.Value, 1);
	t.eq("a wide cell", table.GetRow(0).GetCell(1).Get_GridSpan(), 2);
});
t.run("links", function () {
	function links() {
		var found = [];
		logicDocument.GetAllParagraphs().forEach(function (paragraph) {
			paragraph.Content.forEach(function (item) {
				if (item.GetValue && item.GetToolTip)
					found.push(item.GetValue() + " " + item.GetSelectedText(true));
			});
		});
		return found.join("|");
	}
	eoEngine.keyDown(35, true, false);
	eoEngine.keyDown(13, false, false);
	// Also those that look as the text around them, or follow each other
	paste("<p>see <a href='https://example.com/a?b=1&amp;c=2'>the page</a> and <a href='https://example.com/b' style='color:inherit;text-decoration:none'>this</a><a href='https://example.com/c'>that</a></p>");
	t.eq("their addresses and texts", links(), "https://example.com/a?b=1&c=2 the page|https://example.com/b this|https://example.com/c that");
	t.ok("the text: " + documentText().slice(-60), documentText().indexOf("see the page and thisthat") > 0);
});
t.run("a picture", function () {
	eoEngine.keyDown(35, true, false);
	eoEngine.keyDown(13, false, false);
	paste("<p>picture <img width=96 height=48 src='" + PICTURE + "'></p>");
	var drawings = logicDocument.GetAllDrawingObjects();
	t.eq("a picture", drawings.length, 1);
	t.ok("its size", Math.abs(drawings[0].Extent.W - 25.4) < 0.5 && Math.abs(drawings[0].Extent.H - 12.7) < 0.5);
	t.ok("its file: " + drawings[0].GraphicObj.getImageUrl(), /^scan-.*\.png$/.test(drawings[0].GraphicObj.getImageUrl()));
});
t.run("a picture between documents", function () {
	function names() { return logicDocument.GetAllDrawingObjects().map(function (drawing) { return drawing.GraphicObj.getImageUrl(); }); }
	eoEngine.keyDown(36, true, false);
	var copied = JSON.parse(eoEngine.copy()), name = names()[0];
	t.eq("its file is told", copied.pictures.join(), name);
	eoEngine.keyDown(35, false, true);
	eoEngine.keyDown(13, false, false);
	eoEngine.paste(copied.text, copied.internal, copied.html);
	t.noError("pasting in the same document");
	t.eq("the same file", names().join(), name + "," + name);
	eoEngine.undo();
	var files = {};
	files[name] = "eo_other.png";
	eoEngine.paste(copied.text, copied.internal, copied.html, files);
	t.noError("pasting in another one");
	t.eq("the file it became there", names().join(), name + ",eo_other.png");
	eoEngine.undo();
	t.eq("undone", names().join(), name);
});
t.run("what holds nothing", function () {
	eoEngine.keyDown(35, true, false);
	eoEngine.keyDown(13, false, false);
	paste("<script>x</scr" + "ipt><img src='https://example.com/x.png'>", "only plain");
	t.ok("falls back", documentText().indexOf("only plain") > 0);
});
t.run("copying", function () {
	eoEngine.selectAll();
	var copied = JSON.parse(eoEngine.copy());
	t.ok("internal", copied.internal.indexOf("docData;") === 0);
	t.ok("text", copied.text.indexOf("one two three") >= 0);
	t.ok("without sdkjs' format", copied.html.length > 0 && copied.html.indexOf("docData") < 0);
	t.ok("short: " + copied.html.length, copied.html.length < 30000);
	t.ok("a picture: " + (/<img[^>]*>/.exec(copied.html) || [""])[0], /<img[^>]*src="eo-image:scan-[^"]*"/.test(copied.html));
	var back = eoHtml.parse(copied.html, { picture: function () { return ""; } });
	t.ok("bold", back.getElementsByTagName("b").some(function (node) { return node.textContent === "two"; }));
	t.eq("a table", back.getElementsByTagName("table").length, 1);
	t.eq("items", back.getElementsByTagName("li").length, 3);
	t.ok("a link: " + (/<a\b[^>]*>/.exec(copied.html) || [""])[0], back.getElementsByTagName("a").some(function (node) { return node.href === "https://example.com/a?b=1&c=2"; }));
});
t.done();
