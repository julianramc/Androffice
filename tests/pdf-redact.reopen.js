// document: pdf-redact.pdf
eoEngine.find("texto", false, false, true);
t.eq("not in the saved file", t.state().search.count, 0);
eoEngine.endFind();
eoEngine.find("CERTIFICADO", false, false, true);
t.eq("nor what the area had", t.state().search.count, 0);
eoEngine.endFind();
eoEngine.find("ingeniera", false, false, true);
t.ok("the rest is", t.state().search.count > 0);
t.done();
