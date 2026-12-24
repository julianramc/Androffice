// document: document-templates/new/en-US/new.docx
// save: docs-equations.docx
// Equations written in LaTeX, read back and written anew
function math() { return Asc.editor.WordControl.m_oLogicDocument.GetAllMaths ? Asc.editor.WordControl.m_oLogicDocument.GetAllMaths().length : -1; }
var formulas = [
	"P=\\sqrt{3}VI\\cos\\varphi", "\\frac{a+b}{c}", "x=\\frac{-b\\pm\\sqrt{b^{2}-4ac}}{2a}", "\\int_{0}^{T}i^{2}dt",
	"\\sum_{k=1}^{n}k^{2}", "Z=R+jX", "\\begin{matrix}a&b\\\\c&d\\end{matrix}", "\\lim_{x\\to 0}\\frac{\\sin x}{x}", "\\vec{E}=-\\nabla V",
	"\\Delta V\\%=\\frac{\\sqrt{3}\\cdot I\\cdot L\\cdot(R\\cos\\varphi+X\\sin\\varphi)}{V}\\cdot 100"
];
t.run("an equation in a line", function () {
	eoEngine.enterText("Power: ");
	eoEngine.setEquation(formulas[0]);
	t.noError("adding");
	t.eq("the cursor is after it", JSON.parse(eoEngine.getEquation()), null);
	eoEngine.enterText(" in watts");
	t.ok("typing goes on in the text", documentText().indexOf("in watts") > 0);
	eoEngine.undo();
	eoEngine.undo();
	t.ok("one step of undo", documentText().indexOf("Power: ") === 0 && documentText().trim().length <= 7);
	eoEngine.redo();
	eoEngine.redo();
});
t.run("others", function () {
	formulas.slice(1).forEach(function (formula) {
		eoEngine.keyDown(35, false, true);
		eoEngine.keyDown(13, false, false);
		eoEngine.setEquation(formula);
		t.noError(formula);
	});
});
t.run("read back and written anew", function () {
	eoEngine.keyDown(35, false, true);
	eoEngine.keyDown(13, false, false);
	eoEngine.setEquation("\\frac{1}{2}");
	eoEngine.keyDown(37, false, false);
	var latex = JSON.parse(eoEngine.getEquation());
	t.ok("LaTeX: " + latex, typeof latex === "string" && latex.indexOf("\\frac") >= 0);
	eoEngine.setEquation("\\frac{3}{4}");
	t.noError("changing");
	eoEngine.keyDown(37, false, false);
	var changed = JSON.parse(eoEngine.getEquation());
	t.ok("changed: " + changed, typeof changed === "string" && changed.indexOf("3") >= 0 && changed.indexOf("1") < 0);
});
t.done();
