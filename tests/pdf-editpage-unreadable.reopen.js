// The PDF pdf-editpage-unreadable.js saved
t.eq("the PDF editor", eoEngine.kind, "pdf");
t.eq("drawn from the file", eoEngine.pageOrigin(0), 0);
eoEngine.find("Hola", true, false, true);
t.ok("the text typed", t.state().search.count > 0);
t.done();
