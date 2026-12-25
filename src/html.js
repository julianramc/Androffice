// Text with format from other apps, and for them.
//
// Other apps hand formatted text over as HTML. sdkjs pastes it from the page a browser made of it
// (_pasteFromHtml reads nodes and computed styles); the engine has no browser, so this file has as
// much of one as that takes: a parser (eoHtml.parse) that makes such nodes, and the styles they
// compute from tags, attributes, style sheets and style attributes. Nothing is ever loaded: scripts,
// frames, objects and pictures by address are left out; pictures come only as data.
//
// It runs before engine.js, whose copy and paste use it (as pdf.js' and the spreadsheets').
window["eoHtml"] = (function () {
	var ELEMENT = 1, TEXT = 3, COMMENT = 8;
	// sdkjs compares node types with the browser's constants
	if (typeof window["Node"] === "undefined")
		window["Node"] = { "ELEMENT_NODE": ELEMENT, "TEXT_NODE": TEXT, "COMMENT_NODE": COMMENT };

	// More than this is no text someone copied by hand; the deepest nesting that is read
	var MAX_LENGTH = 8 * 1024 * 1024, MAX_DEPTH = 120;

	function set(names) {
		var result = Object.create(null);
		names.split(" ").forEach(function (name) { result[name] = true; });
		return result;
	}

	// Left out with what they hold
	var DROPPED = set("script iframe frame frameset object embed applet template svg canvas video audio noscript noembed noframes " +
		"title select textarea button map head-end xml");
	// Whose contents aren't markup
	var RAW = set("script style title textarea noscript noembed noframes iframe xmp");
	var VOID = set("area base basefont bgsound br col embed frame hr img input keygen link meta param source track wbr");
	// The blocks sdkjs doesn't know as such become divs
	var BLOCKS = set("address article aside blockquote body center dd details dir div dl dt fieldset figcaption figure footer form " +
		"h1 h2 h3 h4 h5 h6 header hgroup hr legend li main menu nav ol p pre section summary table ul");
	var AS_DIV = set("address article aside blockquote details dl fieldset figcaption figure footer form header hgroup legend main " +
		"nav pre section summary xmp");
	var TABLE_PARTS = set("table tbody thead tfoot tr td th caption colgroup col");

	var ENTITIES = {
		"amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'", "nbsp": "\u00a0", "shy": "\u00ad",
		"ensp": "\u2002", "emsp": "\u2003", "thinsp": "\u2009", "zwnj": "\u200c", "zwj": "\u200d", "lrm": "\u200e", "rlm": "\u200f",
		"ndash": "\u2013", "mdash": "\u2014", "lsquo": "\u2018", "rsquo": "\u2019", "sbquo": "\u201a", "ldquo": "\u201c",
		"rdquo": "\u201d", "bdquo": "\u201e", "dagger": "\u2020", "Dagger": "\u2021", "bull": "\u2022", "hellip": "\u2026",
		"permil": "\u2030", "prime": "\u2032", "Prime": "\u2033", "lsaquo": "\u2039", "rsaquo": "\u203a", "euro": "\u20ac",
		"trade": "\u2122", "larr": "\u2190", "uarr": "\u2191", "rarr": "\u2192", "darr": "\u2193", "harr": "\u2194",
		"rArr": "\u21d2", "hArr": "\u21d4", "forall": "\u2200", "part": "\u2202", "exist": "\u2203", "empty": "\u2205",
		"nabla": "\u2207", "isin": "\u2208", "notin": "\u2209", "ni": "\u220b", "prod": "\u220f", "sum": "\u2211", "minus": "\u2212",
		"radic": "\u221a", "infin": "\u221e", "ang": "\u2220", "and": "\u2227", "or": "\u2228", "cap": "\u2229", "cup": "\u222a",
		"int": "\u222b", "there4": "\u2234", "sim": "\u223c", "cong": "\u2245", "asymp": "\u2248", "ne": "\u2260", "equiv": "\u2261",
		"le": "\u2264", "ge": "\u2265", "sub": "\u2282", "sup": "\u2283", "perp": "\u22a5", "sdot": "\u22c5",
		"OElig": "\u0152", "oelig": "\u0153", "Scaron": "\u0160", "scaron": "\u0161", "Yuml": "\u0178", "fnof": "\u0192"
	};
	// Latin-1 from 161 on, and the Greek letters, in order
	("iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn sup2 sup3 acute micro para middot " +
		"cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc " +
		"Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute " +
		"THORN szlig agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml eth " +
		"ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml").split(" ")
		.forEach(function (name, i) { ENTITIES[name] = String.fromCharCode(161 + i); });
	("Alpha Beta Gamma Delta Epsilon Zeta Eta Theta Iota Kappa Lambda Mu Nu Xi Omicron Pi Rho - Sigma Tau Upsilon Phi Chi Psi " +
		"Omega").split(" ").forEach(function (name, i) {
			ENTITIES[name] = String.fromCharCode(0x391 + i);
			ENTITIES[name.toLowerCase()] = String.fromCharCode(0x3b1 + i);
		});
	ENTITIES["sigmaf"] = "\u03c2";

	// What windows-1252 has where Unicode has control characters: written so by old programs
	var WINDOWS_1252 = "\u20ac\u0081\u201a\u0192\u201e\u2026\u2020\u2021\u02c6\u2030\u0160\u2039\u0152\u008d\u017d\u008f\u0090\u2018" +
		"\u2019\u201c\u201d\u2022\u2013\u2014\u02dc\u2122\u0161\u203a\u0153\u009d\u017e\u0178";

	function decode(text) {
		if (text.indexOf("&") < 0)
			return text;
		return text.replace(/&(?:#(\d{1,7})|#[xX]([0-9a-fA-F]{1,6})|([A-Za-z][A-Za-z0-9]{1,8}));?/g, function (whole, decimal, hex, name) {
			if (name)
				return Object.prototype.hasOwnProperty.call(ENTITIES, name) ? ENTITIES[name] : whole;
			var code = decimal ? parseInt(decimal, 10) : parseInt(hex, 16);
			if (code >= 0x80 && code < 0xa0)
				return WINDOWS_1252.charAt(code - 0x80);
			if (!code || code > 0x10ffff || (code >= 0xd800 && code < 0xe000))
				return "\ufffd";
			return String.fromCodePoint(code);
		});
	}
	function encode(text) {
		return text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
	}

	// ---------------------------------------------------------------------------------
	// Styles

	var INHERITED = set("color font-family font-size font-style font-weight letter-spacing line-height text-align text-indent " +
		"white-space list-style-type");
	var SIDES = ["top", "right", "bottom", "left"];
	// The properties sdkjs reads from a node's own style (node.style), also by their script names
	var OWN = ("background-color border-left-width border-right-width border-top-width border-bottom-width color display font-family " +
		"font-size font-weight height line-height margin-bottom margin-left margin-right margin-top padding page-break-before " +
		"text-align text-decoration vertical-align width").split(" ");
	var DEFAULT_SIZE = 16;
	var SIZES = {
		"xx-small": 9, "x-small": 10, "small": 13, "medium": 16, "large": 18, "x-large": 24, "xx-large": 32, "xxx-large": 48
	};
	// <font size="1"> to "7"
	var FONT_SIZES = ["", "10px", "13px", "16px", "18px", "24px", "32px", "48px"];
	var BORDER_WIDTHS = { "thin": "1px", "medium": "3px", "thick": "5px" };
	var BORDER_STYLES = set("none hidden dotted dashed solid double groove ridge inset outset");
	// Families that name no font: the text takes the document's
	var NO_FAMILY = set("serif sans-serif system-ui ui-sans-serif ui-serif ui-rounded -apple-system blinkmacsystemfont inherit initial unset " +
		"revert default");
	var COLORS = {
		"black": "000000", "silver": "c0c0c0", "gray": "808080", "grey": "808080", "white": "ffffff", "maroon": "800000", "red": "ff0000",
		"purple": "800080", "fuchsia": "ff00ff", "magenta": "ff00ff", "green": "008000", "lime": "00ff00", "olive": "808000",
		"yellow": "ffff00", "navy": "000080", "blue": "0000ff", "teal": "008080", "aqua": "00ffff", "cyan": "00ffff", "orange": "ffa500",
		"brown": "a52a2a", "pink": "ffc0cb", "gold": "ffd700", "violet": "ee82ee", "indigo": "4b0082", "crimson": "dc143c",
		"coral": "ff7f50", "salmon": "fa8072", "tomato": "ff6347", "khaki": "f0e68c", "beige": "f5f5dc", "ivory": "fffff0",
		"lavender": "e6e6fa", "orchid": "da70d6", "plum": "dda0dd", "tan": "d2b48c", "chocolate": "d2691e", "sienna": "a0522d",
		"turquoise": "40e0d0", "darkblue": "00008b", "darkcyan": "008b8b", "darkgray": "a9a9a9", "darkgrey": "a9a9a9",
		"darkgreen": "006400", "darkmagenta": "8b008b", "darkorange": "ff8c00", "darkred": "8b0000", "darkviolet": "9400d3",
		"darkslategray": "2f4f4f", "dimgray": "696969", "dimgrey": "696969", "lightblue": "add8e6", "lightcyan": "e0ffff",
		"lightgray": "d3d3d3", "lightgrey": "d3d3d3", "lightgreen": "90ee90", "lightpink": "ffb6c1", "lightyellow": "ffffe0",
		"royalblue": "4169e1", "steelblue": "4682b4", "skyblue": "87ceeb", "dodgerblue": "1e90ff", "midnightblue": "191970",
		"slategray": "708090", "forestgreen": "228b22", "seagreen": "2e8b57", "limegreen": "32cd32", "olivedrab": "6b8e23",
		"firebrick": "b22222", "hotpink": "ff69b4", "deeppink": "ff1493", "gainsboro": "dcdcdc", "whitesmoke": "f5f5f5",
		"snow": "fffafa", "linen": "faf0e6", "wheat": "f5deb3", "aliceblue": "f0f8ff", "rebeccapurple": "663399"
	};

	function rgb(r, g, b) {
		function byte(value) { return Math.max(0, Math.min(255, Math.round(value))); }
		return "rgb(" + byte(r) + ", " + byte(g) + ", " + byte(b) + ")";
	}
	// A color as sdkjs reads it, "transparent", or "" for none it can (as "windowtext")
	function color(value) {
		value = value.trim().toLowerCase();
		if (value === "transparent")
			return value;
		var hex = Object.prototype.hasOwnProperty.call(COLORS, value) ? COLORS[value]
			: /^#(?:[0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})$/.test(value) ? value.substring(1) : "";
		if (hex.length === 3 || hex.length === 4)
			hex = hex.replace(/./g, "$&$&");
		if (hex) {
			if (hex.length === 8 && hex.substring(6) === "00")
				return "transparent";
			return rgb(parseInt(hex.substring(0, 2), 16), parseInt(hex.substring(2, 4), 16), parseInt(hex.substring(4, 6), 16));
		}
		var call = /^(rgb|hsl)a?\(([^()]*)\)$/.exec(value);
		if (!call)
			return "";
		var parts = call[2].split(/[\s,\/]+/).filter(function (part) { return part; });
		if (parts.length < 3)
			return "";
		var numbers = parts.map(function (part, i) {
			var number = parseFloat(part);
			return part.indexOf("%") < 0 ? number : call[1] === "rgb" && i < 3 ? number * 2.55 : number / 100;
		});
		if (numbers.some(isNaN))
			return "";
		if (numbers.length > 3 && numbers[3] === 0)
			return "transparent";
		if (call[1] === "rgb")
			return rgb(numbers[0], numbers[1], numbers[2]);
		var h = ((numbers[0] % 360) + 360) % 360, s = Math.min(1, numbers[1]), l = Math.min(1, numbers[2]);
		function channel(n) {
			var k = (n + h / 30) % 12;
			return 255 * (l - s * Math.min(l, 1 - l) * Math.max(-1, Math.min(k - 3, 9 - k, 1)));
		}
		return rgb(channel(0), channel(8), channel(4));
	}

	// A length in px ("12px"), with em of the text's size; "" for what is none ("auto", percentages, calc())
	var UNITS = { "px": 1, "pt": 96 / 72, "pc": 16, "in": 96, "cm": 96 / 2.54, "mm": 96 / 25.4, "q": 96 / 101.6, "rem": DEFAULT_SIZE };
	function length(value, size) {
		var match = /^([+-]?(?:\d+\.?\d*|\.\d+))(px|pt|pc|in|cm|mm|q|rem|em|ex|ch)?$/i.exec(value.trim());
		if (!match)
			return "";
		var number = parseFloat(match[1]), unit = (match[2] || "").toLowerCase();
		if (!unit)
			return number === 0 ? "0px" : "";
		var factor = unit === "em" ? size : unit === "ex" || unit === "ch" ? size / 2 : UNITS[unit];
		return Math.round(number * factor * 1000) / 1000 + "px";
	}

	// The values of a shorthand, not splitting "rgb(0, 0, 0)" or quoted names
	function words(value) {
		return value.match(/(?:[^\s("']+|\([^)]*\)|"[^"]*"|'[^']*')+/g) || [];
	}
	function expandSides(result, name, value, suffix) {
		var parts = words(value);
		if (!parts.length || parts.length > 4)
			return;
		var sides = [parts[0], parts[1] || parts[0], parts[2] || parts[0], parts[3] || parts[1] || parts[0]];
		SIDES.forEach(function (side, i) { result[name + "-" + side + suffix] = sides[i]; });
	}
	function expandBorder(result, sides, value) {
		var width = "", style = "none", tint = "";
		words(value).forEach(function (part) {
			var lower = part.toLowerCase();
			if (BORDER_STYLES[lower])
				style = lower;
			else if (BORDER_WIDTHS[lower] || /^[+.\d]/.test(lower))
				width = lower;
			else if (lower !== "initial" && lower !== "inherit" && lower !== "unset")
				tint = part;
		});
		sides.forEach(function (side) {
			result["border-" + side + "-width"] = width || "medium";
			result["border-" + side + "-style"] = style;
			result["border-" + side + "-color"] = tint;
		});
	}
	function expandFont(result, value) {
		var match = /^(.*?)((?:\d+\.?\d*|\.\d+)(?:px|pt|em|rem|%|pc|in|cm|mm)|xx-small|x-small|smaller|small|medium|larger|large|x-large|xx-large)(?:\s*\/\s*([^\s]+))?\s+(.+)$/i.exec(value);
		if (!match)
			return;
		result["font-style"] = /\b(italic|oblique)\b/i.test(match[1]) ? "italic" : "normal";
		var weight = /\b(bold|bolder|lighter|[1-9]00)\b/i.exec(match[1]);
		result["font-weight"] = weight ? weight[1] : "normal";
		result["font-size"] = match[2];
		if (match[3])
			result["line-height"] = match[3];
		result["font-family"] = match[4];
	}

	// The declarations of a style attribute or rule by their long names, in order
	function declarations(text) {
		var result = Object.create(null);
		// Not split at the ";" of data addresses and quoted names
		(text.replace(/\/\*[\s\S]*?\*\//g, "").match(/(?:[^;("']+|\([^)]*\)|"[^"]*"|'[^']*'|["'(])+/g) || []).forEach(function (declaration) {
			var colon = declaration.indexOf(":");
			if (colon < 1)
				return;
			var name = declaration.substring(0, colon).trim().toLowerCase();
			var value = declaration.substring(colon + 1).replace(/!\s*important\s*$/i, "").trim();
			if (!value || !/^-?[a-z][a-z-]*$/.test(name))
				return;
			var side = /^border-(top|right|bottom|left)$/.exec(name);
			if (name === "border")
				expandBorder(result, SIDES, value);
			else if (side)
				expandBorder(result, [side[1]], value);
			else if (name === "border-width" || name === "border-style" || name === "border-color")
				expandSides(result, "border", value, name.substring(6));
			else if (name === "margin")
				expandSides(result, "margin", value, "");
			else if (name === "padding") {
				expandSides(result, "padding", value, "");
				result["padding"] = value;
			} else if (name === "background") {
				var tint = "";
				words(value).forEach(function (part) { tint = tint || color(part); });
				result["background-color"] = tint || "transparent";
			} else if (name === "font")
				expandFont(result, value);
			else if (name === "text-decoration-line")
				result["text-decoration"] = value;
			else
				result[name] = value;
		});
		return result;
	}

	// The rules of a style sheet that name tags, classes and ids, also within others ("table .x td")
	function parseSheet(text, rules) {
		text = text.replace(/<!--|-->/g, "").replace(/\/\*[\s\S]*?\*\//g, "");
		// "@media screen {...}" and the like are left out with what they hold
		var plain = "", depth = 0, skipped = -1, start = 0;
		for (var i = 0; i < text.length; i++) {
			var c = text.charAt(i);
			if (c === "@" && skipped < 0) {
				plain += text.substring(start, i);
				skipped = depth;
			} else if (c === "{") {
				depth++;
			} else if (c === "}") {
				depth = Math.max(0, depth - 1);
				if (skipped >= 0 && depth <= skipped) {
					skipped = -1;
					start = i + 1;
				}
			} else if (c === ";" && skipped >= 0 && depth === skipped) {
				skipped = -1;
				start = i + 1;
			}
		}
		if (skipped < 0)
			plain += text.substring(start);
		var rule = /([^{}]+)\{([^{}]*)\}/g, match;
		while ((match = rule.exec(plain)) && rules.length < 5000) {
			var style = declarations(match[2]);
			match[1].split(",").forEach(function (selector) {
				var steps = selector.trim().split(/\s+/).map(function (step) {
					var parts = /^(\*|[a-z][a-z0-9:\\-]*)?((?:[.#][\w-]+)*)$/i.exec(step);
					if (!parts || !step)
						return null;
					return {
						tag: parts[1] && parts[1] !== "*" ? parts[1].replace(/\\/g, "").toLowerCase() : "",
						marks: parts[2].match(/[.#][\w-]+/g) || []
					};
				});
				if (!steps.length || steps.indexOf(null) >= 0)
					return;
				var weight = 0;
				steps.forEach(function (step) {
					weight += step.tag ? 1 : 0;
					step.marks.forEach(function (mark) { weight += mark.charAt(0) === "#" ? 10000 : 100; });
				});
				rules.push({ steps: steps, weight: weight, order: rules.length, style: style });
			});
		}
	}
	function matchesStep(node, step) {
		if (step.tag && step.tag !== node.tag)
			return false;
		return step.marks.every(function (mark) {
			var name = mark.substring(1);
			return mark.charAt(0) === "#" ? node.getAttribute("id") === name
				: (" " + node.className + " ").indexOf(" " + name + " ") >= 0;
		});
	}
	function matches(node, steps) {
		var i = steps.length - 1;
		if (!matchesStep(node, steps[i]))
			return false;
		for (i--, node = node.parentNode; i >= 0 && node; node = node.parentNode) {
			if (matchesStep(node, steps[i]))
				i--;
		}
		return i < 0;
	}

	// What browsers give tags by themselves. Headings only where the document has no styles for them.
	function tagStyle(node, page) {
		var style = Object.create(null);
		switch (node.tag) {
			case "b": case "strong": style["font-weight"] = "bold"; break;
			case "i": case "em": case "cite": case "dfn": case "var": case "address": style["font-style"] = "italic"; break;
			case "u": case "ins": style["text-decoration"] = "underline"; break;
			case "s": case "strike": case "del": style["text-decoration"] = "line-through"; break;
			case "sub": style["vertical-align"] = "sub"; break;
			case "sup": style["vertical-align"] = "super"; break;
			case "small": style["font-size"] = "smaller"; break;
			case "big": style["font-size"] = "larger"; break;
			case "mark": style["background-color"] = "yellow"; break;
			case "a":
				if (node.getAttribute("href")) {
					style["color"] = "rgb(0, 0, 238)";
					style["text-decoration"] = "underline";
				}
				break;
			case "th": style["font-weight"] = "bold"; style["text-align"] = "center"; style["vertical-align"] = "middle"; break;
			case "td": style["vertical-align"] = "middle"; break;
			case "center": style["text-align"] = "center"; break;
			case "code": case "kbd": case "samp": case "tt": style["font-family"] = "monospace"; break;
			case "pre": case "xmp": style["font-family"] = "monospace"; style["white-space"] = "pre"; break;
			case "blockquote": case "dd": style["margin-left"] = "40px"; break;
			case "h1": case "h2": case "h3": case "h4": case "h5": case "h6":
				if (page.headings) {
					style["font-weight"] = "bold";
					style["font-size"] = { "h1": "2em", "h2": "1.5em", "h3": "1.17em", "h4": "1em", "h5": "0.83em", "h6": "0.67em" }[node.tag];
				}
				break;
		}
		return style;
	}
	function pixels(value) {
		var match = /^\s*(\d+(?:\.\d+)?)\s*(%?)/.exec(value || "");
		return match ? match[1] + (match[2] || "px") : "";
	}
	// Attributes from before there were styles
	function attributeStyle(node) {
		var style = Object.create(null);
		function put(name, value) {
			if (value)
				style[name] = value;
		}
		var table = node.tag === "table", cell = node.tag === "td" || node.tag === "th";
		if (table || cell || node.tag === "img" || node.tag === "tr" || node.tag === "col") {
			put("width", pixels(node.getAttribute("width")));
			put("height", pixels(node.getAttribute("height")));
			put("background-color", node.getAttribute("bgcolor"));
		}
		if (cell || node.tag === "tr")
			put("vertical-align", node.getAttribute("valign"));
		if (!table && node.tag !== "img")
			put("text-align", node.getAttribute("align"));
		if (cell && node.getAttribute("nowrap") !== null)
			style["white-space"] = "nowrap";
		if (node.tag === "font") {
			put("color", node.getAttribute("color"));
			put("font-family", node.getAttribute("face"));
			var size = node.getAttribute("size");
			if (size) {
				var number = parseInt(size, 10);
				if (/^\s*[+-]/.test(size))
					number += 3;
				put("font-size", FONT_SIZES[Math.max(1, Math.min(7, number))]);
			}
		}
		var holder = node;
		while (cell && holder && holder.tag !== "table")
			holder = holder.parentNode;
		if ((table || cell) && holder) {
			var border = holder.getAttribute("border");
			if (border !== null && border !== "0")
				expandBorder(style, SIDES, (table && parseInt(border, 10) || 1) + "px solid");
			if (cell)
				expandSides(style, "padding", pixels(holder.getAttribute("cellpadding")), "");
		}
		return style;
	}

	function keyword(value) {
		return /^(inherit|initial|unset|revert|revert-layer|normal|auto|currentcolor)$/i.test(value);
	}
	// What a node looks like, by property; the values in the forms sdkjs reads
	function compute(node, page) {
		var result = Object.create(null);
		var parent = node.parentNode ? styleOf(node.parentNode, page) : Object.create(null);
		var name;
		for (name in INHERITED) {
			if (parent[name])
				result[name] = parent[name];
		}
		var given = Object.create(null);
		function put(style) {
			for (var key in style)
				given[key] = style[key];
		}
		put(tagStyle(node, page));
		put(attributeStyle(node));
		page.rules.filter(function (rule) { return matches(node, rule.steps); })
			.sort(function (a, b) { return a.weight - b.weight || a.order - b.order; })
			.forEach(function (rule) { put(rule.style); });
		put(node.declared);

		// Its size first: em is of it, its own percentages are of its parent's
		var parentSize = parseFloat(parent["font-size"]) || DEFAULT_SIZE;
		var size = parentSize;
		if (given["font-size"]) {
			var asked = given["font-size"].toLowerCase(), own = "";
			if (asked === "smaller")
				own = parentSize / 1.2 + "px";
			else if (asked === "larger")
				own = parentSize * 1.2 + "px";
			else if (/^[\d.]+%$/.test(asked))
				own = parentSize * parseFloat(asked) / 100 + "px";
			else
				own = Object.prototype.hasOwnProperty.call(SIZES, asked) ? SIZES[asked] + "px" : length(asked, parentSize);
			if (parseFloat(own) > 0) {
				size = parseFloat(own);
				result["font-size"] = Math.round(size * 1000) / 1000 + "px";
			} else if (asked === "initial")
				delete result["font-size"];
		}

		for (name in given) {
			var value = given[name];
			var lower = value.toLowerCase();
			if (name === "font-size")
				continue;
			if (lower === "inherit") {
				if (parent[name])
					result[name] = parent[name];
				continue;
			}
			switch (name) {
				case "color":
				case "background-color":
					var tint = color(value);
					if (tint && tint !== "transparent")
						result[name] = tint;
					else if (name === "color" && (keyword(value) || /^(windowtext|canvastext|text)$/.test(lower)))
						delete result[name];
					else
						result[name] = tint;
					break;
				case "font-family":
					var family = lower === "monospace" ? "Courier New" : "";
					words(value.replace(/,/g, " , ")).join(" ").split(" , ").some(function (one) {
						one = one.trim().replace(/^["']|["']$/g, "").trim();
						if (one && !NO_FAMILY[one.toLowerCase()] && !/^(var|env)\(/i.test(one))
							family = one.toLowerCase() === "monospace" ? "Courier New" : one;
						return family;
					});
					if (family)
						result[name] = family;
					break;
				case "font-weight":
					result[name] = lower === "bolder" ? "bold" : lower === "lighter" || keyword(value) ? "normal" : lower;
					break;
				case "font-style":
					result[name] = lower.indexOf("oblique") === 0 ? "italic" : lower;
					break;
				case "line-height":
					// A plain number and a percentage are of the text, as sdkjs reads them
					if (/^[\d.]+%?$/.test(value))
						result[name] = value;
					else if (keyword(value))
						delete result[name];
					else if (length(value, size))
						result[name] = length(value, size);
					break;
				case "text-align":
				case "vertical-align":
				case "white-space":
				case "text-decoration":
				case "display":
				case "list-style-type":
					result[name] = lower;
					break;
				case "letter-spacing":
				case "text-indent":
					if (keyword(value))
						delete result[name];
					else if (length(value, size))
						result[name] = length(value, size);
					break;
				case "width":
				case "height":
					result[name] = length(value, size);
					// Of the page's width
					if (name === "width" && /^[\d.]+%$/.test(value))
						result["share"] = parseFloat(value) / 100;
					break;
				default:
					if (/^border-\w+-color$/.test(name))
						result[name] = color(value);
					else if (/^border-\w+-style$/.test(name))
						result[name] = lower === "hidden" ? "none" : lower;
					else if (/^border-\w+-width$/.test(name))
						result[name] = length(BORDER_WIDTHS[lower] || lower, size);
					else if (/^(margin|padding)(-\w+)?$/.test(name) && length(value, size))
						result[name] = length(value, size);
			}
		}
		// The paper's own color says nothing; around it, it would hide the page's
		if (result["background-color"] === "rgb(255, 255, 255)" && node.tag !== "td" && node.tag !== "th")
			delete result["background-color"];
		// sdkjs looks at a table's borders whether it has any or not
		if (node.tag === "table" || node.tag === "tbody" || node.tag === "td" || node.tag === "th") {
			SIDES.forEach(function (side) {
				if (!result["border-" + side + "-style"])
					result["border-" + side + "-style"] = "none";
			});
		}
		return result;
	}
	function styleOf(node, page) {
		if (!node.computed)
			node.computed = compute(node, page);
		return node.computed;
	}

	// ---------------------------------------------------------------------------------
	// Nodes, with what sdkjs asks of them

	function Page(options) {
		this.rules = [];
		this.headings = !!(options && options.headings);
		var page = this;
		this["defaultView"] = {
			"getComputedStyle": function (node) {
				var style = node.nodeType === ELEMENT ? styleOf(node, page) : Object.create(null);
				return {
					"getPropertyValue": function (name) {
						var value = style[name];
						// Slides, sheets and PDFs have no style of their own for text without one: the editor's default
						if (!value && page.defaults && node.nodeType === ELEMENT) {
							if (name === "font-family")
								return "onlyofficeDefaultFont";
							if (name === "font-size")
								return "0px";
						}
						return value === undefined || value === "" ? null : value;
					}
				};
			}
		};
	}

	function link(node) {
		var siblings = node.childNodes;
		for (var i = 0; i < siblings.length; i++) {
			var child = siblings[i];
			child.parentNode = node;
			child.parentElement = node;
			child.previousSibling = siblings[i - 1] || null;
			child.nextSibling = siblings[i + 1] || null;
			child.previousElementSibling = child.nextElementSibling = null;
		}
		var elements = siblings.filter(function (child) { return child.nodeType === ELEMENT; });
		elements.forEach(function (child, i) {
			child.previousElementSibling = elements[i - 1] || null;
			child.nextElementSibling = elements[i + 1] || null;
		});
		node.children = elements;
		node.firstChild = siblings[0] || null;
		node.lastChild = siblings[siblings.length - 1] || null;
	}

	function CharacterNode(page, type, value) {
		this["ownerDocument"] = page;
		this["nodeType"] = type;
		this["nodeName"] = type === TEXT ? "#text" : "#comment";
		this["nodeValue"] = this["data"] = value;
		this["textContent"] = type === TEXT ? value : "";
		this["innerText"] = this["textContent"];
		this["childNodes"] = [];
		this["children"] = [];
		this["parentNode"] = this["parentElement"] = null;
	}

	function camel(name) {
		return name.replace(/-(\w)/g, function (whole, letter) { return letter.toUpperCase(); });
	}

	function Element(page, tag, attributes) {
		this["ownerDocument"] = page;
		// Its own tag, for the styles; sdkjs sees the ones it knows
		this.tag = tag;
		this["nodeType"] = ELEMENT;
		this["nodeName"] = this["tagName"] = (AS_DIV[tag] ? "div" : tag === "tfoot" ? "tbody" : tag === "menu" || tag === "dir" ? "ul" : tag).toUpperCase();
		this["nodeValue"] = null;
		this["childNodes"] = [];
		this["children"] = [];
		this["parentNode"] = this["parentElement"] = null;
		this.values = attributes;
		this["className"] = attributes["class"] || "";
		this["id"] = attributes["id"] || "";
		this["name"] = attributes["name"] || "";
		this["align"] = attributes["align"] || "";
		this["width"] = attributes["width"] || "";
		this["height"] = attributes["height"] || "";
		this["bgColor"] = attributes["bgcolor"] || "";
		this["title"] = attributes["title"] || "";
		this["noWrap"] = "nowrap" in attributes;
		if (tag === "img")
			this["src"] = attributes["src"];
		this.declared = declarations(attributes["style"] || "");
		var href = tag === "a" ? attributes["href"] : undefined;
		this["href"] = href ? href : null;
		this["hash"] = href && href.indexOf("#") >= 0 ? href.substring(href.indexOf("#")) : "";
	}
	Element.prototype = {
		"getAttribute": function (name) {
			var value = this.values[String(name).toLowerCase()];
			return value === undefined ? null : value;
		},
		"hasAttribute": function (name) { return this["getAttribute"](name) !== null; },
		"setAttribute": function (name, value) {
			this.values[name.toLowerCase()] = String(value);
			if (name === "style") {
				this.declared = declarations(String(value));
				this.computed = this.styled = null;
			}
		},
		"insertBefore": function (node, before) {
			if (node["parentNode"])
				node["parentNode"]["removeChild"](node);
			var at = before ? this["childNodes"].indexOf(before) : -1;
			this["childNodes"].splice(at < 0 ? this["childNodes"].length : at, 0, node);
			link(this);
			return node;
		},
		"appendChild": function (node) { return this["insertBefore"](node, null); },
		"removeChild": function (node) {
			var at = this["childNodes"].indexOf(node);
			if (at >= 0) {
				this["childNodes"].splice(at, 1);
				node["parentNode"] = node["parentElement"] = node["previousSibling"] = node["nextSibling"] = null;
				link(this);
			}
			return node;
		},
		"replaceChild": function (node, old) {
			this["insertBefore"](node, old);
			return this["removeChild"](old);
		},
		"getElementsByTagName": function (name) {
			var result = [];
			name = name.toLowerCase();
			(function walk(node) {
				node["children"].forEach(function (child) {
					if (name === "*" || child["nodeName"].toLowerCase() === name)
						result.push(child);
					walk(child);
				});
			})(this);
			return result;
		},
		"getElementsByClassName": function (name) {
			return this["getElementsByTagName"]("*").filter(function (node) {
				return (" " + node["className"] + " ").indexOf(" " + name + " ") >= 0;
			});
		}
	};
	function property(name, get) {
		Object.defineProperty(Element.prototype, name, { get: get, configurable: true });
	}
	property("attributes", function () {
		var values = this.values;
		return Object.keys(values).map(function (name) {
			return { "name": name, "value": values[name], "nodeName": name, "nodeValue": values[name] };
		});
	});
	property("textContent", function () {
		return this["childNodes"].map(function (child) { return child["textContent"]; }).join("");
	});
	property("innerText", function () {
		return this["nodeName"] === "BR" ? "\n" : this["childNodes"].map(function (child) { return child["innerText"]; }).join("");
	});
	property("innerHTML", function () { return this["childNodes"].map(markup).join(""); });
	property("outerHTML", function () { return markup(this); });
	// Its own style, by the names of scripts and of style sheets; the text's size in px, as the browser gives it
	property("style", function () {
		if (!this.styled) {
			var declared = this.declared, computed = styleOf(this, this["ownerDocument"]);
			var style = this.styled = {
				"getPropertyValue": function (name) { return style[name] || ""; }
			};
			OWN.forEach(function (name) {
				var value = declared[name] || "";
				if (value && (name === "font-size" || /^(margin|border)-/.test(name) || name === "height" || name === "padding"))
					value = computed[name] || "";
				else if (value && name === "line-height")
					value = computed[name] || "";
				else if (value && name === "width")
					value = computed[name] || (/%$/.test(value) ? value : "");
				style[name] = style[camel(name)] = value;
			});
		}
		return this.styled;
	});
	// The width a cell would have on the page: its share of it, or its columns' (<col width>)
	property("clientWidth", function () {
		var page = this["ownerDocument"], own = styleOf(this, page);
		if (own["width"])
			return parseFloat(own["width"]);
		if (own["share"])
			return own["share"] * 600;
		if (this.tag !== "td" && this.tag !== "th")
			return 0;
		var row = this["parentNode"], table = row;
		while (table && table.tag !== "table")
			table = table["parentNode"];
		if (!table)
			return 0;
		if (!table.columns) {
			table.columns = [];
			table["getElementsByTagName"]("col").forEach(function (col) {
				var style = styleOf(col, page);
				var width = parseFloat(style["width"]) || (style["share"] || 0) * 600;
				for (var i = Math.min(200, parseInt(col["getAttribute"]("span"), 10) || 1); i > 0; i--)
					table.columns.push(width);
			});
		}
		var index = 0;
		for (var cell = this["previousElementSibling"]; cell; cell = cell["previousElementSibling"])
			index += parseInt(cell["getAttribute"]("colspan"), 10) || 1;
		var sum = 0;
		for (var span = parseInt(this["getAttribute"]("colspan"), 10) || 1; span > 0; span--)
			sum += table.columns[index++] || 0;
		return sum;
	});

	// Back to markup: sdkjs reads an equation's (MathML)
	function markup(node) {
		if (node["nodeType"] === TEXT)
			return encode(node["nodeValue"]);
		if (node["nodeType"] !== ELEMENT)
			return "";
		var name = node["nodeName"].toLowerCase();
		var text = "<" + name;
		for (var key in node.values)
			text += " " + key + "=\"" + encode(node.values[key]) + "\"";
		return node["childNodes"].length || !VOID[name] ? text + ">" + node["childNodes"].map(markup).join("") + "</" + name + ">" : text + "/>";
	}

	// ---------------------------------------------------------------------------------
	// Reading

	function readAttributes(text) {
		var result = Object.create(null);
		var pattern = /([^\s"'<>\/=]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?/g, match;
		while ((match = pattern.exec(text))) {
			var name = match[1].toLowerCase();
			if (!(name in result) && name.indexOf("on") !== 0)
				result[name] = decode(match[2] !== undefined ? match[2] : match[3] !== undefined ? match[3] : match[4] || "");
		}
		return result;
	}

	// Addresses worth keeping in a document; relative ones lead nowhere outside of their page
	function address(href) {
		href = href.trim();
		return /^(https?|ftps?|mailto|tel|sms|geo):/i.test(href) || /^#/.test(href) ? href : "";
	}
	var PICTURE = /^data:image\/(png|jpe?g|gif|bmp);base64,[A-Za-z0-9+\/=\s]+$/i;

	// Width and height in px of a picture given as data, or null
	function pictureSize(url) {
		var data = url.substring(url.indexOf(",") + 1).replace(/\s/g, "");
		// Enough for the sizes, which JPEGs have behind their previews
		var bytes = AscCommon.Base64.decode(data.substring(0, 512 * 1024 - (512 * 1024) % 4));
		function big(i) { return (bytes[i] << 8) | bytes[i + 1]; }
		function little(i) { return bytes[i] | (bytes[i + 1] << 8); }
		if (bytes[0] === 0x89 && bytes[1] === 0x50)
			return { width: big(18) + big(16) * 65536, height: big(22) + big(20) * 65536 };
		if (bytes[0] === 0x47 && bytes[1] === 0x49)
			return { width: little(6), height: little(8) };
		if (bytes[0] === 0x42 && bytes[1] === 0x4d)
			return { width: little(18), height: little(22) };
		if (bytes[0] === 0xff && bytes[1] === 0xd8) {
			for (var i = 2; i + 9 < bytes.length;) {
				if (bytes[i] !== 0xff) {
					i++;
					continue;
				}
				var marker = bytes[i + 1];
				if (marker >= 0xc0 && marker <= 0xcf && marker !== 0xc4 && marker !== 0xc8 && marker !== 0xcc)
					return { width: big(i + 7), height: big(i + 5) };
				i += marker === 0xff ? 1 : (marker >= 0xd0 && marker <= 0xd9) || marker === 1 ? 2 : 2 + big(i + 2);
			}
		}
		return null;
	}

	// options: picture(url), the name of the file a picture given as data becomes ("" to leave it out);
	// headings, whether they look like in browsers; defaults, whether text without a font gets the editor's
	function parse(html, options) {
		options = options || {};
		var page = new Page(options);
		page.defaults = !!options.defaults;
		var root = new Element(page, "html", Object.create(null));
		var head = new Element(page, "head", Object.create(null));
		var body = new Element(page, "body", Object.create(null));
		var stack = [body];
		var source = "";
		html = String(html).substring(0, MAX_LENGTH);

		function current() { return stack[stack.length - 1]; }
		function add(parent, node, before) {
			var at = before ? parent["childNodes"].indexOf(before) : parent["childNodes"].length;
			parent["childNodes"].splice(at, 0, node);
			node["parentNode"] = node["parentElement"] = parent;
		}
		// What has no place among a table's rows goes before the table
		function place(node) {
			var parent = current();
			var tag = parent.tag;
			if (tag === "table" || tag === "tbody" || tag === "thead" || tag === "tfoot" || tag === "tr" || tag === "colgroup") {
				var table = parent;
				while (table && table.tag !== "table")
					table = table["parentNode"];
				if (table && table["parentNode"]) {
					add(table["parentNode"], node, table);
					return;
				}
			}
			add(parent, node);
		}
		// The last open element of these, not looking out of the ones it can't cross; -1 for none
		function open(names, within) {
			for (var i = stack.length - 1; i > 0; i--) {
				if (names[stack[i].tag])
					return i;
				if (within && within[stack[i].tag])
					return -1;
			}
			return -1;
		}
		function closeTo(index) {
			if (index > 0)
				stack.length = index;
		}
		var CELL = set("td th"), ROW = set("tr"), PARTS = set("tbody thead tfoot"), TABLE = set("table"), LISTS = set("ul ol menu dir table td th");
		var P = set("p"), OUT_OF_P = set("table td th button"), ITEM = set("li"), TERM = set("dt dd"), TERMS = set("dl table td th");
		var OUT_OF_CELL = set("table");

		function text(value) {
			if (!value)
				return;
			var parent = current();
			if (TABLE_PARTS[parent.tag] && !CELL[parent.tag] && parent.tag !== "caption" && !/\S/.test(value))
				return;
			var last = parent["childNodes"][parent["childNodes"].length - 1];
			if (last && last["nodeType"] === TEXT && (CELL[parent.tag] || !TABLE_PARTS[parent.tag])) {
				last["nodeValue"] += value;
				last["textContent"] = last["innerText"] = last["data"] = last["nodeValue"];
				return;
			}
			place(new CharacterNode(page, TEXT, value));
		}

		function start(tag, attributes, closed) {
			if (tag === "html" || tag === "head" || tag === "body") {
				// The page's own look counts for its text
				if (attributes["style"] && tag === "body")
					body["setAttribute"]("style", attributes["style"]);
				return;
			}
			if (tag === "meta") {
				if ((attributes["name"] || "").toLowerCase() === "progid" || (attributes["name"] || "").toLowerCase() === "generator") {
					var program = /^(Word|Excel|PowerPoint)|Microsoft (Word|Excel|PowerPoint)/.exec(attributes["content"] || "");
					source = program ? program[1] || program[2] : source;
				}
				return;
			}
			if (tag === "link" || tag === "base" || tag === "input" || tag === "param" || tag === "source" || tag === "track" || tag === "area")
				return;
			if (/(^|;)\s*display\s*:\s*none/i.test(attributes["style"] || "") && !/mso-/i.test(attributes["style"])) {
				if (!VOID[tag] && !closed)
					return true;
				return;
			}
			if (tag === "img") {
				var name = "", url = (attributes["src"] || "").trim();
				if (PICTURE.test(url) && options.picture)
					name = options.picture(url);
				if (!name) {
					// The emoji of web mail are pictures with the character as their description
					var alt = attributes["alt"] || "";
					if (alt && alt.length <= 8 && /[^\x00-\x7f]/.test(alt))
						text(alt);
					return;
				}
				attributes["src"] = name;
				if (!parseInt(attributes["width"], 10) || !parseInt(attributes["height"], 10) || /%/.test(attributes["width"] + attributes["height"])) {
					var node = new Element(page, "img", attributes);
					node["parentNode"] = current();
					var style = styleOf(node, page), size = pictureSize(url);
					var width = /%/.test(attributes["width"]) ? 0 : parseFloat(style["width"]) || 0;
					var height = /%/.test(attributes["height"]) ? 0 : parseFloat(style["height"]) || 0;
					if (size && size.width && size.height) {
						width = width || (height ? height * size.width / size.height : size.width);
						height = height || width * size.height / size.width;
					}
					delete attributes["width"];
					delete attributes["height"];
					if (width && height) {
						attributes["width"] = String(Math.max(1, Math.round(width)));
						attributes["height"] = String(Math.max(1, Math.round(height)));
					}
				}
			}
			if (tag === "a" && attributes["href"] !== undefined) {
				attributes["href"] = address(attributes["href"]);
				if (!attributes["href"])
					delete attributes["href"];
			}

			// What a new element ends, as browsers do
			if (tag === "li")
				closeTo(open(ITEM, LISTS));
			else if (tag === "dt" || tag === "dd")
				closeTo(open(TERM, TERMS));
			else if (tag === "td" || tag === "th" || tag === "tr" || PARTS[tag] || tag === "caption" || tag === "colgroup" || tag === "col") {
				var table = open(TABLE);
				if (table < 0) {
					// Rows without a table: what they hold
					return;
				}
				if (CELL[tag]) {
					var cell = open(CELL, OUT_OF_CELL);
					if (cell > 0)
						closeTo(cell);
					if (open(ROW, OUT_OF_CELL) < 0)
						start("tr", Object.create(null));
					closeTo(open(ROW, OUT_OF_CELL) + 1);
				} else if (tag === "tr") {
					var row = open(ROW, OUT_OF_CELL);
					if (row > 0)
						closeTo(row);
					if (open(PARTS, OUT_OF_CELL) < 0)
						start("tbody", Object.create(null));
					closeTo(open(PARTS, OUT_OF_CELL) + 1);
				} else if (tag === "col" && current().tag === "colgroup") {
					// Stays in it
				} else {
					closeTo(table + 1);
				}
			}
			if (BLOCKS[tag])
				closeTo(open(P, OUT_OF_P));

			// Told apart from plain text by sdkjs' look for styles, whatever tags they are (_CheckIsPlainText)
			if (!attributes["style"] && !attributes["class"] && (tag in FORMATS))
				attributes["class"] = "eo";
			var element = new Element(page, tag, attributes);
			if (tag === "caption") {
				// Above its table, as a paragraph
				element["nodeName"] = element["tagName"] = "P";
				place(element);
			} else if (TABLE_PARTS[tag] && tag !== "table")
				add(current(), element);
			else
				place(element);
			if (!VOID[tag] && !closed && stack.length < MAX_DEPTH)
				stack.push(element);
		}

		function end(tag) {
			if (tag === "br") {
				start("br", Object.create(null));
				return;
			}
			var names = set(tag);
			if (/^h[1-6]$/.test(tag))
				names = set("h1 h2 h3 h4 h5 h6");
			closeTo(open(names, TABLE_PARTS[tag] ? (tag === "table" ? null : OUT_OF_CELL) : set("table td th")));
		}

		var tokens = /<!--([\s\S]*?)(?:-->|$)|<!(?!--)([^>]*)>|<\?[^>]*>|<\/([a-zA-Z][^\s\/>]*)[^>]*>|<([a-zA-Z][^\s\/>]*)((?:[^>"']|"[^"]*"|'[^']*')*)>/g;
		var position = 0, token;
		// Skips an element with what it holds, from behind its tag
		function skip(tag) {
			var depth = 1, pattern = new RegExp("<(/?)" + tag.replace(/[^\w:-]/g, "") + "(?=[\\s/>])[^>]*>", "gi"), match;
			pattern.lastIndex = position;
			while (depth && (match = pattern.exec(html)))
				depth += match[1] ? -1 : /\/>$/.test(match[0]) ? 0 : 1;
			position = depth ? html.length : pattern.lastIndex;
		}
		while ((token = tokens.exec(html))) {
			text(decode(html.substring(position, token.index)));
			position = tokens.lastIndex;
			if (token[1] !== undefined || token[2] !== undefined) {
				// Conditions of Office: sdkjs skips the bullets it wrote as text by them
				var comment = token[1] !== undefined ? token[1] : token[2];
				if (/^\s*\[(if|endif)/i.test(comment) && !TABLE_PARTS[current().tag])
					add(current(), new CharacterNode(page, COMMENT, comment));
			} else if (token[3]) {
				end(token[3].toLowerCase());
			} else if (token[4]) {
				var tag = token[4].toLowerCase();
				var closed = /\/\s*$/.test(token[5]);
				if (RAW[tag]) {
					var close = new RegExp("</" + tag + "\\s*>", "i").exec(html.substring(position));
					var contents = html.substring(position, close ? position + close.index : html.length);
					position = close ? position + close.index + close[0].length : html.length;
					if (tag === "style") {
						parseSheet(contents, page.rules);
						var sheet = new Element(page, "style", Object.create(null));
						add(sheet, new CharacterNode(page, TEXT, contents));
						link(sheet);
						add(head, sheet);
					} else if (tag === "xmp") {
						start("pre", Object.create(null));
						text(contents);
						end("pre");
					}
				} else if (DROPPED[tag]) {
					if (!closed && !VOID[tag])
						skip(tag);
				} else if (start(tag, readAttributes(token[5]), closed)) {
					skip(tag);
				}
				tokens.lastIndex = position;
			}
		}
		text(decode(html.substring(position)));

		add(root, head);
		add(root, body);
		(function finish(node) {
			link(node);
			node["children"].forEach(finish);
		})(root);
		body.source = source;
		return body;
	}
	var FORMATS = set("b strong i em cite dfn var u ins s strike del sub sup small big mark font code kbd samp tt pre ul ol menu dir table " +
		"blockquote center dd img");

	// ---------------------------------------------------------------------------------
	// The clipboard of the editors (eoEngine.copy and paste)

	var formats = AscCommon.c_oAscClipboardDataFormat;

	// Copies through sdkjs: {text, internal, pictures, html}. text is for every app, internal sdkjs' own
	// format (nothing gets lost between documents), pictures the files of the images directory it
	// names, and html the text with its format for other apps; pictures in it are "eo-image:<file>",
	// for the app to put in.
	function copy(api) {
		function ask(which) {
			var data = {};
			api.asc_CheckCopy({
				"pushData": function (format, value) { data[format] = value; }
			}, which);
			return data;
		}
		var urls = AscCommon.g_oDocumentUrls, imageUrl = urls.getImageUrl, pictures = [];
		urls.getImageUrl = function (name) {
			if (pictures.indexOf(name) < 0 && isFile(name))
				pictures.push(name);
			return imageUrl.call(urls, name);
		};
		var data;
		try {
			data = ask(formats.Text | formats.Internal);
		} finally {
			urls.getImageUrl = imageUrl;
		}
		// Documents copy the internal format as {sBase64, text, drawingUrls}, the others as a string
		var internal = data[formats.Internal];
		var text = data[formats.Text] || "";
		return JSON.stringify({
			"text": text,
			"internal": (internal && internal.sBase64) || (typeof internal === "string" ? internal : ""),
			"pictures": pictures,
			"html": internal && text.length <= MAX_COPIED ? copyHtml(ask) : ""
		});
	}
	// More text than this doesn't get through Android's clipboard with its format
	var MAX_COPIED = 200000;

	// A file of the images directory, by its name
	function isFile(name) { return typeof name === "string" && /^[^\/\\:]+\.\w+$/.test(name); }

	function copyHtml(ask) {
		var equations = [], restore = [];
		function replace(type, name, method) {
			if (!type || !type.prototype || !type.prototype[name])
				return;
			var own = Object.prototype.hasOwnProperty.call(type.prototype, name), before = type.prototype[name];
			type.prototype[name] = method;
			restore.push(function () {
				if (own)
					type.prototype[name] = before;
				else
					delete type.prototype[name];
			});
		}
		// In a browser these draw the object into a picture, for which the engine has no canvas:
		// pictures are the files they are of, equations their text
		var picture = function () {
			var url = this.isImage && this.isImage() && this.getImageUrl ? this.getImageUrl() : "";
			return typeof url === "string" && url && url.indexOf("data:") !== 0 ? "eo-image:" + encode(url.replace(/^.*[\\\/]media[\\\/]/, "")) : "";
		};
		replace(AscFormat.CGraphicObjectBase, "getBase64Img", picture);
		replace(AscFormat.CImageShape, "getBase64Img", picture);
		var slides = window["AscCommonSlide"] || {};
		[slides.Slide, slides.MasterSlide, slides.SlideLayout].forEach(function (type) {
			replace(type, "getBase64Img", function () { return ""; });
		});
		replace(AscCommonWord.ParaMath, "MathToImageConverter", function () {
			equations.push(this.GetText() || "");
			return { ImageUrl: "eo-equation:" + (equations.length - 1), w_px: 0, h_px: 0 };
		});
		var html = "";
		try {
			html = ask(formats.Html)[formats.Html] || "";
		} catch (e) {
			// Then only the text without its format
			html = "";
		} finally {
			restore.forEach(function (undo) { undo(); });
		}
		if (typeof html !== "string")
			return "";
		return html
			// sdkjs' own format, which it hides in the first tag
			.replace(/ class="?(?:docData|pptData|xslData|pdfData);[^">]*"?/g, "")
			.replace(/<img\b[^>]*?src="eo-equation:(\d+)"[^>]*>/g, function (whole, index) { return "<span>" + encode(equations[+index]) + "</span>"; })
			.replace(/<img\b[^>]*?src="(?!eo-image:|data:)[^"]*"[^>]*>/g, "");
	}

	// Pastes sdkjs' own format. names: the files that the pictures of another document became in this
	// one's images directory, by their names there; without, it was copied in this document.
	function pasteInternal(api, internal, names) {
		var native = window["native"], imageUrl = native["GetImageUrl"];
		native["GetImageUrl"] = function (url) {
			if (names && Object.prototype.hasOwnProperty.call(names, url))
				return names[url];
			// core knows only the names it gave itself
			return isFile(url) ? url : imageUrl.call(native, url);
		};
		try {
			api.asc_PasteData(formats.Internal, internal);
		} finally {
			native["GetImageUrl"] = imageUrl;
		}
	}

	// Pastes html, into whatever is being edited; false when it holds nothing to paste or sdkjs can't
	function paste(api, html, text, isDocument) {
		var body = parse(html, {
			picture: imageFile,
			headings: !isDocument,
			defaults: !isDocument
		});
		var pictures = body["getElementsByTagName"]("img");
		if (!/[^\s\u00a0]/.test(body["textContent"]) && !pictures.length)
			return false;
		var clipboard = AscCommon.g_clipboardBase, native = window["native"], document = window["document"];
		var imageUrl = native["GetImageUrl"], createElement = document["createElement"], page = document["body"];
		var editorBefore = window["editor"], history = AscCommon.History, helper = AscCommon.g_specialPasteHelper;
		// The pictures' files are written after the command (see imageFile): core wouldn't find them yet
		native["GetImageUrl"] = function (url) {
			return pictures.some(function (picture) { return picture["src"] === url; }) ? url : imageUrl.call(native, url);
		};
		// sdkjs reads borders of Office from an element of its own
		document["createElement"] = function (tag) {
			return tag === "div" || tag === "span" ? new Element(body["ownerDocument"], tag, Object.create(null)) : createElement.call(document, tag);
		};
		document["body"] = body;
		// sdkjs starts a run where the text changes its look. A link that looks as the text before it
		// went on in that text's run, and was lost.
		var processor = AscCommon.PasteProcessor.prototype, commitTextPr = processor._commit_rPr;
		processor._commit_rPr = function () {
			if (this.oCurHyperlink && this.oCurHyperlinkContentPos === 0 && this.oCurRun && this.oCurRun.Content.length > 0)
				this._Set_Run_Pr(this.oCur_rPr.Copy());
			return commitTextPr.apply(this, arguments);
		};
		clipboard.pastedFrom = body.source ? AscCommon.c_oClipboardPastedFrom[body.source] : null;
		try {
			api.asc_PasteData(formats.HtmlElement, body, null, text);
			return true;
		} catch (e) {
			window["eoPasteError"] = String(e && e.stack || e);
			window["editor"] = editorBefore;
			for (var i = 0; i < 20 && !history.Is_On(); i++)
				history.TurnOn();
			helper.Paste_Process_End();
			return false;
		} finally {
			native["GetImageUrl"] = imageUrl;
			document["createElement"] = createElement;
			document["body"] = page;
			processor._commit_rPr = commitTextPr;
			clipboard.pastedFrom = null;
			// Not kept: sdkjs' choice of ways to paste isn't shown
			helper.specialPasteData = {};
		}
	}

	return {
		"parse": parse,
		"decode": decode,
		"copy": copy,
		"paste": paste,
		"pasteInternal": pasteInternal
	};
})();
