// The PDF pdf-editpage-fonts.js saved with its edited page: its text is found and copied as before
t.eq("the PDF editor", eoEngine.kind, "pdf");
t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
["Nota: Zoe Quintana", "CERTIFICADO DE EJEMPLO", "1.234.567", "otra fuente del mismo documento", "después de editar"].forEach(function (text) {
	t.run("finds " + text, function () {
		eoEngine.find(text, true, false, true);
		t.ok("in the file: " + text, t.state().search.count > 0);
		eoEngine.endFind();
	});
});
t.done();
