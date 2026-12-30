// document: editors-engine/tests/documents/own-fonts.pdf
// save: pdf-editpage-ownfonts.pdf
// A page made editable looks as it did: in the fonts of the file and as big as there (9.96 points
// are what most programs write for 10, which core's reader gives as 9). Those only have the
// letters the document uses: others typed are in the installed font like them
var doc = Asc.editor.getPDFDoc();
var PREFIX = AscFonts.getEmbeddedFontPrefix();
function drawings() { return doc.GetPageInfo(0).drawings || []; }
function contents() {
	return drawings().map(function (drawing) { return drawing.getDocContent && drawing.getDocContent(); }).filter(function (content) { return !!content; });
}
function textBox(part) {
	return drawings().filter(function (drawing) {
		var content = drawing.getDocContent && drawing.getDocContent();
		return content && content.GetText({ "ParaSeparator": " " }).indexOf(part) >= 0;
	})[0];
}
function layOut() { drawings().forEach(function (drawing) { drawing.Recalculate(); }); }
// Every letter: { text, size, font, bold, width }
function letters() {
	var found = [];
	contents().forEach(function (content) {
		content.CheckRunContent(function (run) {
			var pr = run.Get_CompiledPr(false);
			run.Content.forEach(function (item) {
				if (item.IsText())
					found.push({ text: String.fromCodePoint(item.GetCodePoint()), size: pr.FontSize, font: pr.GetFontInfo(AscWord.fontslot_ASCII).Name, bold: pr.Bold, width: item.GetWidth() });
			});
			return false;
		});
	});
	return found;
}
// The letters of a word: the last ones with that text
function word(text) {
	var all = letters(), joined = all.map(function (letter) { return letter.text; }).join(""), at = joined.lastIndexOf(text);
	return at < 0 ? [] : all.slice(at, at + text.length);
}
function inFile(letter) { return letter.font.indexOf(PREFIX) === 0; }
// Puts the cursor at the start of the text box with this text
function tapStart(part) {
	var box = textBox(part);
	click(0, box.x + 3, box.y + box.extY / 2);
	eoEngine.keyDown(36, false, true);
}

t.run("makes the page editable", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	layOut();
	t.ok("letters", letters().length > 80);
	t.ok("in the file's fonts", letters().every(inFile));
	t.ok("no size cut off: " + word("Saldo").map(function (letter) { return letter.size; }), word("Saldo").every(function (letter) { return Math.abs(letter.size - 9.96) < 0.06; }));
	t.ok("nor the title's: " + word("Constancia").map(function (letter) { return letter.size; }), word("Constancia").every(function (letter) { return Math.abs(letter.size - 14.04) < 0.08; }));
	t.eq("the app shows an installed font", JSON.parse(eoEngine.getDocumentFonts()).some(function (name) { return name.indexOf(PREFIX) === 0; }), false);
});
t.run("types letters the font has in it", function () {
	tapStart("Saldo");
	t.ok("a cursor", t.state().cursor !== null);
	eoEngine.commitText("nota ");
	t.noError("typing");
	layOut();
	t.eq("all of them", word("nota").length, 4);
	t.ok("in the file's font", word("nota").every(inFile));
	t.ok("as big as the others", word("nota").every(function (letter) { return Math.abs(letter.size - 9.96) < 0.06 && letter.width > 0; }));
	t.eq("an installed font for the app", t.state().format.FontName.indexOf(PREFIX), -1);
});
t.run("types others in the installed one", function () {
	eoEngine.commitText("Quibdó ");
	t.noError("typing");
	layOut();
	t.eq("all of them", word("Quibdó").length, 6);
	t.ok("in one font", word("Quibdó").every(function (letter) { return !inFile(letter) && letter.font === word("Quibdó")[0].font; }));
	t.ok("as big as the others", word("Quibdó").every(function (letter) { return Math.abs(letter.size - 9.96) < 0.06 && letter.width > 0; }));
	t.ok("the rest stays in the file's", word("Saldo").every(inFile) && word("nota").every(inFile));
	t.ok("in their order", textBox("nota Quibdó Esta constancia") !== undefined);
	eoEngine.commitText("todo ");
	t.ok("typing goes on after them", textBox("nota Quibdó todo Esta constancia") !== undefined);
});
t.run("composes a word as keyboards do", function () {
	eoEngine.setComposingText("sal");
	eoEngine.setComposingText("saldo");
	eoEngine.commitText("saldo ");
	t.noError("composing");
	t.ok("once: " + textBox("Quibdó").getDocContent().GetText({}), textBox("todo saldo Esta constancia") !== undefined);
});
t.run("deletes them", function () {
	eoEngine.keyDown(8, false, false);
	t.ok("the last one", textBox("todo saldoEsta constancia") !== undefined);
	eoEngine.commitText(" ");
	t.ok("typed again", textBox("todo saldo Esta constancia") !== undefined);
});
t.run("makes a word bold in the installed font", function () {
	tapStart("Quibdó");
	eoEngine.keyDown(39, true, true);
	eoEngine.setBold(true);
	t.noError("bold");
	layOut();
	t.ok("bold", word("nota").length === 4 && word("nota").every(function (letter) { return letter.bold === true && !inFile(letter); }));
	t.ok("only it", word("Saldo").every(inFile));
	eoEngine.undo();
	t.ok("undone", word("nota").every(inFile));
	eoEngine.redo();
});
t.run("changes the color without the font", function () {
	tapStart("Constancia");
	eoEngine.keyDown(35, false, true);
	eoEngine.setTextColor("FF0000");
	t.noError("color");
	t.ok("in the file's font", word("Constancia").every(inFile));
});
t.done();
