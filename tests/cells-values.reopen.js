// The saved file has the limits, formats, sparklines and the tab's color
function sheet() { return Asc.editor.wb.getWorksheet().model; }
t.run("reopened", function () {
	eoEngine.selectCells(6, 2, 6, 2);
	t.eq("a typed list", eoEngine.getChoices(), JSON.stringify(["Yes", "No", "Perhaps \"soon\""]));
	eoEngine.selectCells(7, 1, 7, 1);
	t.eq("a list of cells", eoEngine.getChoices(), JSON.stringify(["Cali", "Bello", "Itagui"]));
	var rules = JSON.parse(eoEngine.getRules(true));
	t.eq("the rules", rules.map(function (rule) { return rule.type; }).join(), "containsText,iconSet,colorScale,cellIs");
	t.eq("their look", rules[3].fill + rules[3].color, "FFC7CE9C0006");
	t.eq("sparklines", sheet().aSparklineGroups.length, 2);
	t.eq("the tab's color", t.state().sheet.sheets[0].color, "C55A11");
	t.noError("showing it");
});
t.done();
