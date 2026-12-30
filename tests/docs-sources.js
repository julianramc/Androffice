// document: document-templates/new/en-US/new.docx
// save: docs-sources.docx
// Citations and the list of references
var NAMES = 'xmlns:b="http://schemas.openxmlformats.org/officeDocument/2006/bibliography"';
function sourcesXml(titles) {
	return '<b:Sources StyleName="APA" Version="6" ' + NAMES + '>' + titles.map(function (title, index) {
		return '<b:Source><b:Tag>Src' + index + '</b:Tag><b:SourceType>Book</b:SourceType><b:Title>' + title + '</b:Title></b:Source>';
	}).join("") + '</b:Sources>';
}
function reference(name) { return [{ "text": name + " (2020). " }, { "text": "The title", "italic": true }, { "text": ". Norma." }]; }
function paragraphs() { return documentText().split("\n").map(function (line) { return line.trim(); }).filter(function (line) { return line; }); }
function documentFields() { return Asc.editor.WordControl.m_oLogicDocument.GetAllFields(false); }
t.run("no sources at first", function () {
	t.eq("sources", eoEngine.getSources(), "");
	t.eq("citations", eoEngine.getCitations(), "[]");
});
t.run("a citation", function () {
	eoEngine.enterText("Coffee grows in the mountains ");
	eoEngine.runTool("cite", "Src0", "(Paz, 2020)", "", sourcesXml(["Coffee &amp; milk"]));
	t.noError("cited");
	eoEngine.enterText(" and it is good ");
	eoEngine.runTool("cite", "Src1", "(Gil, 2020, p. 7)", "7", sourcesXml(["Coffee &amp; milk", "Water"]));
	eoEngine.enterText(".");
	t.eq("the text", documentText().trim(), "Coffee grows in the mountains (Paz, 2020) and it is good (Gil, 2020, p. 7).");
	t.eq("where", eoEngine.getCitations(), '[{"tag":"Src0","pages":""},{"tag":"Src1","pages":"7"}]');
	t.ok("the sources: " + eoEngine.getSources(), eoEngine.getSources().indexOf("<b:Title>Water</b:Title>") > 0 && eoEngine.getSources().indexOf("Coffee &amp; milk") > 0);
	eoEngine.undo();
	eoEngine.undo();
	eoEngine.redo();
	eoEngine.redo();
	t.ok("after undoing too", eoEngine.getSources().indexOf("Water") > 0);
});
t.run("the references", function () {
	eoEngine.keyDown(13, false, false);
	eoEngine.runTool("renewReferences", ["(Paz, 2020)", "(Gil, 2020, p. 7)"], [reference("Gil"), reference("Paz")], "References");
	t.noError("a list");
	var lines = paragraphs();
	t.ok("the list's field has its end", documentFields().some(function (field) { return /BIBLIOGRAPHY/.test(field.GetInstructionLine()); }));
	t.eq("a title and one for each", lines.slice(1).join("|"), "References|Gil (2020). The title. Norma.|Paz (2020). The title. Norma.");
	// Again: where it is, with what changed
	eoEngine.keyDown(36, false, true);
	eoEngine.runTool("renewReferences", ["(Paz, 2021)", "(Gil, 2020, p. 7)"], [reference("Gil"), reference("Paz"), reference("Zea")], "References");
	t.noError("renewed");
	lines = paragraphs();
	t.eq("the citation", lines[0], "Coffee grows in the mountains (Paz, 2021) and it is good (Gil, 2020, p. 7).");
	t.eq("the list", lines.slice(1).join("|"), "References|Gil (2020). The title. Norma.|Paz (2020). The title. Norma.|Zea (2020). The title. Norma.");
	t.eq("still two", JSON.parse(eoEngine.getCitations()).length, 2);
	// Without a title the list isn't made, only what there is renewed
	eoEngine.runTool("renewReferences", ["(Paz, 2020)", "(Gil, 2020, p. 7)"], [reference("Gil")], "");
	t.eq("shorter", paragraphs().slice(1).join("|"), "References|Gil (2020). The title. Norma.");
});
t.done();
