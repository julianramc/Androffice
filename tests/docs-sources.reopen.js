// Citations and their sources in the saved document
t.run("saved", function () {
	t.eq("citations", eoEngine.getCitations(), '[{"tag":"Src0","pages":""},{"tag":"Src1","pages":"7"}]');
	t.ok("sources: " + eoEngine.getSources(), eoEngine.getSources().indexOf("Coffee &amp; milk") > 0);
	eoEngine.runTool("renewReferences", ["(Paz, 2022)", "(Gil, 2020)"], [[{ "text": "Gil." }], [{ "text": "Paz." }]], "");
	var lines = documentText().split("\n").map(function (line) { return line.trim(); }).filter(function (line) { return line; });
	t.eq("renewed", lines.join("|"), "Coffee grows in the mountains (Paz, 2022) and it is good (Gil, 2020).|References|Gil.|Paz.");
});
t.done();
