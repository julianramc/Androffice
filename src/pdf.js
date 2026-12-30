// sdkjs' PDF editor in the engine (Document::OpenPdf). Runs after engine.js, in the context of a
// blank document of the document editor, whose scripts include the PDF editor (PDFEditorApi).
// sdkjs reads the PDF through core's reader (drawingfile_native.js, the reader x2t uses), and
// its viewer (CHtmlPage), made for a browser page, gets a fixed layout here: its pointer
// handling works in the viewer's pixels. The pages themselves are drawn by the engine with core's
// reader (Document::RenderTile, pageOrigin); sdkjs draws its objects over them: annotations,
// form fields and added pictures, shapes and text boxes. The editor's commands and state are
// those of engine.js' editors (eoEngine), positions in page millimeters.
(function () {

var PT_TO_MM = 25.4 / 72;
// The viewer's zoom: pages are laid out at 96 dpi times this, in whole pixels
var VIEWER_ZOOM = 4;
// Pixels per point of the canvas annotations are drawn on (CPDFGraphics rounds to pixels)
var ANNOTATION_SCALE = 4;

// ---------------------------------------------------------------------------------
// Text of the pages: drawingfile_native.js leaves it out (x2t doesn't need it); text selection,
// markups and search do. Core's reader gives four statistics, then the text commands, in a
// buffer it uses again for the next page: they are copied.
function readPageText() {
	var CFile = window["AscViewer"]["CDrawingFile"];
	CFile.prototype._getGlyphs = function (pageIndex) {
		var data = window["g_native_drawing_file"]["GetGlyphs"](pageIndex);
		if (!data || data.length < 16)
			return { info: [0, 0, 0, 0], result: [] };
		var view = new DataView(data.buffer, data.byteOffset, 16);
		return {
			info: [view.getInt32(0, true), view.getInt32(4, true), view.getInt32(8, true), view.getInt32(12, true)],
			result: data.slice(16)
		};
	};
	CFile.prototype._destroyTextInfo = function () {
		window["g_native_drawing_file"]["DestroyTextInfo"]();
	};
	// The engine opens and closes the file (Document::OpenPdf, ReopenPdf)
	CFile.prototype._closeFile = function () {
		this.nativeFile = 0;
	};
}

// The text of a page turned in the file ([info]: /Rotate): core's reader here gives its lines as they are
// seen, the web editor's (WASM) as in the file, where sdkjs looks for them, marks and deletes them.
// A line: its start, 1 and its direction (or 0: to the right), ascent, descent, width, and its characters.
function textAsInFile(info, data) {
	var turned = info && info.eoRotate || 0;
	if (!turned || !data || !data.length)
		return data;
	var width = Math.round(info.W * 254000 / info.Dpi), height = Math.round(info.H * 254000 / info.Dpi);
	function place(x, y) { return turned === 90 ? [y, height - x] : turned === 180 ? [width - x, height - y] : [width - y, x]; }
	function direction(x, y) { return turned === 90 ? [y, -x] : turned === 180 ? [-x, -y] : [-y, x]; }
	var input = new DataView(data.buffer, data.byteOffset, data.length), lines = [], size = 0, pos = 0;
	while (pos + 25 <= data.length) {
		var hasDirection = input.getUint8(pos + 8) !== 0, rest = pos + (hasDirection ? 17 : 9);
		var end = rest + 12 + 12 * input.getInt32(rest + 12, true);
		if (end > data.length || end <= rest)
			break;
		lines.push([pos, hasDirection, rest, end]);
		size += 17 + end - rest;
		pos = end;
	}
	var result = new Uint8Array(size), output = new DataView(result.buffer), at = 0;
	lines.forEach(function (line) {
		var start = place(input.getInt32(line[0], true), input.getInt32(line[0] + 4, true));
		var way = line[1] ? direction(input.getInt32(line[0] + 9, true), input.getInt32(line[0] + 13, true)) : direction(10000, 0);
		output.setInt32(at, start[0], true);
		output.setInt32(at + 4, start[1], true);
		output.setUint8(at + 8, 1);
		output.setInt32(at + 9, way[0], true);
		output.setInt32(at + 13, way[1], true);
		result.set(data.subarray(line[2], line[3]), at + 17);
		at += 17 + line[3] - line[2];
	});
	return result;
}

// The text of a page (as textAsInFile gives it) without what is under the marks (a quad each, in points:
// two corners of the top, the same two of the bottom), as core takes it out of the file: by the middle
// of each letter on its line
function textWithout(marks, data) {
	if (!marks.length || !data || !data.length)
		return data;
	var UNITS = 254000 / 72, view = new DataView(data.buffer, data.byteOffset, data.length), pos = 0;
	function isUnder(x, y) {
		return marks.some(function (mark) {
			var side = 0;
			return [[0, 2], [2, 6], [6, 4], [4, 0]].every(function (edge) {
				var x1 = mark[edge[0]] * UNITS, y1 = mark[edge[0] + 1] * UNITS, x2 = mark[edge[1]] * UNITS, y2 = mark[edge[1] + 1] * UNITS;
				var turn = (x2 - x1) * (y - y1) - (y2 - y1) * (x - x1);
				side = side || turn;
				return turn * side >= 0;
			}) && side !== 0;
		});
	}
	while (pos + 33 <= data.length) {
		var x = view.getInt32(pos, true), y = view.getInt32(pos + 4, true), ex = view.getInt32(pos + 9, true) / 10000, ey = view.getInt32(pos + 13, true) / 10000;
		var width = view.getInt32(pos + 25, true), count = view.getInt32(pos + 29, true), at = pos + 33, starts = [], letters = [];
		for (var i = 0, start = 0; i < count; ++i) {
			if (i) {
				start += view.getInt32(at, true);
				at += 4;
			}
			starts.push(start);
			letters.push(at);
			at += 8;
		}
		letters.forEach(function (letter, index) {
			var middle = (starts[index] + (index + 1 < count ? starts[index + 1] : Math.max(width, starts[index]))) / 2;
			if (isUnder(x + middle * ex, y + middle * ey))
				view.setInt32(letter, 32, true);
		});
		pos = at;
	}
	return data;
}

// ---------------------------------------------------------------------------------
// A canvas for annotations and form fields (CPDFGraphics draws on a browser canvas): paths are
// collected in canvas pixels and drawn on the engine's graphics in millimeters
function NativeCanvas(graphics, mmPerPixel) {
	this.graphics = graphics;
	this.mmPerPixel = mmPerPixel;
	this.matrix = [1, 0, 0, 1, 0, 0];
	this.stack = [];
	this.path = [];
	this.clips = 0;
	this.fillStyle = "#000000";
	this.strokeStyle = "#000000";
	this.lineWidth = 1;
	this.globalAlpha = 1;
	this.globalCompositeOperation = "source-over";
	this.font = "";
	this.canvas = { width: 0, height: 0 };
}

(function (canvas) {
	var ARC_STEP = Math.PI / 32;

	function parseColor(style) {
		if (typeof style !== "string")
			return { r: 0, g: 0, b: 0, a: 1 };
		var match = style.match(/rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)\s*(?:,\s*([\d.]+)\s*)?\)/);
		if (match)
			return { r: +match[1], g: +match[2], b: +match[3], a: match[4] === undefined ? 1 : +match[4] };
		if (style.charAt(0) === "#") {
			var hex = style.length === 4 ? style.replace(/#(.)(.)(.)/, "#$1$1$2$2$3$3") : style;
			return { r: parseInt(hex.substr(1, 2), 16), g: parseInt(hex.substr(3, 2), 16), b: parseInt(hex.substr(5, 2), 16), a: 1 };
		}
		if (style === "transparent")
			return { r: 0, g: 0, b: 0, a: 0 };
		return style === "white" ? { r: 255, g: 255, b: 255, a: 1 } : { r: 0, g: 0, b: 0, a: 1 };
	}

	// A point in canvas pixels to page millimeters, through the current transform
	canvas.point = function (x, y) {
		var m = this.matrix;
		return [(m[0] * x + m[2] * y + m[4]) * this.mmPerPixel, (m[1] * x + m[3] * y + m[5]) * this.mmPerPixel];
	};
	canvas.lastPoint = function () {
		for (var i = this.path.length - 1; i >= 0; --i) {
			if (this.path[i][0] !== "z")
				return this.path[i].slice(-2);
		}
		return [0, 0];
	};
	canvas.save = function () {
		this.stack.push({
			matrix: this.matrix.slice(), clips: this.clips, fillStyle: this.fillStyle, strokeStyle: this.strokeStyle,
			lineWidth: this.lineWidth, globalAlpha: this.globalAlpha, globalCompositeOperation: this.globalCompositeOperation
		});
		this.clips = 0;
	};
	canvas.restore = function () {
		for (; this.clips > 0; --this.clips)
			this.graphics.RemoveClipRect();
		var saved = this.stack.pop();
		if (!saved)
			return;
		this.matrix = saved.matrix;
		this.clips = saved.clips;
		this.fillStyle = saved.fillStyle;
		this.strokeStyle = saved.strokeStyle;
		this.lineWidth = saved.lineWidth;
		this.globalAlpha = saved.globalAlpha;
		this.globalCompositeOperation = saved.globalCompositeOperation;
	};
	canvas.setTransform = function (a, b, c, d, e, f) {
		this.matrix = typeof a === "object" ? [a.a, a.b, a.c, a.d, a.e, a.f] : [a, b, c, d, e, f];
	};
	canvas.resetTransform = function () {
		this.matrix = [1, 0, 0, 1, 0, 0];
	};
	canvas.transform = function (a, b, c, d, e, f) {
		var m = this.matrix;
		this.matrix = [m[0] * a + m[2] * b, m[1] * a + m[3] * b, m[0] * c + m[2] * d, m[1] * c + m[3] * d,
			m[0] * e + m[2] * f + m[4], m[1] * e + m[3] * f + m[5]];
	};
	canvas.translate = function (x, y) { this.transform(1, 0, 0, 1, x, y); };
	canvas.scale = function (x, y) { this.transform(x, 0, 0, y, 0, 0); };
	canvas.rotate = function (angle) {
		var cos = Math.cos(angle), sin = Math.sin(angle);
		this.transform(cos, sin, -sin, cos, 0, 0);
	};
	canvas.beginPath = function () { this.path = []; };
	canvas.moveTo = function (x, y) { this.path.push(["m"].concat(this.point(x, y))); };
	canvas.lineTo = function (x, y) {
		this.path.push([this.path.length ? "l" : "m"].concat(this.point(x, y)));
	};
	canvas.bezierCurveTo = function (x1, y1, x2, y2, x, y) {
		this.path.push(["c"].concat(this.point(x1, y1), this.point(x2, y2), this.point(x, y)));
	};
	canvas.quadraticCurveTo = function (cx, cy, x, y) {
		var p0 = this.lastPoint(), c = this.point(cx, cy), p = this.point(x, y);
		this.path.push(["c", p0[0] + 2 / 3 * (c[0] - p0[0]), p0[1] + 2 / 3 * (c[1] - p0[1]),
			p[0] + 2 / 3 * (c[0] - p[0]), p[1] + 2 / 3 * (c[1] - p[1]), p[0], p[1]]);
	};
	canvas.ellipse = function (x, y, rx, ry, rotation, start, end, counterClockwise) {
		var sweep = end - start;
		if (counterClockwise && sweep > 0)
			sweep -= 2 * Math.PI;
		else if (!counterClockwise && sweep < 0)
			sweep += 2 * Math.PI;
		var steps = Math.max(1, Math.ceil(Math.abs(sweep) / ARC_STEP));
		var cos = Math.cos(rotation || 0), sin = Math.sin(rotation || 0);
		for (var i = 0; i <= steps; ++i) {
			var angle = start + sweep * i / steps;
			var px = rx * Math.cos(angle), py = ry * Math.sin(angle);
			this.lineTo(x + px * cos - py * sin, y + px * sin + py * cos);
		}
	};
	canvas.arc = function (x, y, radius, start, end, counterClockwise) {
		this.ellipse(x, y, radius, radius, 0, start, end, counterClockwise);
	};
	canvas.arcTo = function (x1, y1) { this.lineTo(x1, y1); };
	canvas.rect = function (x, y, w, h) {
		this.moveTo(x, y);
		this.lineTo(x + w, y);
		this.lineTo(x + w, y + h);
		this.lineTo(x, y + h);
		this.closePath();
	};
	canvas.closePath = function () { this.path.push(["z"]); };
	canvas.replay = function () {
		var g = this.graphics;
		g._s();
		this.path.forEach(function (command) {
			switch (command[0]) {
				case "m": g._m(command[1], command[2]); break;
				case "l": g._l(command[1], command[2]); break;
				case "c": g._c(command[1], command[2], command[3], command[4], command[5], command[6]); break;
				case "z": g._z(); break;
			}
		});
	};
	// Highlights multiply with the page in a browser ("multiply"); here they are translucent
	canvas.alpha = function (color) {
		var alpha = color.a * this.globalAlpha;
		if (this.globalCompositeOperation === "multiply")
			alpha = Math.min(alpha, 0.4);
		return Math.round(alpha * 255);
	};
	canvas.fill = function () {
		var color = parseColor(this.fillStyle);
		this.replay();
		this.graphics.b_color1(color.r, color.g, color.b, this.alpha(color));
		this.graphics.df();
	};
	canvas.stroke = function () {
		var color = parseColor(this.strokeStyle);
		var m = this.matrix;
		var scale = Math.sqrt(Math.abs(m[0] * m[3] - m[1] * m[2])) || 1;
		this.replay();
		this.graphics.p_color(color.r, color.g, color.b, this.alpha(color));
		this.graphics.p_width(this.lineWidth * scale * this.mmPerPixel * 1000);
		this.graphics.ds();
	};
	canvas.fillRect = function (x, y, w, h) {
		var path = this.path;
		this.path = [];
		this.rect(x, y, w, h);
		this.fill();
		this.path = path;
	};
	canvas.strokeRect = function (x, y, w, h) {
		var path = this.path;
		this.path = [];
		this.rect(x, y, w, h);
		this.stroke();
		this.path = path;
	};
	canvas.clearRect = function () {};
	// The bounds of the path
	canvas.clip = function () {
		var xs = [], ys = [];
		this.path.forEach(function (command) {
			for (var i = 1; i + 1 < command.length; i += 2) {
				xs.push(command[i]);
				ys.push(command[i + 1]);
			}
		});
		if (!xs.length)
			return;
		var left = Math.min.apply(null, xs), top = Math.min.apply(null, ys);
		this.graphics.AddClipRect(left, top, Math.max.apply(null, xs) - left, Math.max.apply(null, ys) - top);
		++this.clips;
	};
	// Pictures of the document (by their name in the images directory); bitmaps of the page's
	// own drawing (appearance streams) aren't used here
	canvas.drawImage = function (image) {
		var source = image && (image.src || image["src"]);
		if (!source || typeof source !== "string")
			return;
		var args = Array.prototype.slice.call(arguments, 1);
		var dx, dy, dw, dh;
		if (args.length >= 8) {
			dx = args[4]; dy = args[5]; dw = args[6]; dh = args[7];
		} else {
			dx = args[0]; dy = args[1];
			dw = args.length >= 4 ? args[2] : image.width;
			dh = args.length >= 4 ? args[3] : image.height;
		}
		var p1 = this.point(dx, dy), p2 = this.point(dx + dw, dy + dh);
		this.graphics.drawImage(source, Math.min(p1[0], p2[0]), Math.min(p1[1], p2[1]),
			Math.abs(p2[0] - p1[0]), Math.abs(p2[1] - p1[1]), Math.round(this.globalAlpha * 255));
	};
	canvas.setLineDash = function () {};
	canvas.getLineDash = function () { return []; };
	canvas.measureText = function () { return { width: 0 }; };
	canvas.fillText = function () {};
	canvas.createImageData = function (w, h) { return { width: w, height: h, data: new Uint8ClampedArray(4 * w * h) }; };
	canvas.getImageData = canvas.createImageData;
	canvas.putImageData = function () {};
	recordHitPaths(canvas);
})(NativeCanvas.prototype);

// sdkjs tests taps on highlights and other markups with isPointInPath, on the viewer's overlay
// (native.js' canvas, which draws nothing) and on ours: their paths are also recorded for hit
// testing (engine.js' createHitContext), in the coordinates given
function recordHitPaths(context) {
	["beginPath", "moveTo", "lineTo", "quadraticCurveTo", "bezierCurveTo", "rect", "closePath"].forEach(function (name) {
		var draw = context[name];
		context[name] = function () {
			if (!this.hitContext)
				this.hitContext = createHitContext();
			this.hitContext[name].apply(this.hitContext, arguments);
			return draw.apply(this, arguments);
		};
	});
	context.isPointInPath = function (x, y) { return !!this.hitContext && this.hitContext.isPointInPath(x, y); };
}
recordHitPaths(native_context2d.prototype);

// ---------------------------------------------------------------------------------
// Pages made editable (CPDFDoc.EditPage): core's reader scans a page into text boxes, shapes
// and pictures, which sdkjs draws from then on

// Their text keeps the file's fonts by name ("Embedded: <name>") and the glyphs it has there, as in
// the web editor: the page looks the same, and is saved with the same fonts. sdkjs measures it with
// the font's file, which core's reader extracted; the engine's graphics, which find fonts by name
// among the installed ones only, get it from the engine under a name of its own (takeFileFont,
// Document::AddFileFonts).
// Others (while co-editing, where not everyone has the file's fonts; of form fields: "Embedded:
// Helvetica", which core's reader stands in for) are the installed one sdkjs took as the same
// (embeddedFontsMap) or the one of the same name, as the font index substitutes it; the standard
// fonts by the names the index knows (Helvetica: Arial, whose metrics Liberation Sans has). So are
// the letters typed that the file's font doesn't have: most programs only write those the document
// uses.
var STANDARD_FONTS = [[/^(Helv|Arial)/i, "Arial"], [/^Times/i, "Times New Roman"], [/^Cour/i, "Courier New"]];
// By the name sdkjs has: { drawn: the engine's name, letters: the glyphs by their Unicode,
// substitute: the installed font }
var fileFonts = {}, fileFontsToAdd = [];
function isFileFontName(name) { return typeof name === "string" && name.indexOf(AscFonts.getEmbeddedFontPrefix()) === 0; }
// The font of the file with this name if a page made editable here uses it, else null
function fileFont(name) { return isFileFontName(name) && fileFonts.hasOwnProperty(name) ? fileFonts[name] : null; }
// The same for a page being made editable: loads it the first time. Not of fonts that the file only
// names, which core's reader stands in for: their glyphs' numbers aren't of the font it gives.
// Those in the file have a hash after their name (core's ComputeFontHash)
function takeFileFont(name) {
	if (isFileFontName(name) && !fileFont(name) && / [0-9A-F]{32}$/.test(name) && loadFileFont(name)) {
		fileFonts[name] = { drawn: "", letters: lettersOfFile(name), substitute: substituteFont(name), whole: wholeFonts[name] };
		fileFontsToAdd.push(name);
		window["eoFileFonts"] = true;
	}
	return fileFont(name);
}
function loadFileFont(name) {
	var viewer = window["Asc"]["editor"] && window["Asc"]["editor"].getDocumentRenderer && window["Asc"]["editor"].getDocumentRenderer();
	var reader = viewer && viewer.file && viewer.file.nativeFile, id = name.substring(AscFonts.getEmbeddedFontPrefix().length);
	// Before the first fonts of the file are known (sdkjs' initEmbeddedFonts, as it is opened)
	if (!reader || !(AscFonts.CFontFileLoaderEmbed.prototype.startIndex > 0))
		return false;
	var measurer = AscCommon.g_oTextMeasurer;
	try {
		var data = reader["getFontByID"](id);
		if (!data || !data.length)
			return false;
		wholeFonts[name] = isWholeFont(data);
		AscFonts.initEmbeddedFonts([id], true);
		var info = AscFonts.g_font_infos_embed[AscFonts.g_map_font_index_embed[name]];
		AscCommon.g_font_loader.fontFiles[info.indexR].LoadFontAsync();
		return !!info.LoadFont(AscCommon.g_font_loader, measurer.m_oManager, AscFonts.MEASURE_FONTSIZE, 0, 72, 72);
	} catch (e) {
		return false;
	} finally {
		// It has another font now than it thinks
		measurer.m_oLastFont.SetUpName = "";
	}
}
// If a font of the file can be written again as an installed one (core's CFontFileTrueType::Parse): a
// TrueType or OpenType one with all its tables. Core writes the text in the others with the font as it
// is in the file, whose widths it doesn't always know (it takes no default width, "DW"): in some
// files the letters came out apart
var wholeFonts = {};
function isWholeFont(data) {
	function number(at, bytes) {
		var value = 0;
		for (var i = 0; i < bytes; i++)
			value = value * 256 + data[at + i];
		return value;
	}
	var type = number(0, 4), outlines = type === 0x4F54544F /* OTTO */ ? ["CFF "] : ["loca", "glyf"], tables = {};
	if (type !== 0x4F54544F && type !== 0x00010000 && type !== 0x74727565 /* true */)
		return false;
	for (var i = 0, at = 12; i < number(4, 2); i++, at += 16) {
		var table = { at: number(at + 8, 4), length: number(at + 12, 4) };
		if (!(table.at + table.length <= data.length))
			return false;
		tables[String.fromCharCode(data[at], data[at + 1], data[at + 2], data[at + 3])] = table;
	}
	if (!["head", "hhea", "maxp", "hmtx"].concat(outlines).every(function (tag) { return tables[tag] && tables[tag].length > 0; }))
		return false;
	if (!tables["loca"])
		return true;
	var size = number(tables["head"].at + 50, 2) ? 4 : 2;
	for (var place = tables["loca"].at, end = place + tables["loca"].length; place + size <= end; place += size) {
		if (number(place, size) > data.length)
			return false;
	}
	return true;
}
// The glyphs by their letters, as far as core's reader tells them (editPage adds those of the page)
function lettersOfFile(name) {
	try {
		return window["Asc"]["editor"].getDocumentRenderer().file.nativeFile["getGIDByUnicode"](name.substring(AscFonts.getEmbeddedFontPrefix().length)) || {};
	} catch (e) {
		return {};
	}
}
function substituteFont(name) {
	var map = window["Asc"]["editor"] && window["Asc"]["editor"].embeddedFontsMap;
	if (map && map[name])
		return map[name];
	if (fileFont(name))
		return fileFont(name).substitute;
	name = name.substring(AscFonts.getEmbeddedFontPrefix().length);
	var standard = STANDARD_FONTS.filter(function (font) { return font[0].test(name); })[0];
	return standard ? standard[1] : name;
}
// The name for the app: of a font of the file, the installed one like it
function shownFont(name) { return isFileFontName(name) ? substituteFont(name) : name; }
function installedFont(name) { return isFileFontName(name) && !fileFont(name) ? substituteFont(name) : name; }
(function () {
	// The viewer uses these once the file is open (afterOpen)
	var fonts = AscFonts.g_fontApplication;
	["LoadFontWithEmbed", "GetFontInfoWithEmbed"].forEach(function (method) {
		var original = fonts[method];
		fonts[method] = function (name) {
			var args = Array.prototype.slice.call(arguments);
			args[0] = installedFont(name);
			return original.apply(this, args);
		};
	});
	// A font of the file is one style, whatever the text's: its bold is another font
	var graphics = AscCommon.CNativeGraphics.prototype;
	var setFontInternal = graphics.SetFontInternal;
	graphics.SetFontInternal = function (name, size, style) {
		var font = fileFont(name);
		return font ? setFontInternal.call(this, font.drawn, size, 0) : setFontInternal.call(this, installedFont(name), size, style);
	};
	var setFont = graphics.SetFont;
	graphics.SetFont = function (font) {
		var name = font && font.FontFamily && font.FontFamily.Name, own = fileFont(name);
		if (own)
			font = { FontFamily: { Name: own.drawn, Index: -1 }, FontSize: font.FontSize, Bold: false, Italic: false };
		else if (installedFont(name) !== name)
			font = { FontFamily: { Name: installedFont(name), Index: -1 }, FontSize: font.FontSize, Bold: font.Bold, Italic: font.Italic };
		return setFont.call(this, font);
	};

	// What is saved, by the engine's name too: written with the font itself, as an installed one
	var metafile = AscCommon.CMetafile.prototype, setSavedFont = metafile.SetFont;
	metafile.SetFont = function (font) {
		var own = font && font.FontFamily && fileFont(font.FontFamily.Name), commands = AscCommon.CommandType;
		if (!own || !own.whole || !own.drawn)
			return setSavedFont.apply(this, arguments);
		if (this.m_oFont.Name !== own.drawn) {
			this.m_oFont.Name = own.drawn;
			this.Memory.WriteByte(commands.ctFontName);
			this.Memory.WriteString(own.drawn);
		}
		if (this.m_oFont.FontSize !== font.FontSize) {
			this.m_oFont.FontSize = font.FontSize;
			this.Memory.WriteByte(commands.ctFontSize);
			this.Memory.WriteDouble(font.FontSize);
		}
		if (this.m_oFont.Style !== 0) {
			this.m_oFont.Style = 0;
			this.Memory.WriteByte(commands.ctFontStyle);
			this.Memory.WriteLong(0);
		}
	};
	// Moved, while a page's text boxes and shapes are written (see moveSaved)
	var transform = metafile.transform;
	metafile.transform = function (sx, shy, shx, sy, tx, ty) {
		var move = this.eoMove, last = this.m_oTransform;
		if (!move)
			return transform.apply(this, arguments);
		last.tx += move.x;
		last.ty += move.y;
		transform.call(this, sx, shy, shx, sy, tx + move.x, ty + move.y);
		last.tx = tx;
		last.ty = ty;
	};

	// Glyphs of a font of the file, as wide as they are there
	var measurer = AscCommon.g_oTextMeasurer, byGid = measurer.GetGraphemeByGid, byUnicode = measurer.GetGraphemeByUnicode;
	measurer.GetGraphemeByGid = function (gid, name, style, code) {
		if (!fileFont(name))
			return byGid.apply(this, arguments);
		this.SetFontInternal(name, AscFonts.MEASURE_FONTSIZE, 0);
		var font = this.m_oManager.m_pFont;
		if (!font)
			return AscFonts.NO_GRAPHEME;
		var gids = font.GetStringGID();
		font.SetStringGID(true);
		var glyph = font.GetChar(gid);
		font.SetStringGID(gids);
		if (!glyph)
			return AscFonts.NO_GRAPHEME;
		AscFonts.InitGrapheme(AscCommon.FontNameMap.GetId(name), 0);
		AscFonts.AddGlyphToGrapheme(gid, glyph.fAdvanceX * 64, 0, 0, 0);
		return AscFonts.GetGrapheme({ getCount: function () { return 1; }, get: function () { return code; } });
	};
	measurer.GetGraphemeByUnicode = function (code, name, style) {
		var font = fileFont(name);
		if (font && font.letters[code])
			return this.GetGraphemeByGid(font.letters[code], name, style, code);
		return byUnicode.call(this, code, font ? substituteFont(name) : name, style);
	};
	// Letters among those of the file while a word is composed: one by one, as the ones of the file
	// are (sdkjs shapes words by the font's own table of letters, which subsets often don't have)
	var shaper = Object.getPrototypeOf(AscWord.ParagraphTextShaper), handleRun = shaper.HandleRun;
	shaper.HandleRun = function (run, start, end) {
		var name = run.Get_CompiledPr(false).GetFontInfo(AscWord.fontslot_ASCII).Name;
		if (!fileFont(name))
			return handleRun.apply(this, arguments);
		for (var pos = start; pos < end; pos++) {
			var item = run.GetElement(pos);
			if (item.IsPdfText() || !item.IsText()) {
				handleRun.call(this, run, pos, pos + 1);
				continue;
			}
			this.FlushWord();
			this.private_CheckRun(run);
			var info = this.TextPr.GetFontInfo(AscWord.fontslot_ASCII);
			var grapheme = AscCommon.g_oTextMeasurer.GetGraphemeByUnicode(item.GetCodePoint(), info.Name, info.Style);
			this.private_HandleItem(item, grapheme, AscFonts.GetGraphemeWidth(grapheme) + this.Spacing / info.Size, info.Size,
				AscWord.fontslot_ASCII, AscWord.CODEPOINT_TYPE.BASE);
		}
	};

	// Typed words: in the font of the text around them if it has their letters, else in the installed one
	["CPdfShape", "CPdfGraphicFrame", "CPdfGroupShape", "CPdfChartSpace", "CPdfSmartArt", "CPdfImage"].forEach(function (type) {
		var prototype = AscPDF[type] && AscPDF[type].prototype, enterText = prototype && prototype.EnterText;
		if (enterText)
			prototype.EnterText = function (codes) {
				var before = scannedLines(this), entered = enterFileText(this, codes) || enterText.call(this, codes);
				if (before)
					widenForTyped(this, before);
				return entered;
			};
	});
})();
// Where each line of a text box of a page made editable starts, and how wide they are together; null
// if it isn't one, or it is turned
function scannedLines(box) {
	var doc = box.GetDocument(), page = doc && doc.Viewer.file.pages[box.GetPage()], content = box.GetDocContent();
	var xfrm = box.IsShape() && !box.group && box.getXfrm();
	if (!page || !page.isRecognized || !content || !xfrm || xfrm.rot)
		return null;
	box.Recalculate();
	var lines = { starts: [], width: 0, isLeft: true, justified: [] };
	content.Content.forEach(function (paragraph, index) {
		// Justified ones too, as scanned pages have most, if to the left they look the same: no line is stretched
		var isJustified = paragraph.GetParagraphAlign() === AscCommon.align_Justify;
		if (isJustified)
			lines.justified.push(paragraph);
		lines.isLeft = lines.isLeft && (paragraph.GetParagraphAlign() === AscCommon.align_Left || isJustified &&
			paragraph.Lines.slice(0, -1).every(function (line) { return line.Ranges.every(function (range) { return range.XEnd - range.X - range.W < 0.5; }); }));
		paragraph.Lines.forEach(function (line, number) {
			var start = paragraph.Get_StartRangePos2(number, 0), place = [index];
			for (var depth = 0; depth <= start.GetDepth(); depth++)
				place.push(start.Get(depth));
			lines.starts.push(place.join("."));
			line.Ranges.forEach(function (range) { lines.width += range.W; });
		});
	});
	return lines;
}
// A text box of the file is just as wide as its text: what is typed at the end of a line makes it
// wider instead of going down over what is below, up to the edge of the page or the text beside it,
// if that leaves the other lines as they are. In the action that typed it: both are undone at once
function widenForTyped(box, before) {
	var after = scannedLines(box);
	if (!before.isLeft || !after || after.starts.length <= before.starts.length)
		return;
	var doc = box.GetDocument(), page = doc.Viewer.file.pages[box.GetPage()], xfrm = box.getXfrm();
	var width = xfrm.extX, right = xfrm.offX + width, limit = page.W * 25.4 / page.Dpi;
	(doc.GetPageInfo(box.GetPage()).drawings || []).forEach(function (other) {
		if (other !== box && other.IsShape() && other.GetDocContent() && other.x >= right - 1 && other.y < box.y + box.extY && other.y + other.extY > box.y)
			limit = Math.min(limit, other.x);
	});
	// And room for some letters more
	var wider = Math.min(limit - xfrm.offX, width + after.width - before.width + 5);
	if (wider <= width)
		return;
	function align(value) { before.justified.forEach(function (paragraph) { paragraph.SetParagraphAlign(value); }); }
	xfrm.setExtX(wider);
	align(AscCommon.align_Left);
	box.SetNeedRecalc(true);
	if (scannedLines(box).starts.join() !== before.starts.join()) {
		xfrm.setExtX(width);
		align(AscCommon.align_Justify);
		box.SetNeedRecalc(true);
	}
}
// Types into text in a font of the file; false if it isn't in one
function enterFileText(drawing, codes) {
	var doc = drawing.GetDocument(), content = drawing.GetDocContent(), paragraph = content && content.GetCurrentParagraph();
	if (!doc || !paragraph)
		return false;
	function currentRun() {
		return paragraph.GetElement(paragraph.IsSelectionUse() ? Math.min(paragraph.Selection.StartPos, paragraph.Selection.EndPos) : paragraph.CurPos.ContentPos);
	}
	var run = currentRun(), textPr = run && run.GetDirectTextPr && run.GetDirectTextPr(), name = textPr && textPr.GetFontFamily(), font = fileFont(name);
	if (!font)
		return false;
	var controller = doc.GetController(), size = run.Get_CompiledPr(false).FontSize || 10;
	var known = codes.every(function (code) { return font.letters[code] || AscCommon.IsSpace(code); });
	codes.forEach(function (code) {
		var isSpace = AscCommon.IsSpace(code), item;
		if (known) {
			var width = AscFonts.GetGraphemeWidth(AscCommon.g_oTextMeasurer.GetGraphemeByUnicode(code, name, 0)) * size;
			item = new (isSpace ? AscWord.CPdfRunSpace : AscWord.CPdfRunText)(font.letters[code] || 0, code, width, size);
		} else {
			item = isSpace ? new AscWord.CRunSpace(code) : new AscWord.CRunText(code);
		}
		controller.paragraphAdd(item, false);
	});
	if (!known) {
		// These letters become a run of their own (as CPdfDrawingPrototype.EnterText does it)
		run = currentRun();
		var changed = textPr.Copy();
		changed.RFonts.SetAll(substituteFont(name), -1);
		run.State.Selection.Use = true;
		run.State.Selection.StartPos = run.State.ContentPos - codes.length;
		run.State.Selection.EndPos = run.State.ContentPos;
		paragraph.Selection.Use = true;
		paragraph.Selection.StartPos = paragraph.CurPos.ContentPos;
		paragraph.Selection.EndPos = paragraph.CurPos.ContentPos;
		paragraph.Apply_TextPr(changed);
		// Typing goes on after them
		var place = paragraph.Selection.EndPos;
		paragraph.RemoveSelection();
		paragraph.CurPos.ContentPos = place;
		paragraph.GetElement(place).MoveCursorToEndPos(false);
	}
	return true;
}

// Their pictures come as data URLs, which the web editor gives the server to store with the
// document (sendImgUrls). Here they become files of the images directory, as the app's
// pictures are (see engine.js' imageFile): core's PDF writer draws a picture used twice once.
(function () {
	var sendImgUrls = AscCommon.sendImgUrls;
	AscCommon.sendImgUrls = function (api, images, callback) {
		var isData = function (url) { return typeof url === "string" && url.indexOf("data:") === 0; };
		if (!images.length || !images.every(isData))
			return sendImgUrls.apply(this, arguments);
		var names = images.map(function (url) { return imageFile(url); });
		// As sdkjs' native path gives them (ResetNewUrls takes the name from the path)
		function finish(uploaded) {
			callback(uploaded.map(function (name) { return { "url": name, "path": "media/" + name }; }));
		}
		// While co-editing the others get them from the Document Server: the app uploads them
		// first (imageUploads, finishImageUploads) while sdkjs waits, as the web editor's does
		if (window["eoCoState"] && window["eoCoState"].socket)
			pendingUploads.push({ names: names, finish: finish });
		else
			finish(names);
	};
})();
var pendingUploads = [];

// The web editor outlines their text boxes without fill as a hint while editing: here they
// are drawn as in the file (the app frames the selected one)
AscPDF.CPdfShape.prototype.ShouldDrawImaginaryBorder = function () { return false; };

// sdkjs can't write spaces to sign (WriteToBinary), which it tried with those that nobody signed as they
// have no appearance: nothing of the file was saved then. They stay in the file as they are
AscPDF.CSignatureField.prototype.IsNeedWriteOnSave = function () { return false; };

// An annotation that sdkjs can't read (some that other programs draw) kept the whole PDF from opening:
// it goes without it, which stays in the file
(function () {
	var pdf = AscPDF.CPDFDoc.prototype, add = pdf.private_AddAnnotsByInfo;
	pdf.private_AddAnnotsByInfo = function (infos, offset) {
		var doc = this, viewer = this.Viewer, lists = [this.annots].concat(viewer.pagesInfo.pages.map(function (page) { return page.annots; }));
		var before = lists.map(function (list) { return list ? list.length : 0; });
		function read(some) {
			try {
				return add.call(doc, some, offset);
			} catch (error) {
				viewer.IsOpenAnnotsInProgress = false;
				lists.forEach(function (list, i) {
					if (list)
						list.length = before[i];
				});
				return null;
			}
		}
		var all = read(infos);
		if (all)
			return all;
		// One by one, each with its replies
		function isReply(info) { return info["RefTo"] != null && info["type"] === AscPDF.ANNOTATIONS_TYPES.Text; }
		return infos.reduce(function (found, info) {
			before = lists.map(function (list) { return list ? list.length : 0; });
			var number = info["AP"] && info["AP"]["i"];
			return isReply(info) ? found : found.concat(read([info].concat(infos.filter(function (other) { return isReply(other) && other["RefTo"] === number; }))) || []);
		}, []);
	};
})();

// ---------------------------------------------------------------------------------

window["eoOpenPdf"] = function () {
	var file = window["eoPdfFile"];
	// The engine's reader of the file (Document::OpenPdf)
	var drawingFile = window["g_native_drawing_file"] = CreateEmbedObject("CDrawingFileEmbed");
	if (drawingFile["GetType"]() === -1) {
		window["eoPdfError"] = -1;
		return;
	}
	readPageText();

	// Objects are numbered as the web editors number them (co-editing names objects by id):
	// from 0 until the user is known, the table of objects first (see engine.js, ID_START), which
	// the new editor numbers again (_onEndLoadSdk), 1
	AscCommon.g_oTableId.Clear();
	AscCommon.g_oIdCounter.Clear();

	// The PDF editor's co-editing, instead of the blank document's (initCollaborativeEditing
	// keeps one that exists)
	AscCommon.CollaborativeEditing = new AscPDF.CPDFCollaborativeEditing();
	// As doctrenderer's NativeCreateApi creates it for "pdf" (docbuilder's native object says "document")
	var api = new window["Asc"]["PDFEditorApi"]({});
	// The editor sdkjs works with, instead of the blank document's
	window["Asc"]["editor"] = window["editor"] = api;
	// Where the open starts numbering: co-editing opens the server's file from here again
	window["eoPdfIdStart"] = AscCommon.g_oIdCounter.m_nIdCounterLoad;
	api["asc_nativeOpenFile"](undefined, undefined);
	stopPainting(api.DocumentRenderer);
	// The engine starts again on the server's file (co-editing, see engine.js' restartEngine)
	window["eoStartEngine"] = function () { pdfEngine(api); };
	pdfEngine(api);
};

// Opens path again in the PDF editor as the first open did (the same ids: the web editor's): a
// new viewer and document on the file
function reopenPdf(api, path) {
	var file = window["eoPdfFile"];
	var counter = AscCommon.g_oIdCounter;
	var userId = counter.m_sUserId;
	var user = api.User;
	// The table of objects keeps its id (changes that add objects are addressed to it). Not with
	// Clear, which adds the table again with a change that can't be recorded (it throws while
	// the history is on, and the open after it doesn't happen)
	var table = AscCommon.g_oTableId;
	table.m_aPairs = {};
	table.m_bTurnOff = false;
	table.m_aPairs[table.Id] = table;
	counter.Clear();
	counter.m_nIdCounterLoad = window["eoPdfIdStart"];

	api.DocumentRenderer.close();
	api.DocumentRenderer = null;
	file["path"] = path;
	api["asc_nativeOpenFile"](undefined, undefined);
	stopPainting(api.DocumentRenderer);
	counter.Set_Load(false);
	if (userId !== null)
		counter.Set_UserId(userId);
	api.User = user;
	return true;
}

// The viewer paints its canvas on a timer of its own (every 40 ms): the engine draws tiles instead
function stopPainting(viewer) {
	viewer.timer = viewer.timerSync = viewer.timerAnimation = function () {};
	viewer._paint = function () { return false; };
	viewer.isRepaint = false;
}

function pdfEngine(api) {
	var viewer = api.DocumentRenderer;
	var doc = api.getPDFDoc();
	var drawingDocument = api.WordControl.m_oDrawingDocument;
	// Previews of fills in the web editor's panels
	["DrawImageTextureFillShape", "DrawImageTextureFillTextArt"].forEach(function (name) {
		if (!drawingDocument[name])
			drawingDocument[name] = function () {};
	});
	// A field's fonts load at once here (the font loader reads files), but sdkjs answers "not
	// loaded" and relies on the callback to do it again: getTextController has none, so the
	// letter typed after a drawing asked for more fonts was dropped. Loaded is loaded.
	var checkFieldFont = doc.checkFieldFont;
	doc.checkFieldFont = function (field, callback) {
		var loading = true, loadedNow = false;
		var loaded = checkFieldFont.call(this, field, function () {
			if (loading)
				loadedNow = true;
			else if (callback)
				callback();
		});
		loading = false;
		return loaded || loadedNow;
	};
	var native = window["native"];
	var engine = window["eoEngine"] = {};
	// What the app opened: sdkjs' PDF editor (EditorDocument.isPdf)
	engine["kind"] = "pdf";

	var resources = {
		"isResourcesObject": true,
		"fontsDirectory": native["GetFontsDirectory"](),
		"imagesDirectory": native["GetImagesPath"]()
	};

	// ---------------------------------------------------------------------------------
	// The viewer: a fixed layout, all pages "visible", painting replaced (the engine draws
	// tiles; the pages sdkjs would paint again are reported as dirty)

	var state = {
		"cursor": null, "selection": [], "drawings": [], "dirtyPages": {}, "layoutChanged": false,
		"layoutPending": false, "currentPage": -1, "modified": false, "error": null, "interface": {}
	};

	function layout() {
		// Core's reader gives the sizes of turned pages (/Rotate) turned, the web editor's (WASM)
		// as in the file: sdkjs turns them. Its objects are placed on the page as in the file.
		// eoRotate: the rotation core's reader draws a page with
		viewer.file.pages.forEach(function (info) {
			if (info.eoRotate !== undefined)
				return;
			info.eoRotate = info.originIndex === undefined ? 0 : info.Rotate || 0;
			if (info.eoRotate % 180) {
				var width = info.W;
				info.W = info.H;
				info.H = width;
			}
		});
		viewer.zoom = VIEWER_ZOOM;
		viewer.offsetTop = 0;
		viewer.recalculatePlaces();
		viewer.width = viewer.documentWidth;
		viewer.height = viewer.documentHeight;
		viewer.scrollX = viewer.scrollY = 0;
		viewer.x = viewer.y = 0;
		viewer.startVisiblePage = 0;
		viewer.endVisiblePage = viewer.file.pages.length - 1;
		viewer.updatePageDetector();
		// The pages' places for the drawing document: taps into text boxes convert their points
		// with them (UpdateCursorType); the viewer updates them as it scrolls, which it doesn't here
		viewer.UpdateDrDocDrawingPages();
		doc.UpdatePagesTransform();
		// sdkjs sets it while painting the visible pages (not here: the app sets it as pages come
		// into view); deleting and locks need one from the start, the viewer starts with -1
		viewer.currentPage = Math.max(0, Math.min(viewer.currentPage | 0, viewer.file.pages.length - 1));
		state["layoutChanged"] = true;
	}

	stopPainting(viewer);
	viewer.paint = function (onRepaint, onAfterPaint) {
		if (onRepaint)
			onRepaint();
		if (onAfterPaint)
			onAfterPaint();
	};
	viewer.onUpdateOverlay = function () {};
	viewer.onUpdatePages = function () { allPagesChanged(); };
	viewer.setCursorType = function () {};
	viewer.showTextMessage = function () {};
	viewer.checkVisiblePages = function () {};
	viewer.resize = function () { layout(); };
	viewer.scrollToXY = function () {};
	// Places in the file the app shows (links, the contents)
	viewer.navigateToPage = function (page, y) {
		state["navigate"] = { "page": page, "y": (y || 0) * PT_TO_MM };
	};
	// Input waits for a repaint in a browser; here pages are drawn when the app asks
	viewer.canInteract = function () { return false !== api.canInteract; };
	// The current search match, shown as the selection (the viewer scrolls to it)
	var searchMatch = [];
	viewer.ToSearchResult = function () {
		searchMatch = (viewer.CurrentSearchNavi || []).map(function (navi) {
			var points = [], turned = rotation(navi.PageNum, false) !== 0, transform = navi.Transform, places = corners(navi);
			[places[0], places[1], places[3], places[2]].forEach(function (corner) {
				var left = corner[0], top = corner[1];
				var x = transform ? transform.TransformPointX(left, top) : left, y = transform ? transform.TransformPointY(left, top) : top;
				points = points.concat(turned ? fromPage(navi.PageNum, x / PT_TO_MM, y / PT_TO_MM) : [x, y]);
			});
			return { "page": navi.PageNum, "points": points };
		});
	};
	viewer.thumbnails = null;
	viewer.MouseHandObject = null;
	// Form fields are filled, as in the web editor's viewer: while sdkjs can edit, its PDF editor
	// designs them instead (IsEditFieldsMode: taps select and move them, their names are drawn).
	// Annotations, text boxes, pictures, shapes and pages are edited all the same.
	api.asc_setRestriction(Asc.c_oAscRestrictionType.OnlyForms);
	viewer.initPaintDone = true;
	drawingDocument.CanvasHitContext = createHitContext();
	AscCommon.CNativeGraphics.prototype.RemoveLastClip = function () { this.RemoveClipRect(); };
	layout();

	function allPagesChanged() {
		for (var i = 0; i < viewer.file.pages.length; ++i)
			state["dirtyPages"][i] = true;
	}

	// Pages sdkjs would paint again
	function collectDirtyPages() {
		viewer.pagesInfo.pages.forEach(function (info, index) {
			if (info.needRedrawAnnots || info.needRedrawForms || info.needRedrawDrawings || info.needRedrawMarkups) {
				state["dirtyPages"][index] = true;
				info.needRedrawAnnots = info.needRedrawForms = info.needRedrawDrawings = info.needRedrawMarkups = false;
			}
		});
	}

	// Page millimeters (as drawn, rotated) to the viewer's pixels and back
	function pixelsPerMm() {
		return 96 * VIEWER_ZOOM / 25.4;
	}
	function pageOrigin(page) {
		var drawingPage = viewer.drawingPages[page];
		var landscape = viewer.isLandscapePage(page);
		var width = landscape ? drawingPage.H : drawingPage.W;
		return [(viewer.width >> 1) - (width >> 1), drawingPage.Y - viewer.scrollY];
	}
	function toViewer(page, x, y) {
		var origin = pageOrigin(page);
		return [origin[0] + x * pixelsPerMm(), origin[1] + y * pixelsPerMm()];
	}
	// A point of a page in points (as in the file) to page millimeters as drawn
	function fromPage(page, x, y) {
		var invert = doc.pagesTransform[page].invert;
		var origin = pageOrigin(page);
		return [(invert.TransformPointX(x, y) - origin[0]) / pixelsPerMm(), (invert.TransformPointY(x, y) - origin[1]) / pixelsPerMm()];
	}

	// A page's rotation, 0, 90, 180 or 270 degrees clockwise: of the file and the editor's
	// (rotatePage), or only what the editor added (as core's reader draws the page)
	function rotation(page, added) {
		var info = viewer.file.pages[page];
		return info ? ((viewer.getPageRotate(page) - (added ? info.eoRotate || 0 : 0)) % 360 + 360) % 360 : 0;
	}
	// The page's size (mm) as drawn, or unrotated (as sdkjs places its objects)
	function pageSize(page, unrotated) {
		var info = viewer.file.pages[page];
		var width = info.W * 25.4 / info.Dpi, height = info.H * 25.4 / info.Dpi;
		return !unrotated && rotation(page) % 180 ? [height, width] : [width, height];
	}

	// ---------------------------------------------------------------------------------
	// Pages and tiles

	engine["getPageCount"] = function () { return viewer.file.pages.length; };
	engine["getPageWidth"] = function (page) { return pageSize(page)[0]; };
	engine["getPageHeight"] = function (page) { return pageSize(page)[1]; };
	// The page in the file the engine draws under sdkjs' objects: -1 for a page added in the
	// editor or one whose text was made editable (sdkjs draws its content)
	// The page the app shows: searching starts there, text boxes go there
	engine["setCurrentPage"] = function (page) {
		if (page >= 0 && page < viewer.file.pages.length)
			viewer.currentPage = page;
	};
	// Document::RenderTile draws the page from the file and sdkjs' objects unrotated, then turns
	// them: the page by the rotation the editor added, the objects by all
	engine["pageRotation"] = function (page) { return rotation(page, true); };
	engine["objectRotation"] = function (page) { return rotation(page, false); };
	engine["pageOrigin"] = function (page) {
		var info = viewer.file.pages[page];
		return !info || info.originIndex === undefined || info.isRecognized ? -1 : info.originIndex;
	};
	// The same also for a page whose text was made editable: its signatures and stamps are still
	// drawn from there
	engine["fileOrigin"] = function (page) {
		var info = viewer.file.pages[page];
		return !info || info.originIndex === undefined ? -1 : info.originIndex;
	};

	// What sdkjs draws by its picture in the file while it isn't changed (signatures, stamps, fields
	// that aren't of a form), by its number there: the engine draws those
	// (DrawingDocument::DrawFields), as this build has no pixels
	function isPicture(object) {
		return (!object.IsStamp || object.IsStamp()) && object.IsNeedDrawFromStream() && object.GetApIdx() >= 0;
	}
	function pictures(objects) {
		return (objects || []).filter(function (object) {
			return isPicture(object) && !object.IsHidden();
		}).map(function (object) { return object.GetApIdx(); }).join(" ");
	}
	engine["pictureFields"] = function (page) { return pictures((viewer.pagesInfo.pages[page] || {}).fields); };
	// Stamps: where they are (left, top, right, bottom in ten thousandths of the page, turned as in
	// the file), which core's reader draws with the page (its picture of one alone is for the web's)
	engine["stampAreas"] = function (page) {
		var turned = (viewer.file.pages[page] || {}).eoRotate || 0, areas = [];
		((viewer.pagesInfo.pages[page] || {}).annots || []).forEach(function (annot) {
			if (!annot.IsStamp() || !isPicture(annot) || annot.IsHidden())
				return;
			var rect = annot.GetRect(), width = viewer.file.getPageWidth(page), height = viewer.file.getPageHeight(page);
			var corners = [[rect[0] / width, rect[1] / height], [rect[2] / width, rect[3] / height]].map(function (at) {
				return turned === 90 ? [1 - at[1], at[0]] : turned === 180 ? [1 - at[0], 1 - at[1]] : turned === 270 ? [at[1], 1 - at[0]] : at;
			});
			areas.push(Math.min(corners[0][0], corners[1][0]), Math.min(corners[0][1], corners[1][1]),
				Math.max(corners[0][0], corners[1][0]), Math.max(corners[0][1], corners[1][1]));
		});
		return areas.map(function (part) { return Math.round(part * 10000); }).join(" ");
	};
	[AscPDF.CBaseField, AscPDF.CAnnotationBase].forEach(function (type) {
		type.prototype.GetOriginView = function () { return null; };
	});

	engine["tile"] = null;
	engine["beginTile"] = function () {
		engine["tile"] = new AscCommon.CNativeGraphics();
	};

	// Draws sdkjs' objects over the area (x, y, width, height) of the page rendered at
	// pageWidth x pageHeight pixels, as CHtmlPage.GetPrintPage does; unrotated (pageRotation)
	engine["drawTile"] = function (page, pageWidth, pageHeight, x, y, width, height) {
		var size = pageSize(page, true);
		var mmPerPixelX = size[0] / pageWidth;
		var mmPerPixelY = size[1] / pageHeight;
		var g = engine["tile"];
		g.width = width;
		g.height = height;
		g.create(resources, width, height, width * mmPerPixelX, height * mmPerPixelY);
		g.CoordTransformOffset(-x, -y);
		g.transform(1, 0, 0, 1, 0, 0);
		g.setEndGlobalAlphaColor(255, 255, 255);
		// Some objects keep their size on screen (1 / zoom: the icons of notes): their size at 100 %
		viewer.zoom = 1;
		try {
			drawObjects(page, g);
		} finally {
			viewer.zoom = VIEWER_ZOOM;
			g.Native["Destroy"]();
			engine["tile"] = null;
		}
	};

	function drawObjects(page, g) {
		var info = viewer.pagesInfo.pages[page];
		if (!info)
			return;
		var file = viewer.file;
		var widthPt = file.getPageWidth(page), heightPt = file.getPageHeight(page);
		var pdfGraphics = new AscPDF.CPDFGraphics();
		pdfGraphics.Init(new NativeCanvas(g, PT_TO_MM / ANNOTATION_SCALE), widthPt * ANNOTATION_SCALE, heightPt * ANNOTATION_SCALE, widthPt, heightPt);
		pdfGraphics.SetCurPage(page);
		function each(list, draw) {
			(list || []).forEach(function (item) {
				try {
					draw(item);
				} catch (e) {
					console.log("pdf: drawing " + e + "\n" + e.stack);
				}
			});
		}
		each(blackedOut(file.pages[page]), function (mark) {
			g.b_color1(mark.color[0], mark.color[1], mark.color[2], 255);
			g._s();
			[0, 2, 6, 4].forEach(function (corner) {
				g[corner ? "_l" : "_m"](mark.quad[corner] * PT_TO_MM, mark.quad[corner + 1] * PT_TO_MM);
			});
			g._z();
			g.df();
		});
		each(info.drawings, function (drawing) { drawing.Draw(g); });
		// Annotations from their properties (in a browser the unchanged ones are pictures of
		// their appearance streams; here only stamps are, see stampAreas)
		each(info.annots, function (annot) {
			if (annot.IsTextMarkup())
				annot.Draw(pdfGraphics);
		});
		each(info.annots, function (annot) {
			if (!annot.IsTextMarkup() && !annot.IsHidden() && !(annot.IsStamp() && isPicture(annot)))
				annot.Draw(pdfGraphics, g);
		});
		each(info.fields, function (field) { field.DrawOnPage(pdfGraphics, g, page); });
	}

	// ---------------------------------------------------------------------------------
	// State

	var cursorVisible = false;
	var cursorPosition = null;
	function updateCursor() {
		if (!cursorVisible || !cursorPosition) {
			state["cursor"] = null;
			return;
		}
		var height = drawingDocument.m_dTargetSize;
		var matrix = drawingDocument.TextMatrix;
		function point(px, py) {
			return matrix ? [matrix.TransformPointX(px, py), matrix.TransformPointY(px, py)] : [px, py];
		}
		var top = point(cursorPosition.x, cursorPosition.y);
		var bottom = point(cursorPosition.x, cursorPosition.y + height);
		state["cursor"] = { "page": cursorPosition.page, "x1": top[0], "y1": top[1], "x2": bottom[0], "y2": bottom[1] };
	}
	function wrap(name, after) {
		var original = drawingDocument[name];
		if (!original)
			return;
		drawingDocument[name] = function () {
			var result = original.apply(this, arguments);
			after.apply(null, arguments);
			return result;
		};
	}
	wrap("UpdateTarget", function (x, y, page) {
		cursorPosition = { x: x, y: y, page: page };
		updateCursor();
	});
	wrap("SetTargetSize", updateCursor);
	wrap("UpdateTargetTransform", updateCursor);
	// Shown: TargetShow (as in the document editor), TargetStart (the PDF editor's)
	["TargetShow", "TargetStart"].forEach(function (name) {
		wrap(name, function () {
			cursorVisible = true;
			updateCursor();
		});
	});
	wrap("TargetEnd", function () {
		cursorVisible = false;
		updateCursor();
	});

	// Selected text of the file: quads in points (left top, right top, left bottom, right bottom)
	function textSelection() {
		if (doc.activeDrawing || !viewer.file.isSelectionUse())
			return [];
		var areas = [];
		viewer.file.getSelectionQuads().forEach(function (pageQuads) {
			pageQuads.quads.forEach(function (quad) {
				var points = [];
				[[quad[0], quad[1]], [quad[2], quad[3]], [quad[6], quad[7]], [quad[4], quad[5]]].forEach(function (corner) {
					points = points.concat(fromPage(pageQuads.page, corner[0], corner[1]));
				});
				areas.push({ "page": pageQuads.page, "points": points });
			});
		});
		return areas;
	}

	// Text selected in a text box, a free text annotation or a field: drawn by sdkjs as rectangles
	var editSelection = [];
	var selectionPage = 0;
	drawingDocument["AddPageSelection"] = function (page, x, y, w, h) {
		var matrix = drawingDocument.TextMatrix;
		var points = [];
		[[x, y], [x + w, y], [x + w, y + h], [x, y + h]].forEach(function (corner) {
			points.push(matrix ? matrix.TransformPointX(corner[0], corner[1]) : corner[0],
				matrix ? matrix.TransformPointY(corner[0], corner[1]) : corner[1]);
		});
		editSelection.push({ "page": typeof page === "number" ? page : selectionPage, "points": points });
	};
	function textBoxSelection() {
		editSelection = [];
		var object = doc.GetActiveObject && doc.GetActiveObject();
		var content = object && object.GetDocContent && object.GetDocContent();
		if (!content || !content.IsSelectionUse() || content.IsSelectionEmpty())
			return [];
		selectionPage = object.GetPage();
		var textMatrix = drawingDocument.TextMatrix;
		try {
			// Text boxes: in their text's transform, as the other editors' controllers draw it
			// (drawTextSelection, which the PDF editor's hasn't)
			if (object.IsDrawing && object.IsDrawing())
				drawingDocument.UpdateTargetTransform(object.transformText || null);
			content.DrawSelectionOnPage(0);
		} catch (e) {
			console.log("pdf: selection " + e);
		}
		drawingDocument.TextMatrix = textMatrix;
		return editSelection;
	}

	function selectedDrawings() {
		var controller = doc.GetController();
		if (!controller || controller.getTargetDocContent())
			return [];
		return controller.getSelectedArray().map(function (drawing) {
			// Laid out when drawn in a browser; their frames are needed now
			if (drawing.IsNeedRecalc && drawing.IsNeedRecalc())
				drawing.Recalculate();
			return { drawing: drawing, page: drawing.GetPage ? drawing.GetPage() : 0 };
		});
	}

	// Frames of the selected objects: shapes (pictures, shape annotations) as in the other
	// editors; other annotations (notes, markups) by their rectangle, without handles
	function drawingFrames() {
		var selected = selectedDrawings();
		var shapes = selected.filter(function (item) { return item.drawing.transform; });
		var frames = drawingStates(shapes, doc.GetController());
		selected.forEach(function (item) {
			if (item.drawing.transform || !item.drawing.GetRect)
				return;
			var rect = item.drawing.GetRect();
			var points = [];
			[[rect[0], rect[1]], [rect[2], rect[1]], [rect[2], rect[3]], [rect[0], rect[3]]].forEach(function (corner) {
				points = points.concat(fromPage(item.page, corner[0], corner[1]));
			});
			frames.push({ "page": item.page, "points": points, "canMove": true, "canResize": false });
		});
		return frames;
	}

	["asc_onBold", "asc_onItalic", "asc_onUnderline", "asc_onPrAlign", "asc_onCanUndo", "asc_onCanRedo",
		"asc_onDocumentModifiedChanged"].forEach(function (name) {
		api.asc_registerCallback(name, function (value) {
			state["interface"][name.substring("asc_on".length)] = value;
		});
	});
	api.asc_registerCallback("asc_onHyperlinkClick", function (url) {
		state["openUrl"] = url;
	});

	// As in documents: another view shows the PDF from now on
	engine["showAgain"] = function () {
		engine["finishComposingText"]();
		state["layoutChanged"] = true;
	};

	engine["reportError"] = function (e) {
		state["error"] = String(e) + (e && e.stack ? "\n" + e.stack : "");
	};

	// Text typed into a text box reaches the others once it leaves the box: Blur stores it in
	// the annotation (a change). While sdkjs waits for the server's locks that is refused and
	// the text would stay here: such boxes are stored again once the locks are there
	var pendingTextBoxes = [];
	var freeText = AscPDF.CAnnotationFreeText.prototype;
	if (!freeText.eoBlur) {
		freeText.eoBlur = freeText.Blur;
		freeText.Blur = function () {
			if (this.IsInTextBox() && AscCommon.CollaborativeEditing.Get_GlobalLock() && freeText.eoPending)
				freeText.eoPending.push(this);
			return freeText.eoBlur.apply(this, arguments);
		};
	}
	freeText.eoPending = pendingTextBoxes;
	function storePendingTextBoxes() {
		if (pendingTextBoxes.length === 0 || AscCommon.CollaborativeEditing.Get_GlobalLock())
			return;
		pendingTextBoxes.splice(0).forEach(function (box) {
			if (box.IsInTextBox() || doc.annots.indexOf(box) < 0)
				return;
			// Blur stores only the text of a box being edited
			box.isInTextBox = true;
			box.Blur();
		});
	}

	var shownAnnot = null;
	engine["getState"] = function () {
		storePendingTextBoxes();
		// The cursor, as the viewer places it when it paints (see stopPainting), in text laid
		// out as when it is drawn
		var textController = doc.getTextController();
		if (textController && textController.IsNeedRecalc && textController.IsNeedRecalc() && textController.Recalculate)
			textController.Recalculate();
		viewer._checkTargetUpdate();
		// The cursor in a text box: the viewer places it when it draws its overlay (see stopPainting)
		var editedBox = textDrawing() && doc.GetController().getTargetDocContent() ? textDrawing() : null;
		if (editedBox)
			editedBox.updateSelectionState();
		collectDirtyPages();
		state["selection"] = textSelection().concat(textBoxSelection(), search ? searchMatch : []);
		state["drawings"] = drawingFrames();
		// The frame of the text box whose text is edited, as the web editor outlines it
		state["textFrame"] = editedBox && editedBox.transform
			? { "page": editedBox.GetPage(), "points": drawingFrame(editedBox.transform, editedBox.extX, editedBox.extY) } : null;
		state["modified"] = api.isDocumentModified();
		state["interface"]["CanUndo"] = doc.History.Can_Undo();
		state["interface"]["CanRedo"] = doc.History.Can_Redo();
		state["layoutPending"] = false;
		state["currentPage"] = -1;
		state["pdf"] = pdfState();
		// The comment of an annotation just selected, reported once as the other editors report theirs
		var annot = doc.mouseDownAnnot;
		var commented = annot && annot.GetAscCommentData && annot.GetAscCommentData() ? String(annot.GetId()) : null;
		state["shownComments"] = commented && commented !== shownAnnot ? [commented] : [];
		shownAnnot = commented;
		state["coEditing"] = engine["coEditingState"] ? engine["coEditingState"]() : null;
		try {
			state["format"] = formatState();
		} catch (e) {
			state["format"] = {};
		}
		var result = JSON.stringify(state);
		state["dirtyPages"] = {};
		state["layoutChanged"] = false;
		state["error"] = null;
		state["openUrl"] = null;
		state["navigate"] = null;
		return result;
	};

	// The PDF editor's own part of the state: the tool, what is selected
	function pdfState() {
		var annot = doc.mouseDownAnnot;
		return {
			"ink": api.isInkDrawerOn(),
			// The pen erases ink (startInkEraser)
			"inkEraser": api.isEraseInkMode(),
			// Form fields are selected, moved and added instead of filled (setFormDesignMode)
			"formDesign": formDesignMode,
			// The combo box or list box being filled: its options to choose from (selectFieldOption)
			"field": choiceField(),
			"annotation": annot ? { "id": annot.GetId(), "type": annot.GetType(), "comment": !!annot.GetContents() } : null,
			"textSelected": viewer.file.isSelectionUse() && !doc.activeDrawing,
			// A text box or its text: the text's formatting applies (formatState)
			"textBox": !!textDrawing(),
			// The current page's text can be made editable (editPage)
			"canEditPage": engine["canEditPage"](viewer.currentPage),
			// Pictures, shapes or text boxes are selected (not annotations): shapeCommands apply
			"drawing": selectedShapes().length > 0,
			// Marked to be redacted, and not applied yet
			"redactions": pendingRedactions().length
		};
	}

	function choiceField() {
		var field = doc.activeForm;
		var types = AscPDF.FIELD_TYPES;
		if (!field || field.IsReadOnly() || (field.GetType() !== types.combobox && field.GetType() !== types.listbox))
			return null;
		var page = field.GetPage(), rect = field.GetRect();
		var corner1 = fromPage(page, rect[0], rect[1]), corner2 = fromPage(page, rect[2], rect[3]);
		var selected = field.GetCurIdxs();
		return {
			"id": String(field.GetId()), "type": field.GetType() === types.combobox ? "comboBox" : "listBox", "page": page,
			"x": Math.min(corner1[0], corner2[0]), "y": Math.min(corner1[1], corner2[1]),
			"width": Math.abs(corner2[0] - corner1[0]), "height": Math.abs(corner2[1] - corner1[1]),
			// Options are texts, or [text, export value]
			"options": field.GetOptions().map(function (option) { return String(Array.isArray(option) ? option[0] : option); }),
			"selected": Array.isArray(selected) ? selected : [selected]
		};
	}

	engine["tick"] = runTimers;

	// ---------------------------------------------------------------------------------
	// Input, as CHtmlPage's mouse handlers pass it on (without the browser parts)

	var readText = viewer.file.getText;
	viewer.file.getText = function (originIndex) {
		var info = pageOf(originIndex);
		return textWithout(blackedOut(info).map(function (mark) { return mark.quad; }), textAsInFile(info, readText.call(this, originIndex)));
	};
	function pageOf(originIndex) {
		return viewer.file.pages.filter(function (page) { return page.originIndex === originIndex; })[0];
	}
	// Pages turned in the file: core's reader takes the marks that were applied for places of the page
	// as it's seen, and covers and leaves out others until the file is saved, which deletes what is
	// under them. It doesn't get them: drawObjects covers them, and getText leaves their text out.
	var reader = viewer.file.nativeFile, redactPage = reader["RedactPage"], undoRedact = reader["UndoRedact"], redacted = [];
	reader["RedactPage"] = function (originIndex) {
		redacted.push(!(pageOf(originIndex) || {}).eoRotate);
		return redacted[redacted.length - 1] ? redactPage.apply(this, arguments) : true;
	};
	reader["UndoRedact"] = function () { return redacted.pop() === false || undoRedact.call(this); };
	// What was blacked out on one of those: [{quad, color}]
	function blackedOut(info) {
		var marks = [], page = info && info.eoRotate ? viewer.pagesInfo.pages[viewer.file.pages.indexOf(info)] : null;
		if (page) doc.appliedRedactsData.forEach(function (applied) {
			if (applied.pageId !== page.GetId())
				return;
			var colors = new DataView(applied.binary.buffer, applied.binary.byteOffset, applied.binary.byteLength);
			for (var i = 0; i + 8 <= applied.quads.length; i += 8)
				marks.push({ quad: applied.quads.slice(i, i + 8), color: [0, 4, 8].map(function (part) { return colors.getInt32(i / 8 * 12 + part, true); }) });
		});
		return marks;
	}
	// The text of a page, which the viewer reads for the pages it paints
	function loadText(page) {
		var info = viewer.file.pages[page];
		if (info && info.text === null && info.originIndex !== undefined)
			info.text = viewer.file.getText(info.originIndex);
	}

	var lastPoint = { page: 0, x: 10, y: 10 };
	// The word being composed stays where it was typed when something else gets the typing
	function finishComposing() {
		if (api.compositeInput)
			engine["finishComposingText"]();
	}

	engine["mouse"] = function (type, page, x, y, clickCount, addToSelection, extend) {
		finishComposing();
		loadText(page);
		var p = toViewer(page, x, y);
		var e = mouseEvent(type, clickCount, addToSelection, extend);
		var global = AscCommon.global_mouseEvent;
		global.X = e.X = p[0];
		global.Y = e.Y = p[1];
		lastPoint = { page: page, x: x, y: y };
		if (type === 0 || api.isEraseInkMode()) {
			// Taps hit ink and shape annotations by their geometry, laid out when they are drawn;
			// they may not be yet (the eraser right after drawing)
			(viewer.pagesInfo.pages[page].annots || []).forEach(function (annot) {
				if (annot.IsShapeBased() && annot.IsNeedRecalc && annot.IsNeedRecalc())
					annot.Recalculate();
			});
		}
		if (type === 0) {
			// The page touched is the current one (sdkjs checks its locks, adds text boxes there)
			viewer.currentPage = page;
			viewer.isMouseDown = true;
			viewer.mouseDownCoords.X = p[0];
			viewer.mouseDownCoords.Y = p[1];
			doc.OnMouseDown(p[0], p[1], global);
			// A long press (the app sends it as a double click) selects the word at once, as in
			// the document editor: the selection is there before the finger is lifted
			if (clickCount === 2 && viewer.canSelectPageText() && !doc.mouseDownAnnot && !doc.mouseDownField) {
				var word = viewer.getPageByCoords2(p[0], p[1]);
				if (word)
					viewer.file.selectWholeWord(word.index, word.x, word.y);
			}
		} else if (type === 1) {
			if (viewer.isMouseDown && viewer.canSelectPageText()) {
				var position = viewer.getPageByCoords2(p[0], p[1]);
				if (position)
					viewer.file.onMouseMove(position.index, position.x, position.y);
			} else {
				doc.OnMouseMove(p[0], p[1], global);
			}
		} else {
			var wasDown = viewer.isMouseDown;
			viewer.isMouseDown = false;
			doc.OnMouseUp(p[0], p[1], global);
			// A double click (or a long press, which the app sends as one) selects a word, unless
			// the selection was dragged
			var moved = Math.abs(p[0] - viewer.mouseDownCoords.X) + Math.abs(p[1] - viewer.mouseDownCoords.Y) > 2;
			if (viewer.canSelectPageText() && !doc.mouseDownAnnot && !doc.mouseDownField && !moved) {
				var start = viewer.getPageByCoords2(viewer.mouseDownCoords.X, viewer.mouseDownCoords.Y);
				if (start && clickCount === 2) {
					viewer.file.selectWholeWord(start.index, start.x, start.y);
					return;
				}
				if (start && clickCount === 3) {
					viewer.file.selectWholeRow(start.index, start.x, start.y);
					return;
				}
			}
			if (wasDown && !doc.GetActiveObject()) {
				var end = viewer.getPageByCoords2(p[0], p[1]);
				if (end)
					viewer.file.onMouseUp(end.index, end.x, end.y);
			}
		}
	};

	// Selects text from the start to the end point (selection handles)
	engine["select"] = function (startPage, startX, startY, endPage, endX, endY) {
		viewer.file.removeSelection();
		engine["mouse"](0, startPage, startX, startY, 1, false, false);
		engine["mouse"](1, endPage, endX, endY, 1, false, false);
		engine["mouse"](2, endPage, endX, endY, 1, false, false);
	};

	engine["keyDown"] = function (keyCode, shift, ctrl, alt) {
		finishComposing();
		var e = new AscCommon.CKeyboardEvent();
		e.KeyCode = keyCode;
		e.ShiftKey = shift;
		e.CtrlKey = ctrl;
		e.AltKey = !!alt;
		// The viewer handles the keys (deleting, moving the cursor); some it stops in the
		// browser's event
		var event = window.event;
		window.event = { preventDefault: function () {}, stopPropagation: function () {} };
		try {
			viewer.OnKeyDown(e);
		} finally {
			window.event = event;
		}
	};

	function codePoints(text) {
		var codes = [];
		for (var i = 0; i < text.length; ++i) {
			var code = text.codePointAt(i);
			codes.push(code);
			if (code > 0xFFFF)
				++i;
		}
		return codes;
	}
	engine["enterText"] = function (text) { api.asc_enterText(codePoints(String(text))); };
	// Keyboards compose words before committing them (Gboard): the composed text is shown in
	// the text box or field as the web editor shows it (sdkjs' composite input)
	engine["setComposingText"] = function (text) {
		api.Begin_CompositeInput();
		if (api.compositeInput)
			api.Replace_CompositeText(codePoints(String(text)));
	};
	engine["finishComposingText"] = function () { api.End_CompositeInput(); };
	// The keyboard's text, replacing the composed text if any
	engine["commitText"] = function (text) {
		if (api.compositeInput) {
			engine["setComposingText"](text);
			engine["finishComposingText"]();
		} else {
			engine["enterText"](text);
		}
	};

	engine["selectAll"] = function () { api.asc_EditSelectAll(); };
	// Clipboard: as in the other editors, the selection as plain text and in sdkjs' internal
	// format, which keeps text boxes, shapes and pictures (and the text's formatting)
	var clipboardFormat = AscCommon.c_oAscClipboardDataFormat;
	AscCommon.g_specialPasteHelper.Init(api);
	// As the web editor sets it once it opened the file (_openDocumentEndCallback)
	AscCommon.PasteElementsId.g_bIsDocumentCopyPaste = false;
	AscCommon.PasteElementsId.g_bIsPDFCopyPaste = true;
	engine["copy"] = function () { return eoHtml.copy(api); };
	engine["cut"] = function () { api.asc_SelectionCut(); };
	// Pastes the internal format if given, else the text with the format in html, else plain text
	engine["paste"] = function (text, internal, html, pictures) {
		// sdkjs pastes objects in the middle of the part of the page shown (getViewingRect),
		// here where the page was last touched, not so near its edges that they cut it off
		var page = lastPoint.page, size = pageSize(page);
		var point = {
			x: Math.min(0.75, Math.max(0.25, lastPoint.x / size[0])),
			y: Math.min(0.9, Math.max(0.1, lastPoint.y / size[1]))
		};
		point.r = point.x;
		point.b = point.y;
		viewer.currentPage = page;
		var getViewingRect = viewer.getViewingRect;
		viewer.getViewingRect = function () { return point; };
		try {
			if (internal)
				eoHtml.pasteInternal(api, internal, pictures);
			else if ((!html || !eoHtml.paste(api, html, text, false)) && text)
				api.asc_PasteData(clipboardFormat.Text, text);
		} finally {
			viewer.getViewingRect = getViewingRect;
			state["dirtyPages"][page] = true;
		}
	};

	// Undoing and redoing may add, remove or turn pages
	function pagesLayout() {
		// Rotations and the page count
		return viewer.file.pages.map(function (info) { return info.Rotate; }).join();
	}
	function changePages(action) {
		var before = pagesLayout();
		action();
		if (pagesLayout() !== before)
			layout();
		allPagesChanged();
	}
	engine["undo"] = function () { changePages(function () { api.Undo(); }); };
	engine["redo"] = function () { changePages(function () { api.Redo(); }); };
	engine["deleteSelection"] = function () { api.asc_remove(); };

	// ---------------------------------------------------------------------------------
	// Annotations

	function rgb(hex) {
		return [parseInt(hex.substring(0, 2), 16), parseInt(hex.substring(2, 4), 16), parseInt(hex.substring(4, 6), 16)];
	}
	// Marks up the selected text: kind "highlight", "underline" or "strikeout", color "RRGGBB"
	engine["markup"] = function (kind, hex) {
		var types = { "highlight": AscPDF.ANNOTATIONS_TYPES.Highlight, "underline": AscPDF.ANNOTATIONS_TYPES.Underline,
			"strikeout": AscPDF.ANNOTATIONS_TYPES.Strikeout };
		var color = rgb(hex);
		api.SetMarkerFormat(types[kind], true, 100, color[0], color[1], color[2]);
		api.SetMarkerFormat(undefined, false);
	};
	// Freehand drawing with a pen ("RRGGBB", width in mm, opacity 0-1, opaque by default) until stopInk
	engine["startInk"] = function (hex, width, opacity) {
		var stroke = new Asc.asc_CStroke();
		stroke.asc_putType(Asc.c_oAscStrokeType.STROKE_COLOR);
		stroke.asc_putColor(rgbColor(hex));
		stroke.asc_putWidth(width);
		// sdkjs takes a pen without it as invisible
		stroke.asc_putTransparent(Math.round(255 * (opacity === undefined ? 1 : opacity)));
		api.asc_StartDrawInk(stroke);
	};
	// Stops drawing and erasing
	engine["stopInk"] = function () { api.asc_StopInkDrawer(); };
	// Touches erase ink annotations until stopInk
	engine["startInkEraser"] = function () { api.asc_StartInkEraser(); };
	// Ink the app drew itself (see engine.js): a stroke as an ink annotation, a line of points
	function onPage(page, points) {
		var result = [];
		for (var i = 0; i < points.length; i += 2) {
			var p = toViewer(page, points[i], points[i + 1]);
			var place = viewer.getPageByCoords2(p[0], p[1]);
			if (place && place.index === page)
				result.push(place.x, place.y);
		}
		return result;
	}
	engine["addInk"] = function (page, points, hex, width, opacity) {
		finishComposing();
		var line = onPage(page, inkPolyline(points));
		if (line.length < 4)
			return;
		viewer.currentPage = page;
		addInkStroke(api, doc.GetController(), page, line, inkPen(hex, width, opacity));
		state["dirtyPages"][page] = true;
	};
	// Erases the ink annotations the eraser touched on its way (points in mm), in one step
	engine["eraseInk"] = function (page, way, radius) {
		finishComposing();
		function inPoints(values) { return values.map(function (value) { return value / PT_TO_MM; }); }
		var eraser = inPoints(onPage(page, way)), info = viewer.pagesInfo.pages[page];
		var touched = (info && info.annots || []).filter(function (annot) {
			return annot.IsInk() && eraser.length && touchesInk(annot.GetInkPoints(), eraser, radius / PT_TO_MM + annot.GetBorderWidth() / 2);
		});
		if (!touched.length)
			return;
		viewer.currentPage = page;
		doc.DoAction(function () {
			touched.forEach(function (annot) { doc.RemoveAnnot(annot.GetId()); });
		}, AscDFH.historydescription_Pdf_EraseInk, doc);
		state["dirtyPages"][page] = true;
	};
	// Removes all ink strokes on a page (or on every page when page < 0), in one undo step
	engine["clearPageInk"] = function (page) {
		finishComposing();
		var targets = [];
		viewer.pagesInfo.pages.forEach(function (info, index) {
			if (page >= 0 && index !== page)
				return;
			(info && info.annots || []).forEach(function (annot) {
				if (annot.IsInk && annot.IsInk())
					targets.push({ id: annot.GetId(), page: index });
			});
		});
		if (!targets.length)
			return;
		doc.DoAction(function () {
			targets.forEach(function (item) {
				doc.RemoveAnnot(item.id);
				state["dirtyPages"][item.page] = true;
			});
		}, AscDFH.historydescription_Pdf_EraseInk, doc);
	};
	// A text box or callout (free text annotation) centered on a point of a page (mm), taking the typing.
	// sdkjs centers it on the part of the page shown (getViewingRect), here that point; it may
	// add it later, once its font is loaded
	function addFreeTextOf(intentType, page, x, y) {
		finishComposing();
		var size = pageSize(page);
		var point = { x: x / size[0], y: y / size[1] };
		point.r = point.x;
		point.b = point.y;
		viewer.currentPage = page;
		doc.AddFreeTextAnnot = function (type) {
			delete doc.AddFreeTextAnnot;
			var getViewingRect = viewer.getViewingRect;
			viewer.getViewingRect = function () { return point; };
			try {
				doc.AddFreeTextAnnot(type, page);
				// Laid out as when it is drawn: typing fits it to its text from its size then
				var annot = doc.mouseDownAnnot;
				if (annot)
					annot.Recalculate();
				// The cursor in it, as after a tap into it
				drawingDocument.TargetStart(true);
				doc.SetNeedUpdateTarget(true);
			} finally {
				viewer.getViewingRect = getViewingRect;
				state["dirtyPages"][page] = true;
			}
		};
		api.AddFreeTextAnnot(intentType);
	}
	engine["addFreeText"] = function (page, x, y) {
		addFreeTextOf(AscPDF.FREE_TEXT_INTENT_TYPE.freeText, page, x, y);
	};
	engine["addCallout"] = function (page, x, y) {
		addFreeTextOf(AscPDF.FREE_TEXT_INTENT_TYPE.freeTextCallout, page, x, y);
	};

	// Comments: notes on the page and the comments of annotations,
	// [{id, text, user, time, quote, solved, replies, page, x, y}]
	var commentUser = { "id": "", "name": "" };
	engine["setCommentUser"] = function (id, name) { commentUser = { "id": id, "name": name }; };
	function commentAnnot(id) {
		return doc.annots.filter(function (annot) { return annot.GetId() === id; })[0] || null;
	}
	engine["getComments"] = function () {
		var result = [];
		doc.annots.forEach(function (annot) {
			// The contents of a link describe it (accessible PDFs): it isn't anybody's comment
			var data = !annot.IsLink() && annot.GetAscCommentData && annot.GetAscCommentData();
			if (!data)
				return;
			var rect = annot.GetRect();
			var place = fromPage(annot.GetPage(), rect[0], rect[1]);
			result.push(commentJson(annot.GetId(), data, { "page": annot.GetPage(), "x": place[0], "y": place[1] }));
		});
		return JSON.stringify(result);
	};
	function newComment(text) {
		var data = newCommentData(Asc.asc_CCommentDataWord, commentUser, text);
		data.asc_putOnlyOfficeTime(String(Date.now()));
		return data;
	}
	// On the selected annotation, or a note where the page was last touched. Selected text is
	// highlighted and the comment goes on the highlight, as the web PDF editor comments text.
	engine["addComment"] = function (text) {
		if (viewer.file.isSelectionUse() && !doc.activeDrawing) {
			var before = doc.annots.slice();
			engine["markup"]("highlight", "FFEB3B");
			var highlight = doc.annots.filter(function (annot) { return before.indexOf(annot) < 0; })[0];
			if (highlight)
				doc.SetMouseDownObject(highlight);
		}
		var p = toViewer(lastPoint.page, lastPoint.x, lastPoint.y);
		AscCommon.global_mouseEvent.X = p[0];
		AscCommon.global_mouseEvent.Y = p[1];
		if (!doc.mouseDownAnnot)
			doc.anchorPositionToAdd = { x: lastPoint.x / PT_TO_MM, y: lastPoint.y / PT_TO_MM };
		api.asc_addComment(newComment(text));
	};
	// Places a standalone sticky note comment at exact page coordinates (mm), regardless of prior selection
	engine["addNoteAt"] = function (page, x, y, text) {
		finishComposing();
		viewer.file.removeSelection();
		doc.BlurActiveObject();
		viewer.currentPage = page;
		lastPoint = { page: page, x: x, y: y };
		var p = toViewer(page, x, y);
		AscCommon.global_mouseEvent.X = p[0];
		AscCommon.global_mouseEvent.Y = p[1];
		var place = viewer.getPageByCoords2(p[0], p[1]);
		var ptX = (place && place.index === page ? place.x : x) / PT_TO_MM;
		var ptY = (place && place.index === page ? place.y : y) / PT_TO_MM;
		doc.anchorPositionToAdd = { x: ptX, y: ptY };
		api.asc_addComment(newComment(text));
		state["dirtyPages"][page] = true;
	};
	function changeComment(id, change) {
		var annot = commentAnnot(id);
		var data = annot && annot.GetAscCommentData();
		if (!data)
			return;
		change(data);
		api.asc_changeComment(id, data);
	}
	engine["replyComment"] = function (id, text) {
		changeComment(id, function (data) { data.asc_addReply(newComment(text)); });
	};
	engine["resolveComment"] = function (id, solved) {
		changeComment(id, function (data) { data.asc_putSolved(solved); });
	};
	// A comment on text is a highlight with it (see addComment): deleting it deletes the
	// highlight (sdkjs would keep the highlight without the comment)
	engine["deleteComment"] = function (id) {
		var annot = commentAnnot(id);
		if (annot && annot.IsTextMarkup && annot.IsTextMarkup())
			api.asc_removeAnnots([id]);
		else
			api.asc_removeComment(id);
	};
	engine["gotoComment"] = function (id) {
		var annot = commentAnnot(id);
		if (annot) {
			var rect = annot.GetRect();
			viewer.navigateToPage(annot.GetPage(), rect[1]);
		}
	};

	// A picture from the images directory (name, size in pixels) on the page at (x, y) with
	// the size (width, height) in mm: a drawn signature
	engine["placeImage"] = function (name, widthPx, heightPx, page, x, y, width, height) {
		finishComposing();
		preloadImage(api, name, widthPx, heightPx);
		viewer.currentPage = page;
		// sdkjs places it in the middle of the page, at its size there
		var computePosition = doc.private_computeDrawingAddingPos;
		var pixelsToMm = AscCommon.g_dKoef_pix_to_mm;
		doc.private_computeDrawingAddingPos = function () { return { x: x, y: y }; };
		api.ImageLoader.map_image_index[name].Image = { "width": width / pixelsToMm, "height": height / pixelsToMm };
		try {
			// In one action, as the web editor adds pictures: a change the others get, and an undo step
			doc.DoAction(function () {
				api.AddImageUrlAction(name);
			}, AscDFH.historydescription_Presentation_AddFlowImage);
		} finally {
			doc.private_computeDrawingAddingPos = computePosition;
			api.ImageLoader.map_image_index[name].Image = { "width": widthPx, "height": heightPx };
		}
		state["dirtyPages"][page] = true;
	};
	// Batch image placement across pages (watermarks, Bates and page numbering) in a single undo step
	engine["placeImages"] = function (itemsJson) {
		finishComposing();
		var items = typeof itemsJson === "string" ? JSON.parse(itemsJson) : (itemsJson || []);
		if (!items.length)
			return;
		items.forEach(function (item) {
			preloadImage(api, item.name, item.widthPx, item.heightPx);
		});
		var computePosition = doc.private_computeDrawingAddingPos;
		var pixelsToMm = AscCommon.g_dKoef_pix_to_mm;
		var current = items[0];
		doc.private_computeDrawingAddingPos = function () { return { x: current.x, y: current.y }; };
		try {
			doc.DoAction(function () {
				items.forEach(function (item) {
					current = item;
					viewer.currentPage = item.page;
					api.ImageLoader.map_image_index[item.name].Image = { "width": item.width / pixelsToMm, "height": item.height / pixelsToMm };
					api.AddImageUrlAction(item.name);
					api.ImageLoader.map_image_index[item.name].Image = { "width": item.widthPx, "height": item.heightPx };
					state["dirtyPages"][item.page] = true;
				});
			}, AscDFH.historydescription_Presentation_AddFlowImage);
			if (items.length > 1)
				doc.BlurActiveObject();
		} finally {
			doc.private_computeDrawingAddingPos = computePosition;
			items.forEach(function (item) {
				if (api.ImageLoader.map_image_index[item.name])
					api.ImageLoader.map_image_index[item.name].Image = { "width": item.widthPx, "height": item.heightPx };
			});
		}
	};

	// Adds a clickable PDF hyperlink (URL or internal page ppaction://hlinksldjumpslide<N>):
	// - over selected PDF page text quads,
	// - on a selected shape/picture/text box, or
	// - as a movable link hotspot box centered on (page, x, y) when nothing is selected.
	engine["addPdfLink"] = function (target, page, x, y) {
		finishComposing();
		if (!target)
			return false;
		var props = new Asc.CHyperlinkProperty();
		props.Value = String(target);
		if (viewer.file.isSelectionUse() && !doc.activeDrawing) {
			var quads = viewer.file.getSelectionQuads() || [];
			if (!quads.length)
				return false;
			var ids = [];
			doc.DoAction(function () {
				var annots = doc.AddLinkAnnotByQuads(quads, true);
				ids = annots.map(function (annot) { return annot.GetId(); });
				if (ids.length)
					doc.AddHyperlink(props, ids);
			}, AscDFH.historydescription_Pdf_AddAnnot);
			viewer.file.removeSelection();
			quads.forEach(function (q) { state["dirtyPages"][q.page] = true; });
			return ids.length > 0;
		}
		if (selectedShapes().length > 0 || textDrawing()) {
			doc.AddHyperlink(props);
			selectedShapes().forEach(function (s) { state["dirtyPages"][s.page] = true; });
			return true;
		}
		var targetPage = typeof page === "number" ? page : Math.max(0, viewer.currentPage);
		var size = pageSize(targetPage);
		var cx = typeof x === "number" ? x : size[0] / 2;
		var cy = typeof y === "number" ? y : size[1] / 2;
		var halfW = Math.min(25, size[0] * 0.2), halfH = Math.min(7, size[1] * 0.05);
		var cornersPt = onPage(targetPage, [cx - halfW, cy - halfH, cx + halfW, cy - halfH, cx - halfW, cy + halfH, cx + halfW, cy + halfH])
			.map(function (v) { return v / PT_TO_MM; });
		if (cornersPt.length !== 8)
			return false;
		var xs = [cornersPt[0], cornersPt[2], cornersPt[4], cornersPt[6]];
		var ys = [cornersPt[1], cornersPt[3], cornersPt[5], cornersPt[7]];
		var l = Math.min.apply(null, xs), r = Math.max.apply(null, xs), t = Math.min.apply(null, ys), b = Math.max.apply(null, ys);
		var boxIds = [];
		viewer.currentPage = targetPage;
		doc.DoAction(function () {
			var boxAnnots = doc.AddLinkAnnotByQuads([{ page: targetPage, quads: [[l, t, r, t, l, b, r, b]] }], false);
			boxIds = boxAnnots.map(function (annot) { return annot.GetId(); });
			if (boxIds.length) {
				doc.AddHyperlink(props, boxIds);
				doc.SetMouseDownObject(boxAnnots[0]);
				boxAnnots[0].select(doc.GetController(), targetPage);
			}
		}, AscDFH.historydescription_Pdf_AddAnnot);
		state["dirtyPages"][targetPage] = true;
		return boxIds.length > 0;
	};

	// Interactive AcroForm design mode & form widget creation
	var formDesignMode = false;
	engine["isFormDesignMode"] = function () { return formDesignMode; };
	engine["setFormDesignMode"] = function (on) {
		finishComposing();
		formDesignMode = !!on;
		api.asc_setRestriction(formDesignMode ? Asc.c_oAscRestrictionType.None : Asc.c_oAscRestrictionType.OnlyForms);
		allPagesChanged();
	};
	engine["addFormField"] = function (kind, page, x, y, optionsJson) {
		finishComposing();
		if (!formDesignMode)
			engine["setFormDesignMode"](true);
		if (doc.checkDefaultFieldFonts)
			doc.checkDefaultFieldFonts();
		var targetPage = Math.max(0, Math.min(page | 0, viewer.file.pages.length - 1));
		var size = pageSize(targetPage);
		var point = {
			x: Math.min(0.9, Math.max(0.1, x / size[0])),
			y: Math.min(0.9, Math.max(0.1, y / size[1]))
		};
		point.r = point.x;
		point.b = point.y;
		viewer.currentPage = targetPage;
		var options = [];
		if (optionsJson) {
			try { options = typeof optionsJson === "string" ? JSON.parse(optionsJson) : optionsJson; } catch (e) { options = []; }
		}
		var getViewingRect = viewer.getViewingRect;
		viewer.getViewingRect = function () { return point; };
		try {
			doc.DoAction(function () {
				var field = null;
				if (kind === "date") {
					field = doc.CreateTextField(true);
				} else if (kind === "checkbox") {
					field = doc.CreateCheckboxField();
				} else if (kind === "radio") {
					field = doc.CreateRadiobuttonField(true);
				} else if (kind === "combobox") {
					field = doc.CreateComboboxField(true);
				} else if (kind === "listbox") {
					field = doc.CreateListboxField(true);
				} else if (kind === "signature") {
					var sigName = doc.CreateNewFieldName(AscPDF.FIELD_TYPES.signature);
					field = doc.CreateField(sigName, AscPDF.FIELD_TYPES.signature, [10, 10, 160, 50]);
				} else {
					field = doc.CreateTextField(false);
				}
				if (field) {
					doc.AddField(field, targetPage, true);
					if (Array.isArray(options) && options.length && field.AddOption) {
						options.forEach(function (opt, idx) {
							if (opt !== null && opt !== undefined && String(opt).length)
								field.AddOption(String(opt), idx);
						});
					}
				}
			}, AscDFH.historydescription_Pdf_AddField, api);
		} finally {
			viewer.getViewingRect = getViewingRect;
			state["dirtyPages"][targetPage] = true;
		}
	};

	// ---------------------------------------------------------------------------------
	// Form fields: taps fill them (see the restriction in the viewer's setup). A combo box or
	// list box being filled is in the state (pdf.field); the app shows its options.

	// Chooses the option at index of that field
	engine["selectFieldOption"] = function (index) {
		finishComposing();
		var field = doc.activeForm;
		if (!field)
			return;
		if (field.GetType() === AscPDF.FIELD_TYPES.listbox) {
			// asc_SelectPDFFormListItem is the web editor's for combo boxes: it would add the
			// option to those selected
			doc.DoAction(function () {
				field.SelectOption(index, !field.IsMultipleSelection());
			}, AscDFH.historydescription_Pdf_FieldSelectOption, api);
		} else {
			api.asc_SelectPDFFormListItem(String(index));
		}
		// Chosen from the app's list, so done: stored in the field, as the web editor does after
		// its list
		if (field.IsNeedCommit())
			doc.EnterDownActiveField();
		state["dirtyPages"][field.GetPage()] = true;
	};

	// ---------------------------------------------------------------------------------
	// Pages: a blank page at index (of the size of the page before), deleting a page, turning a
	// page by angle (90, 180, 270; clockwise). The layout changes (layoutChanged).

	engine["insertPage"] = function (index) {
		finishComposing();
		changePages(function () { api.asc_AddPage(index); });
	};
	// Not the last page, nor one others lock
	engine["deletePage"] = function (page) {
		finishComposing();
		if (api.asc_CanRemovePages([page]))
			changePages(function () { api.asc_RemovePage([page]); });
	};
	engine["rotatePage"] = function (page, angle) {
		finishComposing();
		// It keeps the thumbnails' selection, which the engine has none of
		viewer.Thumbnails = {};
		try {
			changePages(function () { api.asc_RotatePage(angle, [page]); });
		} finally {
			viewer.Thumbnails = null;
		}
	};

	// A shape (preset name like "rect", "ellipse", "rightArrow", "line") in the middle of the
	// current page, selected, as in the other editors: added as sdkjs adds one with a tap
	engine["insertShape"] = function (preset) {
		finishComposing();
		var page = Math.max(0, viewer.currentPage), size = pageSize(page);
		api.StartAddShape(preset, true);
		engine["mouse"](0, page, size[0] / 2, size[1] / 2, 1, false, false);
		engine["mouse"](2, page, size[0] / 2, size[1] / 2, 1, false, false);
		state["dirtyPages"][page] = true;
	};

	// ---------------------------------------------------------------------------------
	// Editing a page's content (the web PDF editor's "Edit page"): its text, shapes and
	// pictures become text boxes, shapes and pictures as those added, in one undo step. Pages
	// added in the editor and pages already edited can't be (sdkjs draws their content). A page
	// that can't be made editable stays as it is (editPageProblem tells why).

	engine["canEditPage"] = function (page) {
		var file = viewer.file.pages[page], info = viewer.pagesInfo.pages[page];
		return !!file && !!info && file.originIndex !== undefined && !file.isRecognized && !info.IsEditPageLock();
	};
	// Reads what the page has, which editPage does otherwise: core's reader can't be stopped, and
	// apart the app knows which of both is taking long
	var pageRead = null;
	engine["readPage"] = function (page) {
		pageRead = null;
		if (!engine["canEditPage"](page))
			return;
		var origin = viewer.file.pages[page].originIndex;
		pageRead = { origin: origin, content: viewer.file.nativeFile["scanPage"](origin, SCAN_BINARY) };
	};
	var SCAN_BINARY = 2;
	// Why the last page wasn't made editable, "" if it was: "unreadable" (its file doesn't tell which
	// letters its text has), "picture" (it has no text), "slow" (it takes longer than EDIT_PAGE_MS),
	// "failed" or "changed" (leavePage)
	var editPageProblem = "", leavePage = null;
	engine["editPageProblem"] = function () { return editPageProblem; };
	// Right after editPage: the page goes back to how it was, as if it hadn't been made editable
	// (the app saw that it looks different, see PageLook)
	engine["leavePage"] = function () {
		if (leavePage)
			leavePage();
	};
	engine["editPage"] = function (page, limitMs) { editPage(page, limitMs, null); };
	// The same for a page that looks different then, as sdkjs doesn't have all that a page can (parts
	// seen through others, masks): only its text becomes text boxes, over a picture of the rest,
	// which the engine draws first (Document::WritePagePicture)
	var pagePicture = null;
	engine["preparePagePicture"] = function (page) {
		pagePicture = null;
		// The others of a co-editing session don't get the picture
		if (!engine["canEditPage"](page) || window["eoCoState"] && window["eoCoState"].socket)
			return;
		pagePicture = { page: page, name: "" };
		window["eoPagePicture"] = true;
	};
	engine["takePagePicture"] = function () {
		window["eoPagePicture"] = false;
		return pagePicture ? viewer.file.pages[pagePicture.page].originIndex : -1;
	};
	engine["pagePictureWritten"] = function (name, width, height) {
		if (!name)
			pagePicture = null;
		if (!pagePicture)
			return;
		preloadImage(api, name, width, height);
		pagePicture.name = name;
	};
	engine["editPageOverPicture"] = function (page, limitMs) {
		var picture = pagePicture && pagePicture.page === page && pagePicture.name;
		pagePicture = null;
		if (!picture)
			editPageProblem = "changed";
		else
			editPage(page, limitMs, picture);
	};
	function editPage(page, limitMs, picture) {
		finishComposing();
		editPageProblem = editPageFacts = "";
		leavePage = null;
		if (!engine["canEditPage"](page))
			return;
		// Now, rather than when what was written is at stake
		savedMove(viewer.file.pages[page].originIndex);
		viewer.currentPage = page;
		doc.BlurActiveObject();
		var before = (doc.GetPageInfo(page).drawings || []).slice(), fonts = api.embeddedFontsMap && JSON.stringify(api.embeddedFontsMap);
		// So that the undo step after this one is its own (StartAction takes an empty one away)
		var history = AscCommon.History;
		if (history.Is_LastPointEmpty())
			history.Remove_LastPoint();
		var step = history.Index;
		// sdkjs doesn't record while it reads and lays out some things: stopped there, it would
		// never record again (ExecuteNoHistory)
		var ids = AscCommon.g_oTableId, records = [history.TurnOffHistory, history.RegisterClasses, ids.m_bTurnOff];
		// EditPage adds the objects while sdkjs loads their fonts (pre_Paste, at once here), then
		// ends its action: they get the installed fonts first, in the same undo step
		var loaded = null;
		api.pre_Paste = function (fonts, images, callback) { loaded = callback; };
		// It repaints the page's thumbnail, which the engine has none of
		viewer.thumbnails = { _repaintPage: function () {} };
		var file = viewer.file.nativeFile, scanPage = file["scanPage"];
		file["scanPage"] = function (origin, mode) {
			var read = pageRead;
			pageRead = null;
			return read && read.origin === origin && mode === SCAN_BINARY ? read.content : scanPage.apply(this, arguments);
		};
		var end = Date.now() + (limitMs || EDIT_PAGE_MS), scanned = [], error = null, unreadable = {};
		function attempt(action) {
			if (editPageProblem)
				return;
			try {
				until(end, action);
			} catch (e) {
				error = e;
				editPageProblem = e === TOO_SLOW ? "slow" : "failed";
				history.TurnOffHistory = records[0];
				history.RegisterClasses = records[1];
				ids.m_bTurnOff = records[2];
			}
		}
		// Not by undoing: that goes back change by change, and a page can have too many
		function leave() {
			while (history.Index > step)
				history.Remove_LastPoint();
			var drawings = doc.GetPageInfo(page).drawings;
			drawings.length = 0;
			before.forEach(function (drawing) { drawings.push(drawing); });
			viewer.file.pages[page].isRecognized = false;
			api.embeddedFontsMap = fonts && JSON.parse(fonts);
			doc.UpdateInterface();
			state["dirtyPages"][page] = true;
		}
		try {
			attempt(function () {
				api.asc_EditPage();
				scanned = (doc.GetPageInfo(page).drawings || []).filter(function (drawing) { return before.indexOf(drawing) < 0; });
				if (picture)
					scanned = overPicture(page, scanned, picture);
				turnAsInFile(page, scanned);
				unreadable = unreadableFonts(scanned);
				var keeps = !(window["eoCoState"] && window["eoCoState"].socket);
				// Drawn by its glyphs, text looks right also when the file doesn't tell which letters it has
				if (Object.keys(unreadable).some(function (name) { return !keeps || !takeFileFont(name); }))
					editPageProblem = "unreadable";
				// Scanned, or drawn as shapes: once editable there would be nothing to tap
				else if (!scanned.some(hasLetters))
					editPageProblem = "picture";
				else
					scanned.forEach(function (drawing) { settleFonts(drawing, unreadable, keeps); });
			});
			if (loaded)
				loaded();
			else if (editPageProblem && doc.Action.Start) {
				// It stopped halfway (co-editing it goes on once its pictures are uploaded)
				doc.FinalizeAction();
				api.canSave = true;
			}
			// Laid out now and not as the page is drawn: what takes too long or fails is known
			// while the page can still be left as it was
			attempt(function () { scanned.forEach(function (drawing) { drawing.Recalculate(); }); });
			try {
				editPageFacts = factsOf(page, scanned, unreadable) + (error ? "\n" + (error.stack || error.message) : "");
			} catch (e) {
				editPageFacts = String(error && error.stack || e);
			}
			if (editPageProblem)
				leave();
			else
				leavePage = function () {
					leavePage = null;
					// Not once something else was done
					if (history.Index !== done || engine["canEditPage"](page))
						return;
					leave();
					editPageProblem = "changed";
				};
		} finally {
			delete api.pre_Paste;
			viewer.thumbnails = null;
			file["scanPage"] = scanPage;
			pageRead = null;
		}
		var done = history.Index;
		state["dirtyPages"][page] = true;
		if (editPageProblem === "failed")
			throw error;
	}
	// The objects of a scanned page with its text over a picture of all the rest
	function overPicture(page, drawings, name) {
		var info = doc.GetPageInfo(page), size = pageSize(page, true), turned = (viewer.file.pages[page].eoRotate || 0) % 180;
		var texts = drawings.filter(hasLetters), place = info.drawings.indexOf(drawings[0]);
		if (!texts.length)
			return drawings;
		drawings.forEach(function (drawing) {
			if (texts.indexOf(drawing) < 0)
				info.RemoveDrawing(drawing.GetId());
		});
		texts.forEach(function (drawing) {
			if (drawing.IsShape()) {
				drawing.spPr.setFill(AscFormat.CreateNoFillUniFill());
				drawing.spPr.setLn(AscFormat.CreateNoFillLine());
			}
			// Lines and colors behind letters are in the picture
			textsOf(drawing).forEach(function (content) {
				content.CheckRunContent(function (run) {
					run.SetUnderline(undefined);
					run.SetStrikeout(undefined);
					run.SetHighlightColor(undefined);
					return false;
				});
			});
		});
		var image = new AscPDF.CPdfImage();
		// As it is seen, which turnAsInFile turns
		AscFormat.fillImage(image, name, 0, 0, turned ? size[1] : size[0], turned ? size[0] : size[1]);
		image.SetFromScan(true);
		doc.AddDrawing(image, page, Math.max(0, place));
		image.SetNeedRecalc(true);
		image.eoBehind = true;
		return [image].concat(texts);
	}
	(function () {
		var handle = AscFormat.handleFloatObjects;
		AscFormat.handleFloatObjects = function (controller, drawings, e, x, y, group, page) {
			var args = Array.prototype.slice.call(arguments), result;
			if (!group && viewer.file.pages[page] && viewer.file.pages[page].isRecognized) {
				// Text of a page made editable is tapped to edit it, also under a shape one can see it
				// through: pages often have some all over them
				args[1] = drawings.filter(function (drawing) { return drawing.IsShape && drawing.IsShape() && drawing.GetPage() === page && hasLetters(drawing); });
				result = handle.apply(this, args);
				// The picture behind the text is the page's paper: a tap beside the text doesn't take it
				args[1] = drawings.filter(function (drawing) { return !drawing.eoBehind; });
			}
			return result || handle.apply(this, args);
		};
		// Text of a page made editable is tapped to edit it, also where it is a link or highlighted
		var annotUnderMouse = viewer.getPageAnnotByMouse;
		viewer.getPageAnnotByMouse = function () {
			var annot = annotUnderMouse.apply(this, arguments);
			if (!annot || !(annot.IsLink() || annot.IsTextMarkup()) || annot === doc.mouseDownAnnot || !viewer.file.pages[annot.GetPage()].isRecognized)
				return annot;
			var drawing = viewer.getPageDrawingByMouse();
			return drawing && drawing.IsShape() && hasLetters(drawing) ? null : annot;
		};
	})();
	// Core's reader here gives the objects of a turned page (/Rotate) as it is seen; the web editor's
	// (WASM) as in the file, where sdkjs puts them and turns the page after (see layout)
	function turnAsInFile(page, drawings) {
		var turned = viewer.file.pages[page].eoRotate || 0, size = pageSize(page, true);
		if (!turned)
			return;
		drawings.forEach(function (drawing) {
			var xfrm = drawing.getXfrm();
			if (!xfrm)
				return;
			var x = xfrm.offX + xfrm.extX / 2, y = xfrm.offY + xfrm.extY / 2;
			var center = turned === 90 ? [y, size[1] - x] : turned === 180 ? [size[0] - x, size[1] - y] : [size[0] - y, x];
			var full = 2 * Math.PI, rotation = (((xfrm.rot || 0) - turned * Math.PI / 180) % full + full) % full;
			xfrm.setOffX(center[0] - xfrm.extX / 2);
			xfrm.setOffY(center[1] - xfrm.extY / 2);
			xfrm.setRot(rotation);
		});
	}
	// Runs action, stopped (TOO_SLOW is thrown) if it goes on after end: checked as objects are
	// read and their text is read and laid out, what a page with too much in it repeats. Nothing
	// else can stop the engine's thread, and the whole app waits for it. A paragraph whose lines
	// don't end is stopped before they fill the memory
	var EDIT_PAGE_MS = 20000, MOST_LINES = 20000, TOO_SLOW = { "message": "takes too long" };
	function until(end, action) {
		var lines = 0;
		function check(method) {
			lines = method === "Recalculate_Range" ? lines + 1 : 0;
			if (Date.now() > end || lines > MOST_LINES)
				throw TOO_SLOW;
		}
		var Run = AscCommonWord.ParaRun.prototype;
		var steps = [[AscFormat.CGraphicObjectBase.prototype, "setBDeleted"], [Run, "Add_ToContent"], [Run, "Recalculate_Range"],
			[AscWord.Paragraph.prototype, "Recalculate_Page"], [AscPDF.CPdfShape.prototype, "Recalculate"]];
		var methods = steps.map(function (step) { return step[0][step[1]]; });
		steps.forEach(function (step, i) {
			step[0][step[1]] = function () {
				check(step[1]);
				return methods[i].apply(this, arguments);
			};
		});
		try {
			action();
			check();
		} finally {
			steps.forEach(function (step, i) { step[0][step[1]] = methods[i]; });
		}
	}
	// The fonts of a scanned object's text: those of the file stay, and which letters they have is
	// remembered for typing (not of the fonts whose letters aren't known, see unreadableFonts).
	// Text in others gets the installed font sdkjs took as the same (see installedFont): its letters
	// come with the number of their glyph in the file's font, which is another letter in the installed
	// one, so they are found by what they are instead, as wide as in the file: everything stays in
	// its place
	function settleFonts(drawing, unreadable, keeps) {
		textsOf(drawing).forEach(function (content) {
			content.CheckRunContent(function (run) {
				var fonts = run.Pr && run.Pr.RFonts, name = fonts && fonts.Ascii ? fonts.Ascii.Name : "", own = keeps ? takeFileFont(name) : null;
				if (own) {
					// Letters that came as spaces, which aren't drawn
					replaceFileLetters(run, function (item) {
						var seen = AscCommon.IsSpace(item.Value) || isLostCode(item.Value) ? isSeen(name, item.GetGid()) : !item.IsSpace();
						if (seen !== item.IsSpace())
							return item;
						return seen ? new AscWord.CPdfRunText(item.GetGid(), isLostCode(item.Value) ? item.Value : 0xE000 + (item.GetGid() & 0xFFF), item.originWidth, item.originSize) :
							new AscWord.CPdfRunSpace(item.GetGid(), 32, item.originWidth, item.originSize);
					});
					restoreSize(run, function (item) {
						return AscCommon.g_oTextMeasurer.GetGraphemeByGid(item.GetGid(), name, 0, item.Value);
					});
					if (!unreadable[name])
						run.Content.forEach(function (item) {
							if (item.IsPdfText() && item.GetGid() && !own.letters[item.Value])
								own.letters[item.Value] = item.GetGid();
						});
					return false;
				}
				if (fonts) {
					var changed = fonts.Copy(), replaced = false;
					["Ascii", "EastAsia", "HAnsi", "CS"].forEach(function (slot) {
						var font = changed[slot];
						if (font && installedFont(font.Name) !== font.Name) {
							changed[slot] = { Name: installedFont(font.Name), Index: -1 };
							replaced = true;
						}
					});
					if (replaced)
						run.Set_RFonts(changed);
				}
				replaceFileLetters(run, function (item) {
					if (isLostCode(item.Value))
						return new AscWord.CPdfRunSpace(0, 32, item.originWidth, item.originSize);
					var Letter = item.IsSpace() ? AscWord.CPdfRunSpace : AscWord.CPdfRunText;
					return new Letter(0, item.Value, item.originWidth, item.originSize);
				});
				return false;
			});
		});
	}
	// If a font of the file draws something for a glyph: a space's is empty
	function isSeen(name, gid) {
		var seen = fileFont(name).seen = fileFont(name).seen || {};
		if (gid && seen[gid] === undefined) {
			var measurer = AscCommon.g_oTextMeasurer;
			measurer.SetFontInternal(name, AscFonts.MEASURE_FONTSIZE, 0);
			var box = measurer.GetBBox(gid);
			seen[gid] = !!box && box.fMaxX > box.fMinX && box.fMaxY > box.fMinY;
		}
		return !!gid && seen[gid];
	}
	// Core's reader gives sizes in whole points, cut off: 9.96, what most programs write for 10, comes as
	// 9, and the letters stay as far apart as they were. How wide they are in the file tells their size
	function restoreSize(run, grapheme) {
		var given = run.Pr && run.Pr.FontSize, sizes = [];
		if (!given)
			return;
		run.Content.forEach(function (item) {
			if (!item.IsPdfText() || item.IsSpace() || !item.GetGid() || !(item.originWidth > 0) || sizes.length >= 200)
				return;
			var width = AscFonts.GetGraphemeWidth(grapheme(item));
			if (width > 0)
				sizes.push(item.originWidth / width);
		});
		if (!sizes.length)
			return;
		sizes.sort(function (a, b) { return a - b; });
		var size = Math.round(sizes[sizes.length >> 1] * 100) / 100;
		// Also 7.995, which browsers write, rounded
		if (!(size > given && size <= given + 1))
			return;
		run.SetFontSize(size);
		run.Content.forEach(function (item) {
			if (item.IsPdfText() && item.originSize === given)
				item.originSize = size;
		});
	}
	function textsOf(drawing) {
		var contents = [];
		(function collect(object) {
			if (object.spTree)
				object.spTree.forEach(collect);
			else if (object.txBody && object.txBody.content)
				contents.push(object.txBody.content);
			else if (object.graphicObject && object.graphicObject.Content)
				object.graphicObject.Content.forEach(function (row) {
					row.Content.forEach(function (cell) { contents.push(cell.Content); });
				});
		})(drawing);
		return contents;
	}
	function hasLetters(drawing) {
		return textsOf(drawing).some(function (content) {
			var found = false, space = 0;
			content.CheckRunContent(function (run) {
				// Letters that the file doesn't tell come as spaces, each with its glyph (see unreadableFonts)
				found = found || run.Content.some(function (item) {
					if (item.IsText() || space && item.IsPdfText() && item.GetGid() && item.GetGid() !== space)
						return true;
					space = item.IsPdfText() && item.GetGid() || space;
				});
				return found;
			});
			return found;
		});
	}
	// Where the text boxes of the pages made editable are, for the app to show what can be tapped
	engine["textBoxFrames"] = function () {
		var frames = [];
		viewer.file.pages.forEach(function (file, page) {
			((file.isRecognized && viewer.pagesInfo.pages[page] || {}).drawings || []).forEach(function (drawing) {
				if (drawing.IsShape() && drawing.transform && hasLetters(drawing))
					frames.push({ "page": page, "points": drawingFrame(drawing.transform, drawing.extX, drawing.extY) });
			});
		});
		return JSON.stringify(frames);
	};
	engine["isSigned"] = function () {
		return doc.widgets.some(function (field) { return field.GetType() === AscPDF.FIELD_TYPES.signature && field.IsFilled(); });
	};
	// What the last editPage found, for a report of what went wrong: how many there are of what,
	// nothing of what the page says
	var editPageFacts = "";
	engine["editPageFacts"] = function () { return editPageFacts; };
	function factsOf(page, drawings, unreadable) {
		var info = viewer.pagesInfo.pages[page] || {}, boxes = drawings.filter(hasLetters), letters = 0, fonts = {};
		boxes.forEach(function (drawing) {
			textsOf(drawing).forEach(function (content) {
				content.CheckRunContent(function (run) {
					letters += run.Content.length;
					fonts[run.Pr && run.Pr.RFonts && run.Pr.RFonts.Ascii ? run.Pr.RFonts.Ascii.Name : ""] = true;
					return false;
				});
			});
		});
		var own = Object.keys(fonts).filter(fileFont).length;
		return "text boxes " + boxes.length + ", letters " + letters + ", pictures and shapes " + (drawings.length - boxes.length) +
			"\nfonts " + Object.keys(fonts).length + ", of the file " + own + ", without letters " + Object.keys(unreadable).length +
			"\nfields " + (info.fields || []).length + ", annotations " + (info.annots || []).length + ", turned " + (viewer.file.pages[page].eoRotate || 0) +
			(engine["isSigned"]() ? ", signed" : "");
	}
	// Codes that sdkjs takes for tabs and line breaks, without their glyphs: of fonts whose letters the
	// file doesn't tell they are letters as the others
	var LOST_CODES = 0xE000;
	function isLostCode(code) { return code === LOST_CODES + 9 || code === LOST_CODES + 10 || code === LOST_CODES + 13; }
	(function () {
		var add = AscWord.CRun.prototype.AddPdfOriginText;
		AscWord.CRun.prototype.AddPdfOriginText = function (gids, text) {
			var args = Array.prototype.slice.call(arguments);
			if (typeof text === "string" && !this.IsMathRun())
				args[1] = text.replace(/[\t\n\r]/g, function (code) { return String.fromCharCode(LOST_CODES + code.charCodeAt(0)); });
			return add.apply(this, args);
		};
	})();
	// The fonts of a scanned page whose letters the file doesn't tell (no ToUnicode), by their names:
	// the reader gives the codes of the font then, which also make control characters, and the scan
	// spaces for those it can't take for letters (each with the glyph of its letter: a font has one
	// for the space)
	function unreadableFonts(drawings) {
		var fonts = {};
		drawings.forEach(function (drawing) {
			textsOf(drawing).forEach(function (content) {
				content.CheckRunContent(function (run) {
					var names = run.Pr && run.Pr.RFonts, name = names && names.Ascii ? names.Ascii.Name : "";
					var font = fonts[name] = fonts[name] || { letters: 0, unknown: 0, spaces: {} };
					run.Content.forEach(function (item) {
						if (!item.IsPdfText())
							return;
						font.letters++;
						if (item.Value < 32 || isLostCode(item.Value) || item.Value >= 0x7F && item.Value < 0xA0 || item.Value === 0xFFFD)
							font.unknown++;
						else if (item.Value === 32)
							font.spaces[item.GetGid()] = (font.spaces[item.GetGid()] || 0) + 1;
					});
					return false;
				});
			});
		});
		var unreadable = {};
		Object.keys(fonts).forEach(function (name) {
			var font = fonts[name], counts = Object.keys(font.spaces).map(function (glyph) { return font.spaces[glyph]; });
			if (counts.length > MOST_SPACES)
				font.unknown += counts.reduce(function (sum, count) { return sum + count; }, 0) - Math.max.apply(null, counts);
			if (font.unknown > 2 && font.unknown > font.letters * 0.03)
				unreadable[name] = true;
		});
		return unreadable;
	}
	var MOST_SPACES = 3;
	// In another font or weight the letters are as wide as in it, not as in the file: sdkjs does
	// so for text in the file's fonts (Run.js' checkRunPdf, which gives it the installed one)
	(function () {
		var ParaRun = AscCommonWord.ParaRun, applyPr = ParaRun.prototype.Apply_Pr, applyTextPr = ParaRun.prototype.Apply_TextPr;
		ParaRun.prototype.Apply_Pr = function (textPr) {
			var font = textPr && (textPr.FontFamily || textPr.RFonts && textPr.RFonts.Ascii);
			var own = fileFont(this.Pr && this.Pr.GetFontFamily()) ? this.Pr.GetFontFamily() : "";
			if (textPr && (own ? font && font.Name !== own : font || textPr.Bold !== undefined || textPr.Italic !== undefined))
				replaceFileLetters(this, function (item) {
					return item.IsSpace() ? new AscWord.CRunSpace(item.Value) : new AscWord.CRunText(item.Value);
				});
			return applyPr.apply(this, arguments);
		};
		// checkRunPdf puts the font of one run into what the next ones get, and takes a bold run
		// that is to change its color for one that is to lose its weight
		ParaRun.prototype.Apply_TextPr = function (textPr) {
			var args = Array.prototype.slice.call(arguments);
			if (textPr && textPr.Copy && this.Pr && fileFont(this.Pr.GetFontFamily())) {
				args[0] = textPr = textPr.Copy();
				["Bold", "Italic"].forEach(function (name) {
					if (textPr[name] === undefined && this.Pr[name])
						textPr[name] = this.Pr[name];
				}, this);
			}
			return applyTextPr.apply(this, args);
		};
	})();
	// letter(item) in place of each letter of a run that came from the file
	function replaceFileLetters(run, letter) {
		for (var i = 0; i < run.Content.length; i++) {
			var item = run.Content[i];
			var changed = item.IsPdfText() ? letter(item) : item;
			if (changed !== item) {
				run.Remove_FromContent(i, 1);
				run.Add_ToContent(i, changed);
			}
		}
	}
	// ---------------------------------------------------------------------------------
	// Formatting the text of text boxes (of edited pages and pasted ones), as in presentations:
	// of the selected one, or at the cursor in it

	function textDrawing() {
		var drawing = doc.activeDrawing;
		return drawing && drawing.GetDocContent && drawing.GetDocContent() ? drawing : null;
	}
	function hexOf(color) {
		if (!color || color.Auto || color.r === undefined && color.R === undefined)
			return "";
		var r = color.r !== undefined ? color.r : color.R, g = color.g !== undefined ? color.g : color.G, b = color.b !== undefined ? color.b : color.B;
		return [r, g, b].map(function (v) { return ("0" + v.toString(16)).slice(-2); }).join("").toUpperCase();
	}
	// As engine.js' formatState; the toolbar's state too, which sdkjs reports only for text
	// being edited
	function formatState() {
		var controller = doc.GetController();
		if (!textDrawing() || !controller)
			return {};
		var textPr = controller.getParagraphTextPr(), paraPr = controller.getParagraphParaPr();
		var result = {};
		if (textPr) {
			state["interface"]["Bold"] = !!textPr.Bold;
			state["interface"]["Italic"] = !!textPr.Italic;
			state["interface"]["Underline"] = !!textPr.Underline;
			result["FontName"] = shownFont(themeFontName(doc.GetTheme(), textPr.FontFamily ? textPr.FontFamily.Name : ""));
			result["FontSize"] = textPr.FontSize || 0;
			result["Strikeout"] = !!textPr.Strikeout;
			result["VertAlign"] = textPr.VertAlign || 0;
			var fill = textPr.Unifill && textPr.Unifill.fill;
			result["Color"] = hexOf(fill && fill.color && fill.color.RGBA ? fill.color.RGBA : textPr.Color);
			result["Highlight"] = "";
		}
		if (paraPr) {
			state["interface"]["PrAlign"] = paraPr.Jc;
			result["Rtl"] = !!paraPr.Bidi;
			if (paraPr.Spacing) {
				result["LineRule"] = paraPr.Spacing.LineRule;
				result["Line"] = paraPr.Spacing.Line;
				result["SpacingBefore"] = paraPr.Spacing.Before;
				result["SpacingAfter"] = paraPr.Spacing.After;
			}
			// -1 no list, 0 bullets, 1 numbers
			result["List"] = paraPr.Bullet ? AscFormat.fGetListTypeFromBullet(paraPr.Bullet).Type : -1;
		}
		return result;
	}

	engine["setBold"] = function (value) { api.put_TextPrBold(value); };
	engine["setItalic"] = function (value) { api.put_TextPrItalic(value); };
	engine["setUnderline"] = function (value) { api.put_TextPrUnderline(value); };
	engine["setAlign"] = function (value) { api.put_PrAlign(value); };
	engine["setFontName"] = function (name) { api.put_TextPrFontName(name); };
	engine["setFontSize"] = function (size) { api.put_TextPrFontSize(size); };
	engine["setStrikeout"] = function (value) { api.put_TextPrStrikeout(value); };
	engine["setBaseline"] = function (value) { api.put_TextPrBaseline(value); };
	engine["setTextColor"] = function (hex) {
		if (hex) {
			api.put_TextColor(rgbColor(hex));
		} else {
			var auto = new Asc.asc_CColor();
			auto.Auto = true;
			api.put_TextColor(auto);
		}
	};
	// PDFs have no theme: only the standard colors (see engine.js' colorSchemeCommands)
	engine["getThemeColors"] = function () {
		return JSON.stringify({ "theme": [], "standard": standardColors() });
	};
	// The PDF editor's markers are markups (see markup)
	engine["setHighlight"] = function () {};
	engine["clearFormatting"] = function () { api.ClearFormating(); };
	engine["setList"] = function (type, subtype) { api.put_ListType(type, subtype); };
	engine["indent"] = function (increase) {
		if (increase)
			api.IncreaseIndent();
		else
			api.DecreaseIndent();
	};
	engine["setLineSpacing"] = function (rule, value) { api.put_PrLineSpacing(rule, value); };
	engine["setRtl"] = function (rtl) { api.asc_setRtlTextDirection(rtl); };
	engine["setParagraphSpacing"] = function (before, after) {
		api.put_LineSpacingBeforeAfter(0, before);
		api.put_LineSpacingBeforeAfter(1, after);
	};
	engine["getStyles"] = function () { return "[]"; };
	engine["setStyle"] = function () {};
	engine["getFonts"] = function () {
		var names = (AscFonts.g_font_infos || []).map(function (info) { return info.Name; });
		names.sort(function (a, b) { return a.localeCompare(b); });
		return JSON.stringify(names);
	};
	// The fonts of the text boxes
	engine["getDocumentFonts"] = function () {
		var fonts = {};
		viewer.pagesInfo.pages.forEach(function (info) {
			(info.drawings || []).forEach(function (drawing) {
				if (drawing.getAllFonts)
					drawing.getAllFonts(fonts);
			});
		});
		return JSON.stringify(documentFonts(Object.keys(fonts).map(shownFont)));
	};

	// ---------------------------------------------------------------------------------
	// Pictures, shapes and text boxes (of edited pages, pasted, signatures): fill, outline and
	// order, as in the other editors

	function selectedShapes() {
		return selectedDrawings().filter(function (item) { return item.drawing.IsDrawing && item.drawing.IsDrawing(); });
	}
	function shapeCommand(command) {
		return function () {
			finishComposing();
			var pages = selectedShapes().map(function (item) { return item.page; });
			command.apply(null, arguments);
			pages.forEach(function (page) { state["dirtyPages"][page] = true; });
		};
	}
	engine["drawingColors"] = function () { return drawingColorsJson(selectedShapes()); };
	// A color as "RRGGBB", "" for none
	engine["setShapeFill"] = shapeCommand(function (hex) { api.ShapeApply(shapeFill(hex)); });
	engine["setShapeOutline"] = shapeCommand(function (hex, width, dash) { api.ShapeApply(shapeOutline(hex, width, dash)); });
	engine["setShapeOpacity"] = shapeCommand(function (percent) { api.ShapeApply(shapeOpacity(percent)); });
	engine["setShapeShadow"] = shapeCommand(function (preset) { api.ShapeApply(shapeShadow(preset)); });
	engine["setTextVert"] = shapeCommand(function (vert) { api.ShapeApply(shapeTextVert(vert)); });
	// 0 to front, 1 forward, 2 to back, 3 backward
	engine["arrange"] = shapeCommand(function (level) {
		[api.shapes_bringToFront, api.shapes_bringForward, api.shapes_bringToBack, api.shapes_bringBackward][level].call(api);
	});
	// The PDF editor doesn't group (canGroup)
	engine["group"] = function () {};

	// Pictures to upload before sdkjs goes on (see sendImgUrls): their names in the images
	// directory; then the names the server gave them, in the same order
	engine["imageUploads"] = function () {
		return JSON.stringify(pendingUploads.length ? pendingUploads[0].names : []);
	};
	engine["finishImageUploads"] = function (json) {
		var upload = pendingUploads.shift();
		if (!upload)
			return;
		// Editing a page ends then, and repaints the page's thumbnail (see editPage)
		viewer.thumbnails = { _repaintPage: function () {} };
		try {
			upload.finish(JSON.parse(json));
		} finally {
			viewer.thumbnails = null;
		}
		allPagesChanged();
	};

	engine["takeImage"] = takeImage;

	// The next font of the file the graphics need, by its name in core's reader ("" for none); then the
	// name the engine gave it there (see Document::AddFileFonts)
	engine["takeFileFont"] = function () {
		var name = fileFontsToAdd[0];
		if (!name)
			window["eoFileFonts"] = false;
		return name ? name.substring(AscFonts.getEmbeddedFontPrefix().length) : "";
	};
	engine["fileFontAdded"] = function (drawn) { fileFonts[fileFontsToAdd.shift()].drawn = drawn; };

	// ---------------------------------------------------------------------------------
	// Contents, links, text

	// The file's contents (bookmarks): [{index, text, level}]
	var outline = [];
	engine["getOutline"] = function () {
		outline = [];
		var structure = viewer.file.getStructure() || [];
		structure.forEach(function (item) {
			outline.push({ page: item["page"], y: item["y"], text: item["description"], level: (item["level"] || 0) + 1 });
		});
		return JSON.stringify(outline.map(function (item, index) {
			return { "index": index, "text": item.text || "", "level": item.level };
		}));
	};
	engine["gotoOutline"] = function (index) {
		var item = outline[index];
		if (item)
			viewer.navigateToPage(item.page, item.y);
	};

	// The same as places: [{title, level, page, y}] (y in mm from the page's top)
	engine["getFileOutline"] = function () {
		return JSON.stringify((viewer.file.getStructure() || []).map(function (item) {
			return { "title": item["description"] || "", "level": (item["level"] || 0) + 1, "page": item["page"] || 0, "y": (item["y"] || 0) * PT_TO_MM };
		}));
	};

	// Links are followed when tapped (sdkjs): web addresses come in the state (openUrl), places
	// in the file too (navigate)
	engine["followLink"] = function () {};

	// Search in the text of all pages; the current match is selected
	var search = null;
	// The viewer searches once it has the text of all pages (its painting reads it)
	function loadAllText() {
		for (var i = 0; i < viewer.file.pages.length; ++i)
			loadText(i);
		viewer.pagesInfo.countTextPages = viewer.file.pages.length;
		viewer.isFullText = true;
	}
	engine["find"] = function (text, matchCase, wholeWords, forward) {
		loadAllText();
		var settings = new AscCommon.CSearchSettings();
		settings.SetText(text);
		settings.SetMatchCase(matchCase);
		settings.SetWholeWords(wholeWords);
		search = { "count": api.asc_findText(settings, forward) || 0, "current": -1, "replaced": -1 };
		var searchEngine = doc.SearchEngine;
		if (search["count"] && searchEngine.GetElementIndexById)
			search["current"] = searchEngine.GetElementIndexById(searchEngine.CurId);
		state["search"] = search;
	};
	engine["replace"] = function () {};

	// ---------------------------------------------------------------------------------
	// Redacting: areas and text are marked first, and what is under the marks is deleted from the
	// pages when they are applied (core). Saving only adds to the file, so what it had before has to
	// be taken out of it by who writes it (isRedacted).

	function pendingRedactions() {
		return doc.annots.filter(function (annot) { return annot.IsRedact() && !annot.GetRedactId(); });
	}
	// The selected text
	engine["redactSelection"] = function () {
		finishComposing();
		if (viewer.file.isSelectionUse())
			api.AddRedactBySelect();
		viewer.file.removeSelection();
	};
	// A rectangle of a page (mm), from corner to corner
	engine["redactArea"] = function (page, x1, y1, x2, y2) {
		finishComposing();
		// Marks are in the page's points
		var points = onPage(page, [x1, y1, x2, y1, x1, y2, x2, y2]).map(function (value) { return value / PT_TO_MM; });
		if (points.length !== 8)
			return;
		var xs = [points[0], points[2], points[4], points[6]], ys = [points[1], points[3], points[5], points[7]];
		var left = Math.min.apply(null, xs), right = Math.max.apply(null, xs), top = Math.min.apply(null, ys), bottom = Math.max.apply(null, ys);
		doc.DoAction(function () {
			doc.AddRedactAnnot([{ page: page, quads: [[left, top, right, top, left, bottom, right, bottom]] }]);
		}, AscDFH.historydescription_Pdf_AddAnnot);
	};
	// The corners of a match in the page's millimeters, from its first letter's top on along its line,
	// which may go in another direction (Ex, Ey), and the same below
	function corners(place) {
		var ex = place.Ex === undefined ? 1 : place.Ex, ey = place.Ey || 0;
		return [[0, 0], [place.W, 0], [0, place.H], [place.W, place.H]].map(function (corner) {
			return [place.X + corner[0] * ex - corner[1] * ey, place.Y + corner[0] * ey + corner[1] * ex];
		});
	}
	// sdkjs marks all matches as if their lines went to the right (MarkAllSearchElementsForRedact): the
	// words of others stayed, with the mark in another place. It still marks those of the texts it edits.
	function markMatches() {
		var elements = doc.SearchEngine.Elements, texts = {}, marks = [];
		Object.keys(elements).forEach(function (id) {
			if (elements[id] instanceof AscWord.Paragraph) {
				texts[id] = elements[id];
				return;
			}
			elements[id].forEach(function (place) {
				var quad = [];
				corners(place).forEach(function (corner) { quad.push(corner[0] / PT_TO_MM, corner[1] / PT_TO_MM); });
				marks.push({ page: place.PageNum, quads: [quad] });
			});
		});
		doc.DoAction(function () {
			doc.SearchEngine.Elements = texts;
			try {
				if (Object.keys(texts).length)
					doc.MarkAllSearchElementsForRedact();
			} finally {
				doc.SearchEngine.Elements = elements;
			}
			doc.AddRedactAnnot(marks);
		}, AscDFH.historydescription_Pdf_AddAnnot);
	}
	// A text wherever it is; what it gives: {found}
	engine["redactText"] = function (text, matchCase, wholeWords) {
		finishComposing();
		engine["find"](text, matchCase, wholeWords, true);
		var found = search["count"];
		if (found)
			markMatches();
		engine["endFind"]();
		return found;
	};
	engine["clearRedactions"] = function () {
		// Not api.RemoveAllRedact: it skips the mark after each one it takes out
		doc.DoAction(function () {
			pendingRedactions().forEach(function (annot) { doc.RemoveAnnot(annot.GetId()); });
		}, AscDFH.historydescription_Pdf_ContextMenuRemove);
	};
	engine["applyRedactions"] = function () {
		finishComposing();
		if (!pendingRedactions().length)
			return;
		for (var i = 0; i < viewer.file.pages.length; ++i)
			loadText(i);
		api.ApplyRedact();
		allPagesChanged();
	};
	engine["isRedacted"] = function () { return doc.HasAppliedRedact(); };
	engine["endFind"] = function () {
		api.asc_endFindText();
		searchMatch = [];
		search = null;
		state["search"] = null;
	};

	// The text of a page, for screen readers: its lines or, once it's editable, its text boxes:
	// [{text, left, top, right, bottom}]
	engine["textBlocks"] = function (page) {
		var file = viewer.file.pages[page], blocks = [];
		if (!file)
			return "[]";
		function add(text, points) {
			var xs = points.filter(function (value, i) { return i % 2 === 0; }), ys = points.filter(function (value, i) { return i % 2 === 1; });
			if (text.trim())
				blocks.push({ "text": text.trim(), "left": Math.min.apply(null, xs), "top": Math.min.apply(null, ys), "right": Math.max.apply(null, xs), "bottom": Math.max.apply(null, ys) });
		}
		if (file.isRecognized) {
			viewer.pagesInfo.pages[page].drawings.forEach(function (drawing) {
				if (drawing.IsShape() && drawing.transform && hasLetters(drawing))
					add(drawing.GetDocContent().GetText({ "ParaSeparator": "\n" }), drawingFrame(drawing.transform, drawing.extX, drawing.extY));
			});
			return JSON.stringify(blocks);
		}
		loadText(page);
		// As sdkjs reads it for the selection: each line from (x, y) in the direction (dx, dy), in mm
		var stream = viewer.file.getPageTextStream(page), scale = file.Dpi / 25.4;
		// Drawings of maps and the like have tens of thousands, which would hold up the app: a page to read hasn't
		while (stream && stream.pos < stream.size && blocks.length < 1000) {
			var x = stream.GetDouble(), y = stream.GetDouble(), isTurned = stream.GetChar();
			var dx = isTurned ? stream.GetDouble() : 1, dy = isTurned ? stream.GetDouble() : 0;
			var ascent = stream.GetDouble(), descent = stream.GetDouble(), width = stream.GetDouble(), text = "", points = [];
			for (var i = 0, count = stream.GetLong(); i < count; ++i) {
				if (i)
					stream.Skip(4);
				var code = stream.GetLong();
				stream.Skip(4);
				text += code === 0xFFFF ? " " : codeText(code);
			}
			[[0, -ascent], [width, -ascent], [width, descent], [0, descent]].forEach(function (corner) {
				points = points.concat(fromPage(page, (x + corner[0] * dx - corner[1] * dy) * scale, (y + corner[0] * dy + corner[1] * dx) * scale));
			});
			add(text, points);
		}
		return JSON.stringify(blocks);
	};
	function codeText(code) { return code > 0 && code <= 0x10FFFF ? String.fromCodePoint(code) : " "; }

	// ---------------------------------------------------------------------------------
	// Saving (Document::SavePdf): sdkjs' changes as edit commands, which core applies to the file

	engine["beforeSave"] = function () {};
	engine["savePdf"] = function () {
		var moved = [];
		viewer.pagesInfo.pages.forEach(function (page, i) {
			var file = viewer.file.pages[i], move = file && file.isRecognized && page.drawings && page.drawings.length ? savedMove(file.originIndex) : null;
			if (move)
				page.drawings.forEach(function (drawing) { moveSaved(drawing, move); moved.push(drawing); });
		});
		try {
			// A copy: Save's array is a view on a larger buffer, which the engine reads from its start
			var commands = viewer.Save();
			return commands ? new Uint8Array(commands) : null;
		} finally {
			moved.forEach(function (drawing) { delete drawing.draw; });
		}
	};
	// Core writes an edited page's objects from the corner of its paper (MediaBox), as if that
	// were always 0,0. Where it's another point (PDFs of Canva, cut pages) all would be moved: by
	// how many mm to move them back, to the right and down. A page of the file written alone says it.
	var savedMoves = {};
	function savedMove(origin) {
		if (origin === undefined || origin < 0)
			return null;
		if (savedMoves[origin] === undefined) {
			savedMoves[origin] = null;
			try {
				var alone = viewer.file.nativeFile["SplitPages"]([origin], null);
				var media = alone && pageBox(alone, "/MediaBox"), crop = media && pageBox(alone, "/CropBox");
				// A cut page's left edge is where core starts already
				var x = media && !crop ? media[0] : 0, y = media ? media[1] : 0;
				if (Math.abs(x) > 0.01 || Math.abs(y) > 0.01)
					savedMoves[origin] = { x: x * 25.4 / 72, y: -y * 25.4 / 72 };
			} catch (e) {
				console.error("page box: " + e);
			}
		}
		return savedMoves[origin];
	}
	function pageBox(file, name) {
		var first = name.charCodeAt(0), at = -1;
		search: while ((at = file.indexOf(first, at + 1)) >= 0) {
			for (var i = 1; i < name.length; ++i)
				if (file[at + i] !== name.charCodeAt(i))
					continue search;
			var numbers = /^\s*\[\s*([^\]]*)\]/.exec(String.fromCharCode.apply(null, file.subarray(at + name.length, at + name.length + 120)));
			var box = numbers ? numbers[1].trim().split(/\s+/).map(Number) : [];
			if (box.length === 4 && box.every(isFinite))
				return [Math.min(box[0], box[2]), Math.min(box[1], box[3])];
		}
		return null;
	}
	function moveSaved(drawing, move) {
		drawing.draw = function (graphics) {
			var page = graphics.m_arrayPages && graphics.m_arrayPages[graphics.m_lPagesCount - 1];
			// Written again, whatever was the last one
			function start(move) {
				page.eoMove = move;
				page.m_oTransform.sx = 2;
				page.transform(1, 0, 0, 1, 0, 0);
			}
			if (page)
				start(move);
			try {
				return Object.getPrototypeOf(drawing).draw.apply(drawing, arguments);
			} finally {
				if (page)
					start(null);
			}
		};
	}
	engine["afterSave"] = function (success) {
		// savesCopy: what is written is a copy, the document itself still isn't saved
		if (success && !engine["savesCopy"]) {
			doc.History.Reset_SavedIndex();
			// Else it counts as modified until something else is done, and is kept as a draft when it's left
			api.CheckChangedDocument();
		}
	};
	engine["getImagesDirectory"] = function () { return native["GetImagesPath"](); };

	// What the document editors have and PDFs don't
	["setTranslations", "setSpellLanguages", "setSpellCheck", "spellResults"].forEach(function (name) {
		engine[name] = function () {};
	});
	engine["takeSpellRequests"] = function () { return "[]"; };

	// ---------------------------------------------------------------------------------
	// Co-editing (engine.js' coEditingCommands): the server's file is opened again, as the first
	// open did, and the session's changes are applied as in the web editor; the engine starts
	// again on it (eoStartEngine)

	coEditingCommands(engine, api, allPagesChanged, true);
	var co = window["eoCoState"];
	// Nothing is laid out here (engine.js' restart leaves the document editor's silent mode)
	api.asc_SetSilentMode = function () {};
	// The engine opens the server's file after this command (Document::ReopenPdf), then
	// pdfReopened continues
	api._onOpenCommand = function (url) {
		var path = co.files[url];
		if (!path) {
			api.sendEvent("asc_onError", Asc.c_oAscError.ID.DownloadError, Asc.c_oAscError.Level.Critical);
			return;
		}
		window["eoPdfReopen"] = path;
	};
	engine["pdfReopened"] = function (path) {
		if (!path || !reopenPdf(api, path)) {
			api.sendEvent("asc_onError", Asc.c_oAscError.ID.DownloadError, Asc.c_oAscError.Level.Critical);
			return;
		}
		co.sendChangesToServer();
		co.loading = true;
		api.isDocumentLoadComplete = false;
		api.ServerImagesWaitComplete = true;
		api.isApplyChangesOnOpenEnabled = true;
		api.DocumentRenderer.isDocumentContentReady = true;
		api._openDocumentEndCallback();
	};

	// Start: the interface state, all pages to draw
	if (!co.loading)
		api.isDocumentLoadComplete = true;
	allPagesChanged();
}

window["eoOpenPdf"]();
})();
