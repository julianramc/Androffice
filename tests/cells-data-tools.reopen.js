// The filter and link cells-data-tools.js saved
var ws = Asc.editor.wb.getWorksheet().model;
t.ok("the filter", !!ws.AutoFilter);
t.eq("its rows", [1, 2, 3, 4].map(function (row) { return ws.getRowHidden(row); }).join(), "false,false,true,true");
eoEngine.selectCells(4, 0, 4, 0);
t.eq("the link", t.state().link.url, "https://example.com");
t.done();
