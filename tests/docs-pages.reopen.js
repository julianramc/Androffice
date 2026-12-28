// The pages' color, borders and watermark are in the file, as the bookmark and its link
var look = JSON.parse(eoEngine.getPageLook());
t.eq("the color", look.color, "FFF2CC");
t.ok("the borders: " + JSON.stringify(look.border), look.border && look.border.color === "000000" && look.border.size === 3 && look.border["double"]);
t.ok("the watermark: " + JSON.stringify(look.watermark), look.watermark && look.watermark.text === "FINAL" && look.watermark.diagonal);
t.eq("the bookmark", eoEngine.getBookmarks(), JSON.stringify(["My_place"]));
t.done();
