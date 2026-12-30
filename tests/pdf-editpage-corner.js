// document: editors-engine/tests/documents/page-corners.pdf
// save: pdf-editpage-corner.pdf
// The same page three times: from 0,0; from another corner (MediaBox, as Canva's); cut (CropBox)
t.run("edits each page", function () {
	[0, 1, 2].forEach(function (page) {
		eoEngine.editPage(page);
		t.noError("editing page " + page);
		t.eq("no problem on page " + page, eoEngine.editPageProblem(), "");
	});
});
t.done();
