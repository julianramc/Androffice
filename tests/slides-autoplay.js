// document: document-templates/sample/sample.pptx
// Animations that play by themselves when their slide comes, as this presentation's
function show(slide) { return JSON.parse(eoEngine.slideShow(slide)); }
// Which layers are to be seen after all steps
function seen(shown) {
	var visible = shown.layers.map(function () { return true; });
	shown.steps.forEach(function (frames) {
		frames.forEach(function (frame) { frame[1].forEach(function (change) { visible[change[0]] = change[1]; }); });
	});
	return visible;
}
function summary(shown) {
	return JSON.stringify([shown.layers.length, shown.steps.map(function (frames) {
		return [frames.length, frames.length ? frames[frames.length - 1][0] : 0, frames.length ? frames[0][1].length : 0];
	})]);
}
[0, 1, 2].forEach(function (slide) {
	t.run("slide " + (slide + 1), function () {
		var shown = show(slide);
		t.ok("it plays: " + summary(shown), shown.steps[0].length > 10);
		t.eq("without a tap", shown.steps.length, 1);
		t.eq("and all of it shows at the end", seen(shown).filter(function (one) { return !one; }).length, 0);
	});
});
t.run("the names of what moves", function () {
	var labels = JSON.parse(eoEngine.getAnimations()).map(function (one) { return one.label; });
	t.ok("there are some: " + labels.join(), labels.length > 5);
	t.eq("without long numbers", labels.filter(function (label) { return !label || /\d{6,}/.test(label); }).join(), "");
	t.eq("each its own", labels.filter(function (label, i) { return /\d$/.test(label) && labels.indexOf(label) !== i; }).join(), "");
});
t.done();
