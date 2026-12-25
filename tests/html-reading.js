// document: document-templates/new/en-US/new.docx
// HTML of other apps read into the nodes and styles that sdkjs pastes (html.js)
var SQUARE = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAQAAAACCAIAAADwyuo0AAAAEElEQVR4nGP4z8AARwzIHABvqgf5gNwAKAAAAABJRU5ErkJggg==";
function read(html, options) { return eoHtml.parse(html, options); }
function styleOf(node, name) { return node.ownerDocument.defaultView.getComputedStyle(node).getPropertyValue(name); }
// "p[one b[two]]"
function shape(node) {
	if (node.nodeType === 3)
		return node.nodeValue.replace(/\s+/g, " ");
	if (node.nodeType === 8)
		return "!";
	return node.nodeName.toLowerCase() + "[" + node.childNodes.map(shape).join(" ") + "]";
}
t.run("tags", function () {
	t.eq("nested", shape(read("<p>one <b>two</b></p>tail")), "body[p[one  b[two]] tail]");
	t.eq("a paragraph ends at the next block", shape(read("<p>one<p>two<div>three</div>")), "body[p[one] p[two] div[three]]");
	t.eq("items", shape(read("<ul><li>a<li>b<ul><li>c</ul></ul>")), "body[ul[li[a] li[b ul[li[c]]]]]");
	t.eq("wrong nesting", shape(read("<b>one<i>two</b>three</i>")), "body[b[one i[two]] three]");
	t.eq("blocks sdkjs doesn't know", shape(read("<section><blockquote>x</blockquote></section>")), "body[div[div[x]]]");
	t.eq("breaks", shape(read("a<br>b<br/>c")), "body[a br[] b br[] c]");
	t.eq("a page", shape(read("<!doctype html><html><head><title>no</title></head><body><!--StartFragment-->x<!--EndFragment--></body></html>")), "body[x]");
	t.eq("Office's conditions", shape(read("<p><![if !supportLists]>1.<![endif]>x</p>")), "body[p[! 1. ! x]]");
});
t.run("links", function () {
	var links = read("<p style='color:#112233'><a href='https://example.com/'>a</a><a name='x'>b</a><a href='#x' style='color:inherit;text-decoration:none'>c</a></p>").children[0].children;
	t.eq("look as in a browser", styleOf(links[0], "color") + " " + styleOf(links[0], "text-decoration"), "rgb(0, 0, 238) underline");
	t.eq("a place in the page isn't one", styleOf(links[1], "color") + " " + (styleOf(links[1], "text-decoration") || "none"), "rgb(17, 34, 51) none");
	t.eq("unless they say how", styleOf(links[2], "color") + " " + (styleOf(links[2], "text-decoration") || "none"), "rgb(17, 34, 51) none");
});
t.run("tables", function () {
	t.eq("rows get a body", shape(read("<table><tr><td>a<td>b<tr><td>c</table>")), "body[table[tbody[tr[td[a] td[b]] tr[td[c]]]]]");
	t.eq("spaces between rows", shape(read("<table> <tbody> <tr> <td>a</td> </tr> </tbody> </table>")), "body[table[tbody[tr[td[a]]]]]");
	t.eq("strays go before it", shape(read("<table>x<caption>Name</caption><tr><td>a</td></tr></table>")), "body[x p[Name] table[tbody[tr[td[a]]]]]");
	t.eq("a table in a cell", shape(read("<table><tr><td><table><tr><td>in</td></tr></table></td><td>out</td></tr></table>")),
		"body[table[tbody[tr[td[table[tbody[tr[td[in]]]]] td[out]]]]]");
	t.eq("a cell without a table", shape(read("<tr><td>a</td></tr>")), "body[a]");
	var cells = read("<table><colgroup><col width=100><col width=50 span=2></colgroup><tr><td colspan=2>a</td><td>b</td></tr></table>").getElementsByTagName("td");
	t.eq("columns' widths", cells[0].clientWidth + "," + cells[1].clientWidth, "150,50");
	var bordered = read("<table border=1 cellpadding=4><tr><td>a</td></tr></table>").getElementsByTagName("td")[0];
	t.eq("a border attribute", styleOf(bordered, "border-left-style") + " " + styleOf(bordered, "border-left-width"), "solid 1px");
	t.eq("padding", styleOf(bordered, "padding-top"), "4px");
});
t.run("text", function () {
	t.eq("entities", read("&lt;a&gt; &amp;&nbsp;&eacute;&#8364;&#x41;&#150;&unknown;").textContent, "<a> &\u00a0\u00e9\u20acA\u2013&unknown;");
	t.eq("an emoji", read("&#x1F600;").textContent, "\ud83d\ude00");
	t.eq("broken markup", read("a < b <b").textContent, "a < b <b");
	t.eq("inner text", read("a<br>b").innerText, "a\nb");
});
t.run("nothing runs or loads", function () {
	t.eq("scripts and frames", shape(read("a<script>document.write('x<b>')</scr" + "ipt><iframe src='https://a.b'>y</iframe><object><p>z</p></object>b")), "body[ab]");
	t.eq("drawings", shape(read("a<svg><g><text>t</text></g></svg>b")), "body[ab]");
	t.eq("a picture by address", shape(read("a<img src='https://a.b/c.png' width=10 height=10>b")), "body[ab]");
	t.eq("a local file", shape(read("<img src='file:///data/x.png'>")), "body[]");
	t.eq("an emoji's picture", shape(read("<img alt='\ud83d\ude00' src='https://a.b/c.png'>")), "body[\ud83d\ude00]");
	var links = read("<a href='javascript:alert(1)'>a</a><a href='/relative'>b</a><a href='https://a.b/?c=1&amp;d=2'>c</a><a name=x>d</a>").getElementsByTagName("a");
	t.eq("addresses", links.map(function (link) { return link.href; }).join("|"), "||https://a.b/?c=1&d=2|");
	t.eq("hidden text", shape(read("a<div style='display: none'>b<div>c</div></div>d")), "body[a d]".replace("a d", "ad"));
	t.eq("no handlers", read("<p onclick='x()'>a</p>").children[0].getAttribute("onclick"), null);
});
t.run("a picture as data", function () {
	var given = "";
	var options = { picture: function (url) { given = url; return "picture1.png"; } };
	var image = read("<img src='" + SQUARE + "'>", options).getElementsByTagName("img")[0];
	t.eq("its data", given, SQUARE);
	t.eq("its file", image.src, "picture1.png");
	t.eq("its own size", image.getAttribute("width") + "x" + image.getAttribute("height"), "4x2");
	image = read("<img style='width: 75pt' src='" + SQUARE + "'>", options).getElementsByTagName("img")[0];
	t.eq("scaled", image.getAttribute("width") + "x" + image.getAttribute("height"), "100x50");
});
t.run("styles", function () {
	var body = read("<div style='color: #ff0000; font-size: 20px'><p style='font-size: 1.5em'>a <b>b</b></p><span style='color:hsl(120, 100%, 25%)'>c</span></div>");
	var bold = body.getElementsByTagName("b")[0];
	t.eq("inherited color", styleOf(bold, "color"), "rgb(255, 0, 0)");
	t.eq("inherited size", styleOf(bold, "font-size"), "30px");
	t.eq("bold", styleOf(bold, "font-weight"), "bold");
	t.eq("hsl", styleOf(body.getElementsByTagName("span")[0], "color"), "rgb(0, 128, 0)");
	t.eq("none by itself", styleOf(read("<p>a</p>").children[0], "font-size"), null);
	var span = read("<span style=\"font: italic bold 12pt/1.5 'Open Sans', sans-serif; text-decoration-line: underline; background: yellow url(x.png)\">a</span>").children[0];
	t.eq("a font", [styleOf(span, "font-family"), styleOf(span, "font-size"), styleOf(span, "font-weight"), styleOf(span, "font-style"), styleOf(span, "line-height")].join(), "Open Sans,16px,bold,italic,1.5");
	t.eq("a line", styleOf(span, "text-decoration"), "underline");
	t.eq("a background", styleOf(span, "background-color"), "rgb(255, 255, 0)");
	t.eq("no family", styleOf(read("<span style='font-family: sans-serif'>a</span>").children[0], "font-family"), null);
	t.eq("a wrapper of Google Docs", styleOf(read("<b style='font-weight:normal'>a</b>").children[0], "font-weight"), "normal");
	t.eq("the paper's color", styleOf(read("<p style='background-color: rgb(255, 255, 255)'>a</p>").children[0], "background-color"), null);
	t.eq("margins of its own", read("<p style='margin: 1em 0 12pt'>a</p>").children[0].style.getPropertyValue("margin-bottom"), "16px");
	t.eq("the editor's font", styleOf(read("<p>a</p>", { defaults: true }).children[0], "font-family"), "onlyofficeDefaultFont");
	t.eq("headings", styleOf(read("<h1>a</h1>", { headings: true }).children[0], "font-size"), "32px");
});
t.run("style sheets", function () {
	var body = read("<style><!-- @font-face { font-family: X; } td, .cell { color: blue } td.xl65 { font-weight: 700 } @media print { td { color: red } } table .deep { font-style: italic } #one { text-align: right } --></style>" +
		"<table><tr><td class='xl65 deep' id=one>a</td></tr></table><p class=cell>b</p>");
	var cell = body.getElementsByTagName("td")[0];
	t.eq("a cell", [styleOf(cell, "color"), styleOf(cell, "font-weight"), styleOf(cell, "font-style"), styleOf(cell, "text-align")].join(" "), "rgb(0, 0, 255) 700 italic right");
	t.eq("a class", styleOf(body.getElementsByTagName("p")[0], "color"), "rgb(0, 0, 255)");
	t.eq("whose it is", read("<meta name=ProgId content=Excel.Sheet><p>a</p>").source, "Excel");
});
t.run("equations and nodes that move", function () {
	t.eq("MathML", read("<math><mi>x</mi><mo>&lt;</mo></math>").children[0].outerHTML, "<math><mi>x</mi><mo>&lt;</mo></math>");
	var list = read("<ul><li>a</li><li>b</li></ul>").children[0];
	list.insertBefore(list.childNodes[1], list.childNodes[0]);
	t.eq("moved", shape(list), "ul[li[b] li[a]]");
	t.eq("its neighbour", list.childNodes[0].nextSibling.textContent, "a");
	list.removeChild(list.childNodes[0]);
	t.eq("removed", shape(list), "ul[li[a]]");
});
t.run("much of it", function () {
	var deep = new Array(5000).join("<div>") + "x";
	t.eq("deep", read(deep).textContent, "x");
	var rows = new Array(2001).join("<tr><td>a</td><td>b</td></tr>");
	t.eq("long", read("<table>" + rows + "</table>").getElementsByTagName("td").length, 4000);
});
t.done();
