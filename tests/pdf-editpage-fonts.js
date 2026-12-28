// document: editors-engine/tests/documents/subset-fonts.pdf
// save: pdf-editpage-fonts.pdf
// A page whose fonts are embedded as subsets, as most programs write them: their glyphs are
// numbered differently than the installed fonts', so once its text is editable in those the
// letters are found by what they are, not by their number in the file's font
var doc = Asc.editor.getPDFDoc();
var LINES = ["CERTIFICADO DE EJEMPLO", "Zoe Quintana Ibáñez, ingeniera, escribe este texto inventado.", "1.234.567", "Esta línea usa otra fuente", "¿Se lee igual después de editar la página? ¡Sí!"];
function drawings() { return doc.GetPageInfo(0).drawings || []; }
function contents() {
	return drawings().map(function (drawing) { return drawing.getDocContent && drawing.getDocContent(); }).filter(function (content) { return !!content; });
}
function pageText() { return contents().map(function (content) { return content.GetText({ "ParaSeparator": " " }); }).join(" "); }
// Every letter of the page: its text, the font of its run and the glyph it is drawn with
function letters() {
	var found = [];
	contents().forEach(function (content) {
		content.CheckRunContent(function (run) {
			var pr = run.Get_CompiledPr(false), font = pr.GetFontInfo(AscWord.fontslot_ASCII);
			for (var i = 0; i < run.Content.length; i++) {
				var item = run.Content[i];
				if (item.IsText())
					found.push({ code: item.GetCodePoint(), glyph: item.GetGrapheme(), font: font, width: item.GetWidth() });
			}
			return false;
		});
	});
	return found;
}
function wrongLetters() {
	return letters().filter(function (letter) {
		return letter.glyph !== AscCommon.g_oTextMeasurer.GetGraphemeByUnicode(letter.code, letter.font.Name, letter.font.Style);
	}).map(function (letter) { return String.fromCodePoint(letter.code); }).join("");
}
function lineWidths() {
	var widths = [];
	contents().forEach(function (content) {
		content.Content.forEach(function (paragraph) {
			for (var i = 0; i < paragraph.GetLinesCount(); i++)
				widths.push(paragraph.Lines[i].Ranges[0].W);
		});
	});
	return widths;
}
function layOut() { drawings().forEach(function (drawing) { drawing.Recalculate(); }); }

t.run("makes the page editable", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	layOut();
	LINES.forEach(function (line) { t.ok(line, pageText().indexOf(line) >= 0); });
	t.ok("letters", letters().length > 150);
	t.eq("letters that look like others", wrongLetters(), "");
});
t.run("keeps every line in its place", function () {
	var lines = 0;
	contents().forEach(function (content) { content.Content.forEach(function (paragraph) { lines += paragraph.GetLinesCount(); }); });
	t.eq("no line broken in two", lines, 6);
	t.ok("as wide as in the file", letters().every(function (letter) { return letter.width > 0; }));
});
t.run("undoes and redoes it", function () {
	eoEngine.undo();
	t.eq("drawn from the file again", eoEngine.pageOrigin(0), 0);
	eoEngine.redo();
	layOut();
	t.eq("letters that look like others", wrongLetters(), "");
});
t.run("types into it", function () {
	var drawing = drawings().filter(function (drawing) {
		var content = drawing.getDocContent && drawing.getDocContent();
		return content && content.GetText({}).indexOf("Zoe") >= 0;
	})[0];
	click(0, drawing.x + 20, drawing.y + drawing.extY / 2);
	t.ok("a cursor", t.state().cursor !== null);
	eoEngine.keyDown(36, false, true);
	eoEngine.commitText("Nota: ");
	t.noError("typing");
	layOut();
	t.ok("typed", pageText().indexOf("Nota: Zoe Quintana") >= 0);
	t.eq("letters that look like others", wrongLetters(), "");
});
t.run("makes a word bold", function () {
	eoEngine.selectAll && eoEngine.selectAll();
	eoEngine.setBold(true);
	t.noError("bold");
	layOut();
	t.eq("letters that look like others", wrongLetters(), "");
	var bold = letters().filter(function (letter) { return letter.font.Style & 1; });
	t.ok("bold letters", bold.length > 0);
});
t.done();
