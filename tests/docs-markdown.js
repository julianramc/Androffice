// document: editors-engine/tests/documents/notes.md
// save: docs-markdown.md
// Markdown opens with its headings, lists and tables, and is written again
var markdown = eoEngine.toMarkdown();
function has(name, part) { t.ok(name + " in " + JSON.stringify(markdown), markdown.indexOf(part) >= 0); }
has("title", "\n# Site visit\n\n");
has("words", "Checked the **main board** and the *cable trays*.");
// core reads the point after a link as a part of it
t.ok("link", /\[the standard\.?\]\(https:\/\/example\.com\/standard\?part=2\)/.test(markdown));
has("heading", "\n\n## To do\n\n");
has("list", "- Label the breakers\n- Tighten the busbars\n    - Phase A\n    - Phase B\n\n1. Turn off\n2. Measure\n\n");
has("table", "| Circuit | Current |\n| --- | --- |\n| Pumps | 12 A |\n| Lights | 6 A |");

// Its pure part: what would be marks is text, and marks touch the words
t.eq("escaped", eoMarkdown.write([{ kind: "text", spans: [{ text: "1. 2*3 [a] " }, { text: " b ", bold: true }, { text: "c" }] }]), "1\\. 2\\*3 \\[a\\]  **b** c\n");
t.eq("a level without the one before", eoMarkdown.write([{ kind: "item", level: 2, list: "a", ordered: false, spans: [{ text: "x" }] }]), "- x\n");
t.eq("numbers go on after a text", eoMarkdown.write([
	{ kind: "item", level: 0, list: "a", ordered: true, spans: [{ text: "x" }] },
	{ kind: "text", spans: [{ text: "y" }] },
	{ kind: "item", level: 0, list: "a", ordered: true, spans: [{ text: "z" }] }
]), "1. x\n\ny\n\n2. z\n");
t.eq("a code with marks", eoMarkdown.write([{ kind: "text", spans: [{ text: "a`b", code: true }] }]), "``a`b``\n");

eoEngine.keyDown(35, false, true);
eoEngine.commitText(" Añadido");
t.ok("typed at the end", /Añadido\*?\s*$/.test(eoEngine.toMarkdown()));
t.done();
