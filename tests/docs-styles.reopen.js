// The styles docs-styles.js changed
t.eq("a heading", t.state()["format"]["FontSize"], 33);
t.eq("its style", JSON.parse(eoEngine.getStyleFormat("Heading 1"))["size"], 33);
t.eq("the new one", JSON.parse(eoEngine.getStyleFormat("Test style"))["size"], 19);
t.done();
