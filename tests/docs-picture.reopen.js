// The part of the picture that shows is in the file docs-picture.js saved
click(0, 30, 30);
var part = JSON.parse(eoEngine.getCrop());
t.eq("the part", [part.left, part.top, part.right, part.bottom].join(), "0.25,0,0.75,0.5");
t.eq("the bookmarks", JSON.parse(eoEngine.getBookmarks()).sort().join(), "Picture,Place");
t.done();
