// document: document-templates/new/en-US/new.xlsx
// What there is for a formula in the active cell: the table around it or beside it
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function context(col, row) {
	eoEngine.selectCells(col, row, col, row);
	return JSON.parse(eoEngine.formulaContext());
}
t.eq("an empty sheet", JSON.stringify(context(0, 0)), JSON.stringify({ cell: "A1", sheet: "Sheet1", range: "", header: false, columns: [], formula: "" }));
[["City", "Kind", "Value"], ["Bello", "Pump", "10"], ["Cali", "Pump", "20.5"], ["Bello", "Light", "30"]].forEach(function (line, row) {
	line.forEach(function (text, col) { put(col + 1, row + 1, text); });
});
var beside = context(6, 2);
t.eq("a table on its left", [beside.cell, beside.range, beside.header].join(" "), "G3 B2:D5 true");
t.eq("its columns", JSON.stringify(beside.columns), JSON.stringify([
	{ letter: "B", title: "City", samples: ["Bello", "Cali"] }, { letter: "C", title: "Kind", samples: ["Pump", "Light"] },
	{ letter: "D", title: "Value", samples: ["10", "20.5", "30"] }
]));
t.eq("a table above", context(3, 9).range, "B2:D5");
put(3, 9, "=SUM(D3:D5)");
t.eq("its formula", context(3, 9).formula, "=SUM(D3:D5)");
t.eq("far from everything", context(12, 60).range, "");
t.done();
