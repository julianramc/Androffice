// document: document-templates/new/en-US/new.xlsx
// Cells from other apps' tables with their format, and copied for them (html.js)
function cell(name) { return Asc.editor.wb.getWorksheet().model.getRange2(name); }
t.run("a table", function () {
	eoEngine.selectCells(1, 1, 1, 1);
	eoEngine.paste("a\tb", "", "<table><tr><td style='font-weight:bold;background:#ffff00'>Name</td><td>Age</td></tr><tr><td>Ana</td><td style='color:#ff0000'>31</td></tr></table>");
	t.eq("pasting", window.eoPasteError || null, null);
	t.noError("pasting");
	t.eq("cells", ["B2", "C2", "B3", "C3"].map(function (name) { return cell(name).getValue(); }).join(), "Name,Age,Ana,31");
	t.eq("bold", cell("B2").getFont().getBold(), true);
	t.eq("not bold", !!cell("C2").getFont().getBold(), false);
	t.eq("filled", cell("B2").getFillColor() ? cell("B2").getFillColor().getRgb() : null, 0xffff00);
	t.eq("red", cell("C3").getFont().getColor().getRgb(), 0xff0000);
	t.eq("a number", cell("C3").getNumberValue(), 31);
});
t.run("one text", function () {
	eoEngine.selectCells(4, 4, 4, 4);
	eoEngine.paste("some words", "", "<span style='font-style:italic'>some words</span>");
	t.eq("pasting", window.eoPasteError || null, null);
	t.eq("in its cell", cell("E5").getValue(), "some words");
	t.eq("italic", cell("E5").getFont().getItalic(), true);
	eoEngine.undo();
	t.eq("undone", cell("E5").getValue(), "");
});
t.run("copying", function () {
	eoEngine.selectCells(1, 1, 2, 2);
	var copied = JSON.parse(eoEngine.copy());
	t.ok("internal", copied.internal.length > 0);
	t.ok("no own format", copied.html.indexOf("xslData") < 0);
	var back = eoHtml.parse(copied.html);
	var cells = back.getElementsByTagName("td");
	t.eq("cells: " + copied.html.substring(0, 300), cells.map(function (node) { return node.textContent; }).join(), "Name,Age,Ana,31");
	t.ok("bold", /font-weight:\s*(bold|700)|<b>/.test(copied.html));
	eoEngine.selectCells(1, 9, 1, 9);
	eoEngine.paste(copied.text, "", copied.html);
	t.eq("back again", [cell("B10").getValue(), cell("C11").getValue(), cell("B10").getFont().getBold()].join(), "Name,31,true");
});
t.done();
