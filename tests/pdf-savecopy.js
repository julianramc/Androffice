// document: editors-engine/tests/documents/subset-fonts.pdf
// Writing a copy (to share, to print, a draft) leaves the document as unsaved as it was; saving doesn't
function write(copy) {
	eoEngine.savesCopy = copy;
	eoEngine.beforeSave();
	eoEngine.afterSave(true);
	eoEngine.savesCopy = false;
	Asc.editor.CheckChangedDocument();
}
t.run("a copy", function () {
	t.ok("not modified yet", t.state().modified === false);
	eoEngine.editPage(0);
	t.noError("a change");
	t.ok("modified", t.state().modified === true);
	write(true);
	t.ok("still modified after a copy", t.state().modified === true);
	write(false);
	t.ok("not after saving", t.state().modified === false);
});
t.done();
