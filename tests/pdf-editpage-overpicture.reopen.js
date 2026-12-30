// The PDF pdf-editpage-overpicture.js saved
t.eq("the PDF editor", eoEngine.kind, "pdf");
eoEngine.find("Edited", true, false, true);
t.ok("the text typed", t.state().search.count > 0);
t.done();
