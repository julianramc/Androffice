// The PDF pdf-editpage-ownfonts.js saved: with what was typed, and the rest as it was
t.eq("the PDF editor", eoEngine.kind, "pdf");
t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
["nota Quibdó todo saldo Esta constancia es inventada", "Saldo final: 1.234.567 pesos", "Constancia de prueba", "sirve para probar el editor"].forEach(function (text) {
	t.run("finds " + text, function () {
		eoEngine.find(text, true, false, true);
		t.ok("in the file: " + text, t.state().search.count > 0);
		eoEngine.endFind();
	});
});
t.run("can be made editable again", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
});
t.done();
