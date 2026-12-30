// document: editors-engine/tests/documents/default-width.pdf
// save: pdf-editpage-widths.pdf
// A font that only tells how wide its letters are once for all of them ("DW", as fixed width ones
// do), and 11.995 points as browsers write 12: once a page is edited and saved, its letters are
// where they were, as big
t.run("edits a line", function () {
	eoEngine.editPage(0);
	t.noError("editing the page");
	t.eq("no problem", eoEngine.editPageProblem(), "");
	var box = Asc.editor.getPDFDoc().GetPageInfo(0).drawings.filter(function (drawing) { return drawing.getDocContent().GetText({}).indexOf("Nota") >= 0; })[0];
	box.Recalculate();
	var sizes = {};
	box.getDocContent().CheckRunContent(function (run) {
		// Not the empty one each paragraph ends with, which has no size of the file
		if (run.Content.some(function (item) { return item.IsText(); }))
			sizes[run.Get_CompiledPr(false).FontSize] = true;
		return false;
	});
	t.ok("as big as they were: " + Object.keys(sizes), Object.keys(sizes).every(function (size) { return Math.abs(size - 11.995) < 0.02; }));
	// For screen readers
	var read = JSON.parse(eoEngine.textBlocks(0)).filter(function (block) { return block.text.indexOf("Nota") >= 0; })[0];
	t.ok("read where it is", read && Math.abs(read.left - box.x) < 0.5 && Math.abs(read.bottom - box.y - box.extY) < 0.5);
	function lines() {
		box.Recalculate();
		return box.getDocContent().Content.reduce(function (sum, paragraph) { return sum + paragraph.Lines.length; }, 0);
	}
	var before = lines(), width = box.extX;
	click(0, box.x + box.extX / 2, box.y + box.extY - 2);
	eoEngine.keyDown(35, false, true);
	// More than fits beside it: the box stays on the page
	eoEngine.commitText(new Array(30).join(" mucho"));
	lines();
	t.ok("on the page: " + (box.x + box.extX), box.x + box.extX <= eoEngine.getPageWidth(0) + 0.01);
	eoEngine.undo();
	t.eq("undone", lines() + " " + box.extX.toFixed(2), before + " " + width.toFixed(2));
	// Composed, as phones' keyboards do
	eoEngine.setComposingText(" 8");
	eoEngine.setComposingText(" 89");
	eoEngine.finishComposingText();
	t.noError("composing");
	t.eq("composed on its line", lines(), before);
	eoEngine.undo();
	t.eq("undone at once", lines() + " " + box.extX.toFixed(2), before + " " + width.toFixed(2));
	eoEngine.commitText(" 89");
	t.noError("typing");
	t.eq("on its line, which had no room left", lines(), before);
	t.ok("wider", box.extX > width + 4);
});
t.done();
