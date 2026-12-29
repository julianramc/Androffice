// What the tools left in the saved workbook
var states = JSON.parse(eoEngine.getToolStates());
t.eq("protected", states["protected"], true);
t.eq("printed in the middle, with lines", [states.printCentered, states.printGridlines].join(), "true,true");
t.ok("the name", JSON.parse(eoEngine.getNames()).some(function (each) { return each.name === "Amounts"; }));
t.done();
