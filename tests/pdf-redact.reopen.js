// document: pdf-redact.pdf
eoEngine.find("form", false, false, true);
t.eq("not in the saved file", t.state().search.count, 0);
eoEngine.endFind();
eoEngine.find("the", false, false, true);
t.ok("the rest is", t.state().search.count > 0);
t.done();
