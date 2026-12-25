// document: document-templates/sample/sample.pptx
// Reading aloud: the texts of a slide, in groups and tables too, whatever slide is shown
function blocks(slide) { return JSON.parse(eoEngine.speechBlocks(slide)); }
t.run("the slides' texts", function () {
	var all = blocks(0);
	t.ok("the first slide has some: " + all.length, all.length > 0);
	eoEngine.gotoSlide(1);
	eoEngine.insertTextBox(1, 100, 60);
	eoEngine.enterText("One two");
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("Three");
	var read = blocks(1).filter(function (block) { return block.text === "One two" || block.text === "Three"; });
	t.eq("a paragraph each", read.map(function (block) { return block.text; }).join("|"), "One two|Three");
	var cursor = t.state().cursor;
	var start = JSON.parse(eoEngine.speechStart());
	t.eq("starts at the cursor", [start.page, start.id === read[1].id, start.offset].join(), "1,true,5");
	eoEngine.gotoSlide(0);
	var area = JSON.parse(eoEngine.speechAreas(1, read[0].id, 4, 7));
	t.eq("the area on its own slide", [area.length, area[0].page].join(), "1,1");
	t.ok("above the cursor: " + JSON.stringify([area, cursor]), area[0].points[7] <= cursor.y1 + 0.5 && cursor.y1 - area[0].points[7] < 5 && Math.abs(area[0].points[0] - cursor.x1) < 30);
	start = JSON.parse(eoEngine.speechStart());
	t.eq("without a cursor, the slide shown", [start.page, start.id].join(), "0,");
});
t.run("a table", function () {
	eoEngine.insertTable(2, 2);
	eoEngine.enterText("cell");
	var read = blocks(0);
	var cell = read.filter(function (block) { return block.text === "cell"; });
	t.eq("read", cell.length, 1);
	t.eq("its area", JSON.parse(eoEngine.speechAreas(0, cell[0].id, 0, 4)).length, 1);
});
t.done();
