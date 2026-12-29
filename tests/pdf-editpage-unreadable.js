// document: editors-engine/tests/documents/no-unicode.pdf
// save: pdf-editpage-unreadable.pdf
// A page whose file doesn't tell which letters its text has. In other fonts it would become other
// letters: it is only made editable in the file's, whose glyphs it keeps
var doc = Asc.editor.getPDFDoc();
function drawings() { return doc.GetPageInfo(0).drawings || []; }
function fonts() {
	var found = {};
	drawings().forEach(function (drawing) { drawing.getAllFonts(found); });
	return Object.keys(found);
}
t.ok("the page looks as if it could be edited", eoEngine.canEditPage(0));
t.run("leaves the page as it is without the file's fonts", function () {
	var co = window.eoCoState, socket = co.socket;
	// While co-editing, as not everyone has them
	co.socket = {};
	try {
		eoEngine.editPage(0);
	} finally {
		co.socket = socket;
	}
	var state = t.state();
	t.eq("without error", state.error, null);
	t.eq("the app can tell why", eoEngine.editPageProblem(), "unreadable");
	t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
	t.eq("no text boxes", drawings().length, 0);
	t.ok("nothing to undo", state.interface.CanUndo !== true);
	t.ok("nothing to redo", state.interface.CanRedo !== true);
	t.ok("so it can be tried again", eoEngine.canEditPage(0));
});
t.run("makes it editable with them", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	t.eq("drawn by sdkjs", eoEngine.pageOrigin(0), -1);
	t.ok("text boxes", drawings().length > 0);
	// sdkjs takes some codes for spaces, which it doesn't draw
	var seen = 0;
	drawings().forEach(function (drawing) {
		drawing.getDocContent().CheckRunContent(function (run) { run.Content.forEach(function (item) { seen += item.IsText() ? 1 : 0; }); });
	});
	t.ok("with letters to see: " + seen, seen > 10);
	t.ok("in the file's font: " + fonts(), fonts().length > 0 && fonts().every(function (name) { return name.indexOf(AscFonts.getEmbeddedFontPrefix()) === 0; }));
});
t.run("what is typed is in an installed one", function () {
	var drawing = drawings()[0];
	drawing.Recalculate();
	click(0, drawing.x + 5, drawing.y + 2);
	eoEngine.keyDown(36, false, true);
	eoEngine.commitText("Hola ");
	t.noError("typing");
	t.ok("typed", drawing.getDocContent().GetText({}).indexOf("Hola ") >= 0);
	t.ok("in a font that has it: " + fonts(), fonts().some(function (name) { return name.indexOf(AscFonts.getEmbeddedFontPrefix()) !== 0; }));
});
t.done();
