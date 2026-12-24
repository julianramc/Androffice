// The strokes pdf-ink.js saved
t.eq("the strokes", Asc.editor.getPDFDoc().annots.filter(function (annot) { return annot.IsInk(); }).length, 2);
t.done();
