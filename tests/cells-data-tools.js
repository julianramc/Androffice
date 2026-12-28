// document: document-templates/new/en-US/new.xlsx
// save: cells-data-tools.xlsx
// Sorting, filters, sums, links and copied formats on a sheet
function put(col, row, text) {
	eoEngine.selectCells(col, row, col, row);
	eoEngine.setCellText(text);
}
function text(col, row) {
	var ws = Asc.editor.wb.getWorksheet().model;
	return ws.getRange3(row, col, row, col).getValueWithFormat();
}
function hidden(row) { return Asc.editor.wb.getWorksheet().model.getRowHidden(row); }
var rows = [["Name", "City", "Amount"], ["Luz", "Cali", "30"], ["Ana", "Bello", "10"], ["Juan", "Cali", "20"], ["Eva", "Bello", "40"]];
rows.forEach(function (row, r) { row.forEach(function (value, c) { put(c, r, value); }); });

t.run("sums", function () {
	eoEngine.selectCells(2, 5, 2, 5);
	eoEngine.insertSum("SUM");
	t.noError("a sum");
	t.eq("of the numbers above", text(2, 5), "100");
	eoEngine.undo();
	t.eq("undone", text(2, 5), "");
	put(0, 8, "5");
	put(1, 8, "7");
	eoEngine.selectCells(2, 8, 2, 8);
	eoEngine.insertSum("AVERAGE");
	t.eq("of the numbers left of it", text(2, 8), "6");
	eoEngine.selectCells(6, 20, 6, 20);
	eoEngine.insertSum("SUM");
	t.eq("without numbers", t.state().sheet.warning, 1);
});
t.run("what the selection adds up to", function () {
	eoEngine.selectCells(2, 0, 2, 4);
	var stats = JSON.parse(eoEngine.selectionStats());
	t.eq("cells", stats.count, 5);
	t.eq("numbers", stats.numbers, 4);
	t.eq("the sum", stats.sum, "100");
	t.eq("the average", stats.average, "25");
	t.eq("least and most", stats.min + " " + stats.max, "10 40");
	eoEngine.selectCells(0, 0, 0, 4);
	stats = JSON.parse(eoEngine.selectionStats());
	t.eq("text only", stats.count + " " + stats.numbers + stats.sum, "5 0");
	eoEngine.selectColumns(2, 2);
	t.eq("a whole column", JSON.parse(eoEngine.selectionStats()).numbers >= 4, true);
	eoEngine.selectCells(0, 0, 16383, 1048575);
	t.ok("the whole sheet", JSON.parse(eoEngine.selectionStats()).count >= 15);
	t.ok("still the engine's", window["NATIVE_EDITOR_ENJINE"]);
});
t.run("sorting", function () {
	eoEngine.selectCells(2, 2, 2, 2);
	eoEngine.sortRows(true);
	t.noError("sorting");
	t.eq("the largest first", [1, 2, 3, 4].map(function (r) { return text(2, r); }).join(), "40,30,20,10");
	t.eq("whole rows", text(0, 1), "Eva");
	t.eq("the headings stay", text(2, 0), "Amount");
	eoEngine.selectCells(0, 1, 0, 1);
	eoEngine.sortRows(false);
	t.eq("by name", [1, 2, 3, 4].map(function (r) { return text(0, r); }).join(), "Ana,Eva,Juan,Luz");
});
t.run("a filter", function () {
	eoEngine.selectCells(1, 1, 1, 1);
	t.eq("none", JSON.stringify(t.state().sheet.filter), JSON.stringify({ here: false, active: false, ranges: [] }));
	eoEngine.toggleFilter();
	t.noError("on");
	t.eq("here", t.state().sheet.filter.here, true);
	var filter = JSON.parse(eoEngine.getFilter());
	t.eq("its column", filter.name, "City");
	t.eq("its values", filter.values.map(function (v) { return v.text + ":" + v.shown; }).join(), "Bello:true,Cali:true");
	eoEngine.setFilter([true, false]);
	t.noError("filtering");
	t.eq("rows hidden", [1, 2, 3, 4].map(hidden).join(), "false,false,true,true");
	t.eq("active", t.state().sheet.filter.active, true);
	t.eq("its headings", JSON.stringify(t.state().sheet.filter.ranges), JSON.stringify([{ r: 0, c1: 0, c2: 2, filtered: [1] }]));
	eoEngine.clearFilter();
	t.eq("all rows again", [1, 2, 3, 4].map(hidden).join(), "false,false,false,false");
	eoEngine.setFilter([false, true]);
	t.eq("the others", [1, 2, 3, 4].map(hidden).join(), "true,true,false,false");
	eoEngine.toggleFilter();
	t.eq("off", t.state().sheet.filter.ranges.length, 0);
	t.eq("all rows", [1, 2, 3, 4].map(hidden).join(), "false,false,false,false");
	eoEngine.toggleFilter();
	eoEngine.setFilter([true, false]);
});
t.run("a link", function () {
	eoEngine.selectCells(4, 0, 4, 0);
	t.eq("none yet", JSON.parse(eoEngine.getLinkTarget()).exists, false);
	eoEngine.setLink("https://example.com", "Page");
	t.noError("adding");
	t.eq("its text", text(4, 0), "Page");
	t.eq("its address", JSON.parse(eoEngine.getLinkTarget()).url, "https://example.com");
	eoEngine.selectCells(5, 0, 5, 0);
	eoEngine.setLink("https://example.com/2", "Other");
	eoEngine.removeLink();
	t.eq("removed", JSON.parse(eoEngine.getLinkTarget()).exists, false);
	t.eq("the text stays", text(5, 0), "Other");
});
t.run("a format goes to other cells", function () {
	eoEngine.selectCells(0, 0, 0, 0);
	eoEngine.setBold(true);
	eoEngine.setCellFill("FFEB3B");
	eoEngine.copyFormat();
	eoEngine.selectCells(1, 0, 2, 0);
	eoEngine.pasteFormat();
	t.noError("pasting");
	var state = t.state();
	t.eq("bold", state["interface"].Bold, true);
	t.eq("filled", state.sheet.cellFormat.fill, "FFEB3B");
	t.eq("the text stays", text(1, 0), "City");
});
t.done();
