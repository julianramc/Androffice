// The PDF pdf-editpage-widths.js saved: 7.2 points each letter, from 60 on
function edges(text) {
	eoEngine.find(text, true, false, true);
	var xs = [];
	t.state().selection.forEach(function (part) { xs = xs.concat(part.points.filter(function (value, i) { return i % 2 === 0; })); });
	eoEngine.endFind();
	return [Math.min.apply(null, xs) * 72 / 25.4, Math.max.apply(null, xs) * 72 / 25.4];
}
function isAt(text, start) {
	var found = edges(text), left = 60 + 7.2 * start, right = left + 7.2 * text.length;
	t.ok(text + " from " + left + " to " + right + ": " + found.join(" "), Math.abs(found[0] - left) < 2 && Math.abs(found[1] - right) < 2);
}
t.run("where they were", function () {
	isAt("Letras", 0);
	isAt("ancho", 17);
	isAt("final 89", 17);
});
t.done();
