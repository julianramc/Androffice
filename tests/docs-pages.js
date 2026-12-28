// document: document-templates/new/en-US/new.docx
// save: docs-pages.docx
// The pages' color, borders and watermark, bookmarks and links to places
function look() { return JSON.parse(eoEngine.getPageLook()); }
function target() { return JSON.parse(eoEngine.getLinkTarget()); }
t.run("the pages", function () {
	t.eq("nothing at first", JSON.stringify(look()), JSON.stringify({ color: "", border: null, watermark: null }));
	eoEngine.setPageColor("FFF2CC");
	t.noError("a color");
	t.eq("the color", look().color, "FFF2CC");
	eoEngine.setPageBorder({ color: "4472C4", size: 1.5, double: false });
	t.noError("borders");
	t.eq("the borders", JSON.stringify(look().border), JSON.stringify({ color: "4472C4", size: 1.5, double: false }));
	eoEngine.setWatermark({ text: "DRAFT", color: "808080", opacity: 0.5, diagonal: true });
	t.noError("a watermark");
	var mark = look().watermark;
	t.eq("the watermark", mark && [mark.text, mark.color, mark.diagonal, mark.image].join(), "DRAFT,808080,true,false");
	t.ok("see-through " + (mark && mark.opacity), mark && Math.abs(mark.opacity - 0.5) < 0.02);
	eoEngine.setWatermark({ text: "Borrador ñ", color: "C00000", opacity: 1, diagonal: false });
	t.eq("another instead", look().watermark.text + look().watermark.diagonal, "Borrador ñfalse");
	eoEngine.undo();
	t.eq("undone", look().watermark.text, "DRAFT");
	eoEngine.setPageBorder(null);
	t.eq("without borders", look().border, null);
	eoEngine.undo();
	eoEngine.setPageColor(null);
	t.eq("without color", look().color, "");
	eoEngine.undo();
	t.eq("again", look().color, "FFF2CC");
	t.eq("the text has the cursor", t.state().drawings.length, 0);
});
t.run("places", function () {
	eoEngine.enterText("First chapter");
	eoEngine.setStyle("Heading 1");
	eoEngine.keyDown(13, false, false);
	eoEngine.enterText("Some words here");
	t.eq("no bookmarks", eoEngine.getBookmarks(), "[]");
	t.ok("a good name", eoEngine.canNameBookmark("My_place"));
	t.ok("one with spaces isn't", !eoEngine.canNameBookmark("my place"));
	eoEngine.addBookmark("My_place");
	t.noError("a bookmark");
	t.eq("it is there", eoEngine.getBookmarks(), JSON.stringify(["My_place"]));
	t.ok("one of each name", !eoEngine.canNameBookmark("My_place"));
	eoEngine.keyDown(13, false, false);
	eoEngine.setPlaceLink({ heading: 0 }, "to the chapter");
	t.noError("a link to a heading");
	eoEngine.keyDown(37, false, false);
	t.ok("its place: " + JSON.stringify(target()), target().exists && target().anchor.length > 0 && target().text === "to the chapter");
	eoEngine.setPlaceLink({ bookmark: "My_place" }, "to the words");
	eoEngine.keyDown(37, false, false);
	t.eq("to the bookmark instead", target().anchor + "|" + target().text, "My_place|to the words");
	eoEngine.setPlaceLink({}, "to the words");
	eoEngine.keyDown(37, false, false);
	t.eq("to the beginning", target().anchor, "_top");
	eoEngine.setPlaceLink({ bookmark: "My_place" }, null);
	eoEngine.followLink();
	eoEngine.enterText("!");
	t.eq("the cursor went there", Asc.editor.WordControl.m_oLogicDocument.Content[1].GetText().trim().replace("!", ""), "Some words here");
	eoEngine.undo();
	eoEngine.gotoBookmark("My_place");
	t.noError("going to it");
	eoEngine.addBookmark("Other");
	eoEngine.removeBookmark("Other");
	t.eq("removed", eoEngine.getBookmarks(), JSON.stringify(["My_place"]));
});
t.run("in the mobile view", function () {
	eoEngine.setMobileView(true, 70, 130, 1);
	eoEngine.setWatermark({ text: "FINAL", color: "808080", opacity: 0.5, diagonal: true });
	t.noError("a watermark");
	eoEngine.setPageBorder({ color: "000000", size: 3, double: true });
	t.noError("borders");
	eoEngine.setMobileView(false);
	t.eq("both", look().watermark.text + look().border.size + look().border["double"], "FINAL3true");
});
t.done();
