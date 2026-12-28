// document: document-templates/new/en-US/new.xlsx
// save: cells-pivot.xlsx
// Pivot tables: from a table on a new sheet, with other fields, refreshed
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function text(col, row) {
	var ws = Asc.editor.wb.getWorksheet().model;
	return ws.getRange3(row, col, row, col).getValueWithFormat();
}
function row(r, count) {
	var cells = [];
	for (var c = 0; c < count; ++c)
		cells.push(text(c, r));
	return cells.join("|");
}
[["City", "Month", "Sales"], ["Cali", "Jan", "30"], ["Bello", "Jan", "10"], ["Cali", "Feb", "20"], ["Bello", "Feb", "40"], ["Cali", "Jan", "5"]]
	.forEach(function (cells, r) { cells.forEach(function (value, c) { put(c, r, value); }); });

t.run("the data", function () {
	eoEngine.selectCells(1, 2, 1, 2);
	var source = JSON.parse(eoEngine.pivotSource());
	t.eq("the table around the cell", source.range, "Sheet1!$A$1:$C$6");
	t.eq("its headings", source.fields.map(function (field) { return field.name + ":" + field.number; }).join(), "City:false,Month:false,Sales:true");
	eoEngine.selectCells(9, 20, 9, 20);
	t.eq("none in empty cells", JSON.parse(eoEngine.pivotSource()).fields.length, 0);
	t.eq("no pivot table here", eoEngine.getPivot(), "null");
});
t.run("a new one", function () {
	eoEngine.insertPivot("Sheet1!$A$1:$C$6", "Summary", { rows: [0], columns: [], filters: [], values: [{ field: 2, function: "Sum", name: "Total sales" }] });
	t.noError("inserted");
	var state = t.state().sheet;
	t.eq("on a new sheet", state.sheets.map(function (sheet) { return sheet.name; }).join(), "Summary,Sheet1");
	t.eq("which is shown", state.active, 0);
	t.eq("without a warning", state.warning, null);
	t.eq("a row for each city", [row(3, 2), row(4, 2), row(5, 2)].join(" "), "Bello|50 Cali|55 Grand Total|105");
	eoEngine.selectCells(0, 3, 0, 3);
	var pivot = JSON.parse(eoEngine.getPivot());
	t.eq("its fields", JSON.stringify([pivot.rows, pivot.columns, pivot.filters, pivot.values]),
		JSON.stringify([[0], [], [], [{ field: 2, name: "Total sales", function: "Sum" }]]));
	t.eq("the state says so", t.state().sheet.pivot, true);
});
t.run("other fields", function () {
	eoEngine.setPivot({ rows: [1], columns: [0], filters: [], values: [{ field: 2, function: "Count", name: "How many" }, { field: 2, function: "Max", name: "Most" }] });
	t.noError("changed");
	t.eq("no warning", t.state().sheet.warning, null);
	eoEngine.selectCells(0, 4, 0, 4);
	var pivot = JSON.parse(eoEngine.getPivot());
	t.eq("now", JSON.stringify([pivot.rows, pivot.columns, pivot.values.map(function (value) { return value.function; })]), JSON.stringify([[1], [0], ["Count", "Max"]]));
	eoEngine.setPivot({ rows: [1], columns: [], filters: [0], values: [{ field: 2, function: "Average", name: "Mean" }] });
	t.noError("with a filter");
	eoEngine.undo();
	eoEngine.selectCells(0, 4, 0, 4);
	t.eq("undone", JSON.parse(eoEngine.getPivot()).values.length, 2);
	eoEngine.selectCells(20, 30, 20, 30);
	t.eq("outside of it", t.state().sheet.pivot, false);
	eoEngine.setPivot({ rows: [0], columns: [], filters: [], values: [{ field: 2, function: "Sum", name: "Total sales" }] });
});
t.run("refreshed", function () {
	eoEngine.showSheet(1);
	put(2, 1, "130");
	eoEngine.refreshPivots();
	t.noError("refreshed");
	eoEngine.showSheet(0);
	t.eq("the new total", row(4, 2), "Cali|155");
	eoEngine.showSheet(1);
	eoEngine.insertPivot("Sheet1!$H$1:$K$4", "Empty", { rows: [0], values: [] });
	t.eq("without headings", t.state().sheet.warning, 4);
	eoEngine.showSheet(0);
	eoEngine.selectCells(0, 3, 0, 3);
});
t.done();
