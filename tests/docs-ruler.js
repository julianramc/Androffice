// document: document-templates/new/en-US/new.docx
// save: docs-ruler.docx
// The ruler: margins, indents and tabs
function ruler() { return JSON.parse(eoEngine.getRuler()); }
function near(name, actual, expected) { t.ok(name + ": " + actual + ", expected " + expected, Math.abs(actual - expected) < 0.05); }
eoEngine.commitText("Some text");
t.run("a page's margins", function () {
	var now = ruler(), page = JSON.parse(eoEngine.getPageSetup());
	near("left", now["left"], page["left"]);
	near("right", now["right"], page["width"] - page["right"]);
	near("top", now["top"], page["top"]);
	t.eq("the page", now["page"], 0);
	t.eq("no indents", [now["indentLeft"], now["indentRight"], now["first"]].join(), "0,0,0");
	t.ok("tabs at regular places", now["everyTab"] > 5 && now["tabs"].length === 0);
});
t.run("indents, in one step", function () {
	eoEngine.setIndents(20, 10, -5);
	t.noError("indents");
	var now = ruler();
	near("left", now["indentLeft"], 20);
	near("right", now["indentRight"], 10);
	near("first line", now["first"], -5);
	eoEngine.undo();
	near("undone", ruler()["indentLeft"], 0);
	near("the first line too", ruler()["first"], 0);
	eoEngine.redo();
});
t.run("tabs", function () {
	eoEngine.setTabs([{ "at": 60, "type": Asc.c_oAscTabType.Left }, { "at": 120, "type": Asc.c_oAscTabType.Right }]);
	t.noError("tabs");
	var tabs = ruler()["tabs"];
	t.eq("two", tabs.map(function (tab) { return Math.round(tab["at"]) + ":" + tab["type"]; }).join(), "60:" + Asc.c_oAscTabType.Left + ",120:" + Asc.c_oAscTabType.Right);
	eoEngine.setTabs([{ "at": 80, "type": Asc.c_oAscTabType.Center }]);
	t.eq("another in their place", ruler()["tabs"].map(function (tab) { return Math.round(tab["at"]); }).join(), "80");
	near("the indents stay", ruler()["indentLeft"], 20);
});
t.run("in a cell", function () {
	eoEngine.keyDown(35, false, true);
	eoEngine.keyDown(13, false, false);
	eoEngine.setIndents(0, 0, 0);
	eoEngine.insertTable(2, 2, "");
	eoEngine.keyDown(9, false, false); // Tab: the next cell
	var now = ruler();
	t.ok("its own sides", now["left"] > now["pageLeft"] + 20 && now["right"] <= now["pageRight"] + 1);
});
t.done();
