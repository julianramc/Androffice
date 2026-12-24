// document: document-templates/new/en-US/new.docx
// save: docs-equations-ready.docx
// The formulas the app has ready (EquationUi.kt), as they are typed on a line
var formulas = [
	"P=√3⋅V_L⋅I_L⋅cos φ",
	"I=P/(√3⋅V⋅cos φ)",
	"S=√(P^2+Q^2)",
	"ΔV%=(√3⋅I⋅L⋅(R cos φ+X sin φ))/V⋅100",
	"I_cc=S_n/(√3⋅V_n⋅Z_cc)",
	"Z=√(R^2+(X_L-X_C)^2)",
	"R=ρ⋅L/A",
	"Q_c=P⋅(tan φ_1-tan φ_2)",
	"V_rms=√(1/T ∫_0^T v^2 dt)",
	"x=(-b±√(b^2-4ac))/2a",
	"dy/dx=lim┬(h→0) (f(x+h)-f(x))/h",
	"∫_a^b f(x)dx=F(b)-F(a)",
	"∑_(k=1)^n k=(n(n+1))/2",
	"[■(a&b@c&d)]"
];
t.run("each is written", function () {
	formulas.forEach(function (formula) {
		eoEngine.setEquation(formula, true);
		t.noError(formula);
		eoEngine.keyDown(37, false, false);
		var latex = JSON.parse(eoEngine.getEquation(false));
		t.ok(formula + " > " + latex, typeof latex === "string" && latex.length > 3 && latex.indexOf("_(") < 0 && latex.indexOf("^(") < 0);
		eoEngine.keyDown(35, false, true);
		eoEngine.keyDown(13, false, false);
	});
	t.eq("a place left empty", (eoEngine.setEquation("(a)/()", true), t.state().structure.inEquation), false);
});
t.done();
