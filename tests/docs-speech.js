// document: document-templates/new/en-US/new.docx
// Reading aloud: the paragraphs that start on a page with their numbers, also in tables and text
// boxes, the area of a piece of them, and where to start
function blocks(page) { return JSON.parse(eoEngine.speechBlocks(page)); }
function areas(block, start, end) { return JSON.parse(eoEngine.speechAreas(0, block.id, start, end)); }
var logicDocument = Asc.editor.WordControl.m_oLogicDocument;
t.run("paragraphs, a list and a table", function () {
	eoEngine.paste("", "", "<h1>Title</h1><p>First one. Second one.</p><p> </p><ol><li>red</li><li>green</li></ol>" +
		"<table><tr><td>a</td><td>b</td></tr><tr><td>c</td><td>d</td></tr></table><p>End</p>");
	var read = blocks(0);
	t.eq("in order", read.map(function (block) { return block.text; }).join("|"), "Title|First one. Second one.|red|green|a|b|c|d|End");
	t.eq("numbers apart", read.map(function (block) { return block.label; }).join("|"), "||1.|2.|||||");
	t.ok("from top to bottom", read[0].top < read[1].top && read[1].top < read[2].top && read[2].top < read[8].top);
	t.ok("the end of each", read[0].bottom > read[0].top);
	t.eq("none on a page that isn't there", eoEngine.speechBlocks(7), "[]");
});
t.run("the area of a piece", function () {
	var read = blocks(0);
	var cursor = JSON.stringify(t.state().cursor);
	var first = areas(read[1], 0, 10), second = areas(read[1], 11, 22);
	t.eq("on its page", [first.length, first[0].page].join(), "1,0");
	t.ok("one after the other", second[0].points[0] > first[0].points[2] - 0.01);
	t.ok("in a table", areas(read[5], 0, 1)[0].points[0] > areas(read[4], 0, 1)[0].points[0]);
	t.eq("the cursor and selection stay", [JSON.stringify(t.state().cursor), t.state().selection.length].join(), [cursor, 0].join());
	t.eq("nothing without a text", eoEngine.speechAreas(0, "nothing", 0, 3), "[]");
});
t.run("where to start", function () {
	eoEngine.keyDown(36, false, true); // Ctrl+Home
	var read = blocks(0);
	var start = JSON.parse(eoEngine.speechStart());
	t.eq("at the start", [start.page, start.id === read[0].id, start.offset].join(), "0,true,0");
	eoEngine.keyDown(40, false, false); // Down
	eoEngine.setTextSelection(11, 17);
	start = JSON.parse(eoEngine.speechStart());
	t.eq("at the selection's start", [start.page, start.id === read[1].id, start.offset].join(), "0,true,11");
});
t.run("a paragraph over two pages", function () {
	eoEngine.keyDown(35, false, true); // Ctrl+End
	eoEngine.keyDown(13, false, false);
	var words = [];
	for (var i = 0; i < 1200; i++)
		words.push("word" + i);
	eoEngine.enterText(words.join(" "));
	var first = blocks(0), second = blocks(1);
	var long = first[first.length - 1];
	t.ok("whole on the page it starts on", long.text.indexOf("word1199") > 0);
	t.eq("not again on the next", second.length, 0);
	var end = areas(long, long.text.length - 8, long.text.length);
	t.ok("its end is on another page: " + end[0].page, end[0].page > 0);
	t.eq("it starts on the first", eoEngine.speechPage(long.id), "0");
	t.eq("gone", eoEngine.speechPage("nothing"), "-1");
	eoEngine.undo();
});
t.run("what was deleted with tracked changes isn't read", function () {
	eoEngine.setTrackChanges(true);
	eoEngine.keyDown(36, false, true);
	eoEngine.setTextSelection(0, 3);
	eoEngine.keyDown(46, false, false);
	eoEngine.setTrackChanges(false);
	t.eq("spaces in its place", blocks(0)[0].text, "   le");
	eoEngine.undo();
});
t.run("a text box", function () {
	eoEngine.keyDown(36, false, true);
	eoEngine.insertTextBox(0, 100, 200);
	eoEngine.enterText("In the box");
	var box = blocks(0).filter(function (block) { return block.text === "In the box"; });
	t.eq("read once", box.length, 1);
	var cursor = t.state().cursor, area = areas(box[0], 0, 10)[0];
	t.ok("where the cursor is after it: " + JSON.stringify([area, cursor]), Math.abs(area.points[2] - cursor.x1) < 0.5 && Math.abs(area.points[3] - cursor.y1) < 1.5);
	t.eq("starts in it", JSON.parse(eoEngine.speechStart()).id, box[0].id);
});
t.done();
