// The file docs-markdown.js saved, as Markdown again
var markdown = eoEngine.toMarkdown();
["\n# Site visit\n\n", "**main board**", "## To do", "    - Phase B\n\n1. Turn off", "| Pumps | 12 A |", "Añadido"].forEach(function (part) {
	t.ok(JSON.stringify(part) + " in " + JSON.stringify(markdown), markdown.indexOf(part) >= 0);
});
t.done();
