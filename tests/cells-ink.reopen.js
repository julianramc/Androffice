// The stroke cells-ink.js saved
t.eq("the stroke", Asc.editor.wb.getWorksheet().objectRender.controller.getDrawingObjects(0).filter(function (drawing) { return inkLines(drawing); }).length, 1);
t.done();
