// The PDF pdf-signature-space.js saved: the text typed, and its fields as they were
var fields = Asc.editor.getPDFDoc().widgets;
eoEngine.find("Nuevo Contrato", true, false, true);
t.ok("the text typed", t.state().search.count > 0);
t.eq("both fields", fields.length, 2);
t.ok("the space to sign", fields.some(function (field) { return field.GetType() === AscPDF.FIELD_TYPES.signature; }));
t.ok("the one filled in", fields.some(function (field) { return field.GetValue && field.GetValue() === "Persona de prueba"; }));
t.done();
