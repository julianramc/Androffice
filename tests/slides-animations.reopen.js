// The animations slides-animations.js saved
var all = JSON.parse(eoEngine.getAnimations());
t.eq("in order", all.map(function (one) { return one.kind + one.preset + one.start; }).join(), "entrance10click,entrance2after,emphasis8click,exit1click");
t.eq("the start and three clicks", JSON.parse(eoEngine.slideShow(0)).steps.length, 4);
t.done();
