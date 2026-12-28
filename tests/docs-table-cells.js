// document: document-templates/new/en-US/new.docx
// Rows and columns put in a table: typing goes on in them
function table() { return Asc.editor.WordControl.m_oLogicDocument.GetCurrentTable(); }
function textOf(row, cell) { return table().GetRow(row).GetCell(cell).Content.GetText({ ParaSeparator: "" }).trim(); }
t.run("a row below", function () {
	eoEngine.insertTable(2, 1);
	eoEngine.enterText("One");
	eoEngine.tableAction("rowBelow");
	t.noError("a row");
	t.eq("nothing selected", t.state().selection.length, 0);
	eoEngine.enterText("Two");
	t.eq("rows", table().GetRowsCount(), 2);
	t.eq("the first row stays", textOf(0, 0), "One");
	t.eq("typed in the new one", textOf(1, 0), "Two");
});
t.run("a row above and a column", function () {
	eoEngine.tableAction("rowAbove");
	eoEngine.enterText("Between");
	t.eq("typed above", textOf(1, 0), "Between");
	eoEngine.tableAction("columnRight");
	eoEngine.enterText("Right");
	t.eq("columns", table().GetRow(0).GetCellsCount(), 3);
	t.eq("typed at the top of the column", textOf(0, 1), "Right");
	t.noError("a column");
});
t.done();
