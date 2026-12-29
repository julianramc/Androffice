// sdkjs side of the engine, run once after a document is opened (see Document::Open).
// Leaves docbuilder's builder mode, lays out the document (text documents: the first pages
// now, the others in slices, see tick) and draws tiles into graphics objects whose memory
// the native engine provides. Works for text documents and presentations: "pages" are the
// slides of a presentation (see the editor adapters below).
// Timers. sdkjs continues long work on timers, like the web editor's layout of the pages after
// the first ones; native.js ignores them. Here they wait in a queue the app runs in slices
// (eoEngine.tick), between its commands.
var timers = [];
var nextTimerId = 1;

window["setTimeout"] = function (callback, delay) {
	if (typeof callback !== "function")
		return 0;
	// Delays count: sdkjs gives up on the server's answers after one (locks, saving)
	var timer = { id: nextTimerId++, callback: callback, args: Array.prototype.slice.call(arguments, 2), due: Date.now() + (Number(delay) || 0) };
	timers.push(timer);
	return timer.id;
};

// sdkjs asks for styles of the page's elements here and there (co-editing); there are none
if (typeof window["getComputedStyle"] !== "function") {
	window["getComputedStyle"] = function () {
		return { getPropertyValue: function () { return ""; } };
	};
}

// Nor are there browser events to listen to
if (typeof document !== "undefined" && typeof document["addEventListener"] !== "function") {
	document["addEventListener"] = function () {};
	document["removeEventListener"] = function () {};
}

window["clearTimeout"] = function (id) {
	for (var i = 0; i < timers.length; ++i) {
		if (timers[i].id === id) {
			timers.splice(i, 1);
			return;
		}
	}
};

// Runs the timers queued so far that are due (not those they queue) for up to budget milliseconds
function runTimers(budget) {
	var end = Date.now() + budget;
	for (var count = timers.length; count > 0 && timers.length > 0 && Date.now() < end; --count) {
		var timer = timers.shift();
		if (timer.due > Date.now()) {
			timers.push(timer);
			continue;
		}
		try {
			timer.callback.apply(window, timer.args);
		} catch (e) {
			console.log("timer: " + e + "\n" + e.stack);
		}
	}
}

// Corners of a drawing's frame on the page, clockwise from the top left
function drawingFrame(matrix, extX, extY) {
	var points = [];
	[[0, 0], [extX, 0], [extX, extY], [0, extY]].forEach(function (corner) {
		points.push(matrix.TransformPointX(corner[0], corner[1]), matrix.TransformPointY(corner[0], corner[1]));
	});
	return points;
}

// The state's "drawings": frames of the selected pictures and shapes ([{drawing, page}]) with
// their rotation handle, or while they are moved, resized or rotated (controller's track
// objects), where they would go
// onePage: objects stay on the page of the selected ones while they are moved (presentations,
// whose tracks don't say their slide)
function drawingStates(selected, controller, onePage) {
	var page = selected.length ? selected[0].page : -1;
	var tracks = controller && controller.arrTrackObjects || [];
	if (tracks.length && page >= 0) {
		return tracks.map(function (track) {
			var source = track.originalObject || {};
			var extX = track.resizedExtX !== undefined ? track.resizedExtX : source.extX;
			var extY = track.resizedExtY !== undefined ? track.resizedExtY : source.extY;
			return { "page": typeof track.pageIndex === "number" && !onePage ? track.pageIndex : page, "points": drawingFrame(track.transform, extX, extY), "tracking": true };
		});
	}
	return selected.map(function (item) {
		var drawing = item.drawing;
		var result = { "page": item.page, "points": drawingFrame(drawing.transform, drawing.extX, drawing.extY),
			"canMove": !!(drawing.canMove && drawing.canMove()),
			"canResize": !!(drawing.canResize && drawing.canResize()) };
		// Rotation handle above the top edge, where sdkjs looks for it (hitToHandles)
		if (drawing.canRotate && drawing.canRotate()) {
			var distance = drawing.convertPixToMM(AscCommon.TRACK_DISTANCE_ROTATE);
			result["rotate"] = [drawing.transform.TransformPointX(drawing.extX / 2, -distance),
				drawing.transform.TransformPointY(drawing.extX / 2, -distance)];
		}
		return result;
	});
}

// sdkjs' drawing states (moving, resizing and rotating shapes) read the global mouse state,
// which the web editor updates for each mouse event. type: 0 down, 1 move, 2 up
function mouseEvent(type, clickCount, addToSelection, extend) {
	var global = AscCommon.global_mouseEvent;
	var e = new AscCommon.CMouseEventHandler();
	// The spreadsheet editor's controller reads browser-style fields (button, ctrlKey, isLocked)
	e.button = e.Button = global.Button = 0;
	e.metaKey = false;
	e.ClickCount = global.ClickCount = clickCount;
	e.CtrlKey = e.ctrlKey = global.CtrlKey = !!addToSelection;
	e.ShiftKey = e.shiftKey = global.ShiftKey = !!extend;
	global.AltKey = false;
	if (type === 0) {
		e.Type = global.Type = AscCommon.g_mouse_event_type_down;
		global.IsPressed = true;
		global.IsLocked = true;
	} else if (type === 1) {
		e.Type = global.Type = AscCommon.g_mouse_event_type_move;
		// The web editor locks the mouse while a button is down; drags of shapes need it
		e.IsPressed = true;
		e.IsLocked = e.isLocked = true;
	} else {
		e.Type = global.Type = AscCommon.g_mouse_event_type_up;
		global.IsPressed = false;
		global.IsLocked = false;
	}
	return e;
}

function rgbColor(hex) {
	var result = new Asc.asc_CColor();
	result.asc_putType(Asc.c_oAscColor.COLOR_TYPE_SRGB);
	result.asc_putR(parseInt(hex.substring(0, 2), 16));
	result.asc_putG(parseInt(hex.substring(2, 4), 16));
	result.asc_putB(parseInt(hex.substring(4, 6), 16));
	return result;
}

// A color of the commands: "RRGGBB", or "theme:N", the Nth of the theme's colors (see
// getThemeColors in colorSchemeCommands), which changes with the document's color scheme
function ascColor(value) {
	var theme = /^theme:(\d+)$/.exec(value);
	if (!theme)
		return rgbColor(value);
	var result = new Asc.asc_CColor();
	result.asc_putType(Asc.c_oAscColor.COLOR_TYPE_SCHEME);
	result.asc_putValue(parseInt(theme[1], 10));
	return result;
}

function hexOfRgb(r, g, b) {
	return ((1 << 24) + (r << 16) + (g << 8) + b).toString(16).slice(1).toUpperCase();
}

// The standard colors of web-apps' palettes, as "RRGGBB"
function standardColors() {
	return AscCommon.g_oStandartColors.map(function (color) { return hexOfRgb(color.R, color.G, color.B); });
}

// Shape properties with a fill: a color (see ascColor), or "" for none
function shapeFill(hex) {
	var fill = new Asc.asc_CShapeFill();
	if (hex) {
		var solid = new Asc.asc_CFillSolid();
		solid.asc_putColor(ascColor(hex));
		fill.asc_putType(Asc.c_oAscFill.FILL_TYPE_SOLID);
		fill.asc_putFill(solid);
	} else {
		fill.asc_putType(Asc.c_oAscFill.FILL_TYPE_NOFILL);
	}
	var properties = new Asc.asc_CShapeProperty();
	properties.asc_putFill(fill);
	return properties;
}

// Shape properties with an outline: a color (see ascColor; "" for none) and a width in mm
function shapeOutline(hex, width, dash) {
	var stroke = new Asc.asc_CStroke();
	if (hex) {
		stroke.asc_putType(Asc.c_oAscStrokeType.STROKE_COLOR);
		stroke.asc_putColor(ascColor(hex));
		stroke.asc_putWidth(width);
		// Asc.c_oDashType (solid, sysDot, sysDash, dash, ...)
		if (typeof dash === "number" && dash >= 0)
			stroke.asc_putPrstDash(dash);
	} else {
		stroke.asc_putType(Asc.c_oAscStrokeType.STROKE_NONE);
	}
	var properties = new Asc.asc_CShapeProperty();
	properties.asc_putStroke(stroke);
	return properties;
}

// ---------------------------------------------------------------------------------
// Ink. The app draws a stroke itself while the pen touches the screen (each of its points
// through sdkjs would come too late to write with) and adds it whole when the pen is lifted:
// a freeform shape, as sdkjs' own pen makes them, so other editors show and erase it too.
// Strokes are cubic Bezier curves in page millimeters: [x, y] of the start, then six numbers
// for each curve (its two control points and its end).

// sdkjs' pen: a color ("RRGGBB"), a width in mm and an opacity (0-1), with round ends
function inkPen(hex, width, opacity) {
	var stroke = new Asc.asc_CStroke();
	stroke.asc_putType(Asc.c_oAscStrokeType.STROKE_COLOR);
	stroke.asc_putColor(rgbColor(hex));
	stroke.asc_putWidth(width);
	// sdkjs takes a pen without it as invisible
	stroke.asc_putTransparent(Math.round(255 * (opacity === undefined ? 1 : opacity)));
	stroke.asc_putLinejoin(AscFormat.LineJoinType.Round);
	stroke.asc_putLinecap(1); // round (the files' "rnd")
	var pen = AscFormat.CorrectUniStroke(stroke);
	pen.Fill.check(AscFormat.GetDefaultTheme(), AscFormat.GetDefaultColorMap());
	return pen;
}

// Adds a stroke as sdkjs' pen does: through its states for freeform lines, which get the
// stroke's curves instead of the pointer's places. toPage (if given) turns the points into the
// controller's own coordinates.
function addInkStroke(api, controller, page, points, pen) {
	var drawer = api.inkDrawer, before = drawer.getState();
	// On, without telling the editor (which would leave the text and select drawings)
	drawer.restoreState({ state: 1, pen: pen, silentMode: true });
	try {
		var last = points.length - 2;
		new AscFormat.PolyLineAddState(controller).onMouseDown(mouseEvent(0, 1), points[0], points[1], page);
		var track = controller.arrTrackObjects[0];
		track.arrPoint.length = 0;
		track.continuousRanges.length = 0;
		for (var i = 0; i < points.length; i += 2)
			track.addPoint(points[i], points[i + 1]);
		controller.curState.onMouseUp(mouseEvent(2, 1), points[last], points[last + 1], page);
	} finally {
		drawer.restoreState(before);
	}
}

// A stroke as a line of points (its curves in short segments)
function inkPolyline(points) {
	var STEPS = 8, line = [points[0], points[1]];
	for (var i = 2; i + 5 < points.length; i += 6) {
		var x0 = points[i - 2], y0 = points[i - 1];
		for (var step = 1; step <= STEPS; ++step) {
			var t = step / STEPS, u = 1 - t, a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
			line.push(a * x0 + b * points[i] + c * points[i + 2] + d * points[i + 4], a * y0 + b * points[i + 1] + c * points[i + 3] + d * points[i + 5]);
		}
	}
	return line;
}

// A freeform shape's lines on its page ([[x, y, ...], ...]), or null if it isn't ink: closed
// shapes and the ready-made ones (lines, arrows) aren't
function inkLines(drawing) {
	var geometry = drawing.spPr && drawing.spPr.geometry;
	if (!geometry || geometry.preset || !drawing.isInk || !drawing.isInk() || !drawing.transform)
		return null;
	var lines = [], line = null;
	geometry.pathLst.forEach(function (path) {
		path.ArrPathCommand.forEach(function (command) {
			if (command.id === AscFormat.moveTo || !line) {
				line = [command.X, command.Y];
				lines.push(line);
				return;
			}
			var last = line.length - 2, x = line[last], y = line[last + 1];
			if (command.id === AscFormat.bezier4) {
				line.push.apply(line, inkPolyline([x, y, command.X0, command.Y0, command.X1, command.Y1, command.X2, command.Y2]).slice(2));
			} else if (command.id === AscFormat.bezier3) {
				var c1x = x + (command.X0 - x) * 2 / 3, c1y = y + (command.Y0 - y) * 2 / 3;
				var c2x = command.X1 + (command.X0 - command.X1) * 2 / 3, c2y = command.Y1 + (command.Y0 - command.Y1) * 2 / 3;
				line.push.apply(line, inkPolyline([x, y, c1x, c1y, c2x, c2y, command.X1, command.Y1]).slice(2));
			} else if (command.id === AscFormat.lineTo) {
				line.push(command.X, command.Y);
			}
		});
	});
	var matrix = drawing.transform;
	return lines.map(function (points) {
		var moved = [];
		for (var i = 0; i < points.length; i += 2)
			moved.push(matrix.TransformPointX(points[i], points[i + 1]), matrix.TransformPointY(points[i], points[i + 1]));
		return moved;
	});
}

// The distance between two segments (0 if they cross)
function segmentDistance(ax, ay, bx, by, cx, cy, dx, dy) {
	function side(px, py, qx, qy, x, y) { return (qx - px) * (y - py) - (qy - py) * (x - px); }
	if (side(ax, ay, bx, by, cx, cy) * side(ax, ay, bx, by, dx, dy) < 0 && side(cx, cy, dx, dy, ax, ay) * side(cx, cy, dx, dy, bx, by) < 0)
		return 0;
	function toSegment(x, y, px, py, qx, qy) {
		var length = (qx - px) * (qx - px) + (qy - py) * (qy - py);
		var t = length > 0 ? Math.max(0, Math.min(1, ((x - px) * (qx - px) + (y - py) * (qy - py)) / length)) : 0;
		return Math.hypot(x - px - t * (qx - px), y - py - t * (qy - py));
	}
	return Math.min(toSegment(ax, ay, cx, cy, dx, dy), toSegment(bx, by, cx, cy, dx, dy), toSegment(cx, cy, ax, ay, bx, by), toSegment(dx, dy, ax, ay, bx, by));
}

// Whether the eraser's way (a line of points) comes nearer than radius to one of the lines
function touchesInk(lines, way, radius) {
	return lines.some(function (line) {
		for (var i = 0; i < line.length; i += 2) {
			var next = Math.min(i + 2, line.length - 2);
			for (var j = 0; j < way.length; j += 2) {
				var after = Math.min(j + 2, way.length - 2);
				if (segmentDistance(line[i], line[i + 1], line[next], line[next + 1], way[j], way[j + 1], way[after], way[after + 1]) <= radius)
					return true;
			}
		}
		return false;
	});
}

// The commands of documents, presentations and spreadsheets. editor: {controller(page), the
// drawings of a page; remove(drawings, page), in one step; changed(page)}
function inkCommands(engine, api, editor) {
	engine["addInk"] = function (page, points, hex, width, opacity) {
		var controller = points.length >= 8 && editor.controller(page);
		if (!controller)
			return;
		// Where the cursor is stays (documents: sdkjs selects what is added to the text)
		var place = editor.savePlace ? editor.savePlace() : null;
		addInkStroke(api, controller, page, points, inkPen(hex, width, opacity));
		if (place)
			editor.restorePlace(place);
		editor.changed(page);
	};
	// Erases the strokes the eraser touched on its way (a line of points, mm); whole ones, as
	// sdkjs' eraser. Undone at once.
	engine["eraseInk"] = function (page, way, radius) {
		var controller = editor.controller(page);
		if (!controller)
			return;
		var touched = controller.getDrawingObjects(page).filter(function (drawing) {
			var lines = inkLines(drawing);
			return lines && touchesInk(lines, way, radius + (drawing.pen && drawing.pen.w ? drawing.pen.w / 72000 : 0));
		});
		if (!touched.length)
			return;
		editor.remove(touched, page);
		editor.changed(page);
	};
}

// sdkjs' print drawing of spreadsheets, which draws sheet tiles, moves what it draws to a
// printed page's place (its margins, its first cell) with a base transform (SetBaseTransform),
// which core's graphics haven't. Tiles draw the sheet at its own places: the transform is kept
// (sdkjs reads it back) but not applied. Some callers don't check for it (cell fills, pictures
// in cells).
AscCommon.CNativeGraphics.prototype.SetBaseTransform = function (matrix) {
	this.m_oBaseTransform = matrix || null;
};

// Symbol's and Wingdings' characters (bullets) in the font that stands in for them (OpenSymbol):
// sdkjs' own graphics take its glyphs for them (GetReplaceGlyph), core's draw the codes as they
// are, letters ("§", "v", "Ø", "ü")
(function (graphics) {
	var fonts = AscFonts.g_fontApplication;
	function setReplace(target, name) {
		var info = { Name: "", Replace: null };
		if (typeof name === "string" && fonts.g_fontDictionary.ChangeGlyphsMap[name])
			fonts.GetFontInfoName(name, info);
		target.eoReplace = info.Replace;
	}
	function replaced(target, code) {
		return target.eoReplace ? fonts.GetReplaceGlyph(code, target.eoReplace) : code;
	}
	var setFont = graphics.SetFont;
	graphics.SetFont = function (font) {
		setReplace(this, font && font.FontFamily && font.FontFamily.Name);
		return setFont.apply(this, arguments);
	};
	var setFontInternal = graphics.SetFontInternal;
	graphics.SetFontInternal = function (name) {
		setReplace(this, name);
		return setFontInternal.apply(this, arguments);
	};
	graphics.FillText = function (x, y, text) {
		this.Native["FillText"](x, y, replaced(this, text.charCodeAt(0)));
	};
	graphics.FillText2 = function (x, y, text, cropX, cropW) {
		this.Native["FillText2"](x, y, replaced(this, text.charCodeAt(0)), cropX, cropW);
	};
	graphics.FillTextCode = function (x, y, code) {
		this.Native["FillTextCode"](x, y, replaced(this, code));
	};
})(AscCommon.CNativeGraphics.prototype);

// A picture of which a part shows (srcRect). sdkjs tells graphics that aren't a canvas where all of
// the picture goes (put_TextureBounds), but core's raster ones, which draw the tiles, fit a texture to the
// path it fills: the whole picture showed, squeezed. It's drawn whole, cut by the shape's path.
// For the others (a PDF), one that is also stretched over all of its frame, as Word writes them:
// sdkjs then gives the frame as the picture's place. Stretching so is what it does without it.
(function (drawer) {
	var fillStroke = drawer.drawFillStroke;
	function isWhole(rect) { return !rect.l && !rect.t && rect.r === 100 && rect.b === 100; }
	function partOf(target) {
		var fill = target.bIsTexture && target.UniFill ? target.UniFill.fill : null;
		return fill && fill.srcRect && !fill.tile && !isWhole(fill.srcRect) ? fill : null;
	}
	// Filling it uses up the path, which the outline needs
	["_s", "_m", "_l", "_c", "_c2", "_z"].forEach(function (name) {
		var original = drawer[name];
		drawer[name] = function () {
			if (name === "_s")
				this.eoPath = partOf(this) ? [] : null;
			if (this.eoPath)
				this.eoPath.push([name, arguments]);
			return original.apply(this, arguments);
		};
	});
	function fillPart(target, fill) {
		var graphics = target.Graphics, x = target.min_x, y = target.min_y, width = target.max_x - x, height = target.max_y - y;
		var whole = AscCommon.getFillRect(x, y, width, height, fill.srcRect);
		graphics.SaveGrState();
		graphics.clip();
		// Also tells core that there is a clip to take back
		graphics.AddClipRect(x, y, width, height);
		graphics._s();
		graphics._m(whole.x, whole.y);
		graphics._l(whole.x + whole.w, whole.y);
		graphics._l(whole.x + whole.w, whole.y + whole.h);
		graphics._l(whole.x, whole.y + whole.h);
		graphics._z();
		graphics.put_brushTexture(AscCommon.getFullImageSrc2(fill.RasterImageId), 0);
		graphics.put_BrushTextureAlpha(target.UniFill.transparent);
		graphics.df();
		graphics._e();
		graphics.RestoreGrState();
	}
	drawer.drawFillStroke = function (isFilled, mode, isOutlined) {
		var fill = partOf(this), stretch = fill && fill.stretch, graphics = this.Graphics;
		if (!fill)
			return fillStroke.apply(this, arguments);
		if (isFilled && mode !== "none" && !this.bIsNoFillAttack && !fill.canvas && this.eoPath && graphics.isNativeDrawer()) {
			fillPart(this, fill);
			if (!isOutlined || this.bIsNoStrokeAttack)
				return;
			this.eoPath.forEach(function (step) { graphics[step[0]].apply(graphics, step[1]); });
			return fillStroke.call(this, false, mode, true);
		}
		if (!stretch || !stretch.fillRect || !isWhole(stretch.fillRect))
			return fillStroke.apply(this, arguments);
		fill.stretch = null;
		try {
			return fillStroke.apply(this, arguments);
		} finally {
			fill.stretch = stretch;
		}
	};
})(AscCommon.CShapeDrawer.prototype);

// A picture the app copied into the document's images directory, as if loaded: sdkjs' image
// loader would load it in a browser
function preloadImage(api, name, width, height) {
	var image = new AscFonts.CImage(name);
	image.Image = { "width": width, "height": height };
	image.Status = AscFonts.ImageLoadStatus.Complete;
	api.ImageLoader.map_image_index[name] = image;
}

// Pictures sdkjs has as data URLs become files of the images directory: the engine writes them
// after the command (eoEngine.takeImage, see Document::Execute and RenderTile) under the names
// given now, each one a file of its own. (Core's graphics draw data URLs through one file,
// which its renderer keeps by its path, so all of them would show the first one.)
var pendingImages = [];
var imageCount = 0;
function imageFile(url, prefix) {
	var type = /^data:image\/(png|jpeg|gif|bmp|svg)/.exec(url);
	var name = (prefix || "scan") + "-" + Date.now().toString(36) + "-" + (++imageCount) + "." + (type ? type[1].replace("jpeg", "jpg") : "png");
	pendingImages.push({ name: name, data: url.substring(url.indexOf(",") + 1) });
	window["eoImages"] = true;
	return name;
}
function takeImage() {
	var image = pendingImages.shift();
	window["eoImages"] = pendingImages.length > 0;
	return image ? image.name + "\n" + image.data : "";
}

// Textures given as data URLs (sdkjs' texture presets; patterns as "data:onlyoffice_hatch,"
// and their pixels, RGBA): a file each, by imageFile. A pattern becomes a BMP.
(function (graphics) {
	var putTexture = graphics.put_brushTexture;
	var files = {};
	function bmpOfHatch(base64) {
		var rgba = AscCommon.Base64.decode(base64);
		var size = Math.round(Math.sqrt(rgba.length / 4));
		var header = 54, length = header + rgba.length;
		var bmp = new Uint8Array(length);
		function put32(offset, value) {
			for (var i = 0; i < 4; i++)
				bmp[offset + i] = (value >>> (8 * i)) & 0xFF;
		}
		bmp[0] = 0x42; bmp[1] = 0x4D;
		put32(2, length); put32(10, header); put32(14, 40);
		put32(18, size); put32(22, -size); // rows from the top
		bmp[26] = 1; bmp[28] = 32;
		put32(34, rgba.length);
		for (var p = 0; p < rgba.length; p += 4) {
			bmp[header + p] = rgba[p + 2];
			bmp[header + p + 1] = rgba[p + 1];
			bmp[header + p + 2] = rgba[p];
			bmp[header + p + 3] = rgba[p + 3];
		}
		return "data:image/bmp;base64," + AscCommon.Base64.encode(bmp);
	}
	graphics.put_brushTexture = function (src, mode) {
		if (typeof src === "string" && src.indexOf("data:") === 0) {
			if (!files[src]) {
				var hatch = src.indexOf("data:onlyoffice_hatch,") === 0;
				files[src] = imageFile(hatch ? bmpOfHatch(src.substring(src.indexOf(",") + 1)) : src, hatch ? "pattern" : "texture");
			}
			src = files[src];
		}
		return putTexture.call(this, src, mode);
	};
})(AscCommon.CNativeGraphics.prototype);

// The size of a picture given as a data URL, once each: sdkjs asks for a texture's on each
// drawing, and core writes the picture to a temporary file every time
(function (native) {
	var originalSize = native && native["GetImageOriginalSize"];
	if (!originalSize)
		return;
	var sizes = {};
	native["GetImageOriginalSize"] = function (src) {
		if (typeof src !== "string" || src.indexOf("data:") !== 0)
			return originalSize.call(native, src);
		if (!(src in sizes))
			sizes[src] = originalSize.call(native, src);
		return sizes[src];
	};
})(window["native"]);

// Hit testing of shapes and pictures. sdkjs builds a shape's outline on a canvas and asks
// isPointInPath; native.js's canvas always answers no, so nothing can be tapped. This context
// records the path (curves as line segments) and answers with the nonzero winding rule.
function createHitContext() {
	var CURVE_STEPS = 16;
	var subpaths = [];
	var current = null;

	function point() {
		return current ? [current[current.length - 2], current[current.length - 1]] : [0, 0];
	}

	var context = {
		beginPath: function () { subpaths = []; current = null; },
		moveTo: function (x, y) { current = [x, y]; subpaths.push(current); },
		lineTo: function (x, y) {
			if (!current)
				context.moveTo(x, y);
			else
				current.push(x, y);
		},
		quadraticCurveTo: function (cx, cy, x, y) {
			var start = point();
			for (var i = 1; i <= CURVE_STEPS; ++i) {
				var t = i / CURVE_STEPS, u = 1 - t;
				context.lineTo(u * u * start[0] + 2 * u * t * cx + t * t * x, u * u * start[1] + 2 * u * t * cy + t * t * y);
			}
		},
		bezierCurveTo: function (c1x, c1y, c2x, c2y, x, y) {
			var start = point();
			for (var i = 1; i <= CURVE_STEPS; ++i) {
				var t = i / CURVE_STEPS, u = 1 - t;
				context.lineTo(u * u * u * start[0] + 3 * u * u * t * c1x + 3 * u * t * t * c2x + t * t * t * x,
					u * u * u * start[1] + 3 * u * u * t * c1y + 3 * u * t * t * c2y + t * t * t * y);
			}
		},
		rect: function (x, y, w, h) {
			context.moveTo(x, y); context.lineTo(x + w, y); context.lineTo(x + w, y + h); context.lineTo(x, y + h); context.closePath();
		},
		closePath: function () {
			if (current && current.length > 2)
				current.push(current[0], current[1]);
		},
		isPointInPath: function (px, py) {
			var winding = 0;
			subpaths.forEach(function (path) {
				// Subpaths are filled as if closed
				var n = path.length;
				for (var i = 0; i < n; i += 2) {
					var x0 = path[i], y0 = path[i + 1];
					var x1 = path[(i + 2) % n], y1 = path[(i + 3) % n];
					if (y0 <= py) {
						if (y1 > py && (x1 - x0) * (py - y0) - (px - x0) * (y1 - y0) > 0)
							++winding;
					} else if (y1 <= py && (x1 - x0) * (py - y0) - (px - x0) * (y1 - y0) < 0) {
						--winding;
					}
				}
			});
			return winding !== 0;
		}
	};
	// Canvas calls that don't change the path
	["save", "restore", "fill", "stroke", "clip", "setTransform", "transform", "translate", "scale", "rotate",
		"arc", "arcTo", "ellipse", "fillRect", "strokeRect", "clearRect", "setLineDash"].forEach(function (name) {
		context[name] = function () {};
	});
	return context;
}

// A comment (sdkjs' asc_CCommentData*) as JSON: text, author, time, solved, replies
function commentJson(id, data, place) {
	var replies = [];
	for (var i = 0; i < data.asc_getRepliesCount(); i++) {
		var reply = data.asc_getReply(i);
		replies.push({ "text": reply.asc_getText() || "", "user": reply.asc_getUserName() || "", "time": String(reply.asc_getTime() || "") });
	}
	var result = {
		"id": String(id), "text": data.asc_getText() || "", "user": data.asc_getUserName() || "",
		"time": String(data.asc_getTime() || ""), "quote": data.asc_getQuoteText() || "",
		"solved": !!data.asc_getSolved(), "replies": replies
	};
	for (var key in place)
		result[key] = place[key];
	return result;
}

// New comment data (sdkjs' asc_CCommentData*) from the current user
function newCommentData(Type, user, text) {
	var data = new Type();
	data.asc_putText(text);
	data.asc_putUserId(user["id"]);
	data.asc_putUserName(user["name"]);
	data.asc_putTime(String(Date.now()));
	return data;
}

// The fill or outline color (sdkjs' CUniFill) as "RRGGBB": "" for none, null for other fills
// (pictures, gradients, patterns)
function uniFillHex(fill) {
	if (!fill || !fill.fill || fill.isNoFill())
		return "";
	if (fill.fill.type !== Asc.c_oAscFill.FILL_TYPE_SOLID)
		return null;
	var color = fill.getRGBAColor();
	return hexOfRgb(color.R, color.G, color.B);
}

// The fill and outline of the first of the selected drawings ([{drawing}]), as JSON
// {fill, outline} (see uniFillHex), and the direction of its text (vert, see shapeTextVert;
// null without text); "null" without one
// What fills, outlines and opacity of charts go to (setChartPart): "chart" (the whole chart) or
// "plotArea". sdkjs gives them to the part selected inside the chart (the plot area, a series,
// ... after another tap), or else the whole chart: chartParts selects the chosen one.
var chartPart = "chart";
function isChart(drawing) {
	return drawing.getObjectType() === AscDFH.historyitem_type_ChartSpace;
}
function chartParts(selected) {
	selected.forEach(function (item) {
		if (!isChart(item.drawing))
			return;
		item.drawing.resetSelection(false);
		if (chartPart === "plotArea" && item.drawing.chart && item.drawing.chart.plotArea)
			item.drawing.selection.plotArea = item.drawing.chart.plotArea;
	});
}
// The drawing's part that has the fill and outline (see chartPart)
function filledPart(drawing) {
	return isChart(drawing) && chartPart === "plotArea" && drawing.chart && drawing.chart.plotArea ? drawing.chart.plotArea : drawing;
}
function fillOf(drawing) {
	var part = filledPart(drawing);
	return part.brush || (part.spPr && part.spPr.Fill);
}
function lineOf(drawing) {
	var part = filledPart(drawing);
	return part.pen || (part.spPr && part.spPr.ln);
}

function opacityOf(fill) {
	return fill && typeof fill.transparent === "number" ? Math.round(fill.transparent / 2.55) : 100;
}

function shadowOf(drawing) {
	if (isChart(drawing) || !drawing.getOuterShdwAsc)
		return null;
	var shadow = drawing.getOuterShdwAsc();
	return shadow ? (shadow.getPreset() || "custom") : "";
}

function drawingColorsJson(selected) {
	var drawing = selected.length ? selected[0].drawing : null;
	if (!drawing)
		return "null";
	var line = lineOf(drawing);
	var bodyPr = drawing.getObjectType() === AscDFH.historyitem_type_Shape && drawing.getBodyPr ? drawing.getBodyPr() : null;
	return JSON.stringify({
		"fill": uniFillHex(fillOf(drawing)),
		"outline": line ? uniFillHex(line.Fill) : "",
		// The outline's width (mm; EMUs in sdkjs) and dash (Asc.c_oDashType, solid without one)
		"outlineWidth": line && typeof line.w === "number" ? line.w / 36000 : null,
		"outlineDash": line && typeof line.prstDash === "number" ? line.prstDash : Asc.c_oDashType.solid,
		// The fill's opacity (percent) and the shadow's preset ("" none, "custom" another one;
		// null: charts, which sdkjs gives no shadows)
		"opacity": opacityOf(fillOf(drawing)),
		"chartPart": isChart(drawing) ? chartPart : null,
		"shadow": shadowOf(drawing),
		"vert": bodyPr ? (bodyPr.vert != null ? bodyPr.vert : AscFormat.nVertTThorz) : null
	});
}

// Shape properties with the fill's opacity (percent; its color and kind stay), as web-apps sets it
function shapeOpacity(percent) {
	var fill = new Asc.asc_CShapeFill();
	fill.asc_putTransparent(Math.round(percent * 2.55));
	var properties = new Asc.asc_CShapeProperty();
	properties.asc_putFill(fill);
	return properties;
}

// Shape properties with an outer shadow: web-apps' presets by where it falls ("tl", "t", "tr",
// "l", "ctr", "r", "bl", "b", "br"), "" for none
function shapeShadow(preset) {
	var properties = new Asc.asc_CShapeProperty();
	var shadow = null;
	if (preset) {
		shadow = new Asc.asc_CShadowProperty();
		shadow.putPreset(preset);
	}
	properties.asc_putShadow(shadow);
	return properties;
}

// Shape properties with the direction of the text: 1 horizontal, 3 rotated down, 4 rotated up
// (AscFormat.nVertTT*)
function shapeTextVert(vert) {
	var properties = new Asc.asc_CShapeProperty();
	properties.asc_putVert(vert);
	return properties;
}

// Fills of shapes and slide backgrounds, as JSON:
//   {type: "none"}, {type: "solid", color},
//   {type: "gradient", radial, angle (degrees, linear ones), stops: [{color, position (0 to 100)}]},
//   {type: "pattern", pattern (index in getFillResources' patterns), foreground, background},
//   {type: "texture", texture (index in its textures)},
//   {type: "picture", picture (a file the app copied into the images directory; none keeps the
//    shape's), width, height (its size in pixels), tile}
// Colors as in ascColor; in what getFill reports "RRGGBB".
function ascFill(api, fill) {
	var result = new Asc.asc_CShapeFill();
	switch (fill["type"]) {
	case "solid":
		return shapeFill(fill["color"]).asc_getFill();
	case "gradient":
		var gradient = new Asc.asc_CFillGrad();
		var stops = fill["stops"];
		gradient.asc_putColors(stops.map(function (stop) { return ascColor(stop["color"]); }));
		gradient.asc_putPositions(stops.map(function (stop) { return Math.round(stop["position"] * 1000); }));
		if (fill["radial"]) {
			gradient.asc_putGradType(Asc.c_oAscFillGradType.GRAD_PATH);
			gradient.asc_putPathType(0);
		} else {
			gradient.asc_putGradType(Asc.c_oAscFillGradType.GRAD_LINEAR);
			gradient.asc_putLinearAngle(Math.round((fill["angle"] || 0) * 60000));
			gradient.asc_putLinearScale(true);
		}
		result.asc_putType(Asc.c_oAscFill.FILL_TYPE_GRAD);
		result.asc_putFill(gradient);
		return result;
	case "pattern":
		var pattern = new Asc.asc_CFillHatch();
		pattern.asc_putPatternType(fill["pattern"]);
		pattern.asc_putColorFg(ascColor(fill["foreground"]));
		pattern.asc_putColorBg(ascColor(fill["background"]));
		result.asc_putType(Asc.c_oAscFill.FILL_TYPE_PATT);
		result.asc_putFill(pattern);
		return result;
	case "texture":
	case "picture":
		var picture = new Asc.asc_CFillBlip();
		if (fill["type"] === "texture") {
			// In sdkjs' image loader at once: the document editor applies a texture after its
			// picture loaded (in a browser), else when the next one is applied
			var texture = AscCommon.g_oUserTexturePresets[fill["texture"]];
			if (texture && !api.ImageLoader.map_image_index[texture]) {
				var size = window["native"] && window["native"]["GetImageOriginalSize"] ? window["native"]["GetImageOriginalSize"](texture) : null;
				preloadImage(api, texture, size ? size["W"] : 1, size ? size["H"] : 1);
			}
			picture.asc_putTextureId(fill["texture"]);
			picture.setType(Asc.c_oAscFillBlipType.TILE);
		} else {
			// Without a picture, the shape's stays: only stretched or tiled changes
			if (fill["picture"]) {
				preloadImage(api, fill["picture"], fill["width"], fill["height"]);
				picture.asc_putUrl(fill["picture"]);
			}
			picture.setType(fill["tile"] ? Asc.c_oAscFillBlipType.TILE : Asc.c_oAscFillBlipType.STRETCH);
		}
		result.asc_putType(Asc.c_oAscFill.FILL_TYPE_BLIP);
		result.asc_putFill(picture);
		return result;
	default:
		return shapeFill("").asc_getFill();
	}
}

// A fill (sdkjs' CUniFill, its colors calculated) as ascFill's JSON
function fillJson(fill) {
	if (!fill || !fill.fill || fill.isNoFill())
		return { "type": "none" };
	var f = fill.fill;
	function hex(color) {
		var rgba = color && (color.getRGBAColor ? color.getRGBAColor() : color.RGBA);
		return rgba ? hexOfRgb(rgba.R, rgba.G, rgba.B) : "000000";
	}
	switch (f.type) {
	case Asc.c_oAscFill.FILL_TYPE_SOLID:
		return { "type": "solid", "color": uniFillHex(fill) };
	case Asc.c_oAscFill.FILL_TYPE_GRAD:
		return {
			"type": "gradient", "radial": !!f.path, "angle": f.lin ? f.lin.angle / 60000 : 0,
			"stops": f.colors.map(function (stop) { return { "color": hex(stop.color), "position": stop.pos / 1000 }; })
		};
	case Asc.c_oAscFill.FILL_TYPE_PATT:
		return { "type": "pattern", "pattern": f.ftype, "foreground": hex(f.fgClr), "background": hex(f.bgClr) };
	case Asc.c_oAscFill.FILL_TYPE_BLIP:
		var texture = AscCommon.g_oUserTexturePresets.indexOf(f.RasterImageId);
		return texture >= 0 ? { "type": "texture", "texture": texture } : { "type": "picture", "tile": !!f.tile };
	default:
		return { "type": "none" };
	}
}

// What fills are made of: the patterns, each 8 x 8 pixels as "0" (foreground) and "1"
// (background) by rows, and the textures as data URLs (PNG)
function fillResourcesJson() {
	var patterns = [];
	AscCommon.global_hatch_names.forEach(function (name) {
		// sdkjs' brush of the pattern in black on white: its pixels (RGBA)
		var data = AscCommon.GetHatchBrush(name, 0, 0, 0, 255, 255, 255, 255, 255).Data;
		var bits = "";
		for (var i = 0; i < data.length; i += 4)
			bits += data[i] === 0 ? "0" : "1";
		patterns[AscCommon.global_hatch_offsets[name]] = bits;
	});
	return JSON.stringify({ "patterns": patterns, "textures": AscCommon.g_oUserTexturePresets });
}

// List presets as web-apps offers them (apps/*/mobile textSettings): documents apply the
// numbering (put_ListTypeCustom), presentations a type and subtype (put_ListType); "bullet" is
// the preview's numbering
var DOCUMENT_LIST_PRESETS = {
	"bullets": [
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"·\",\"rPr\":{\"rFonts\":{\"ascii\":\"Symbol\",\"cs\":\"Symbol\",\"eastAsia\":\"Symbol\",\"hAnsi\":\"Symbol\"}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"o\",\"rPr\":{\"rFonts\":{\"ascii\":\"Courier New\",\"cs\":\"Courier New\",\"eastAsia\":\"Courier New\",\"hAnsi\":\"Courier New\"}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"§\",\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"v\",\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"Ø\",\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"ü\",\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"¨\",\"rPr\":{\"rFonts\":{\"ascii\":\"Symbol\",\"cs\":\"Symbol\",\"eastAsia\":\"Symbol\",\"hAnsi\":\"Symbol\"}}}]}"
	],
	"numbers": [
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"upperLetter\"},\"lvlText\":\"%1.\"}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%1)\"}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%1.\"}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.\"}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1)\"}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"upperRoman\"},\"lvlText\":\"%1.\"}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"%1.\"}]}"
	],
	"multilevel": [
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1)\",\"pPr\":{\"ind\":{\"left\":360,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%2)\",\"pPr\":{\"ind\":{\"left\":720,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"%3)\",\"pPr\":{\"ind\":{\"left\":1080,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%4)\",\"pPr\":{\"ind\":{\"left\":1440,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%5)\",\"pPr\":{\"ind\":{\"left\":1800,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"%6)\",\"pPr\":{\"ind\":{\"left\":2160,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%7)\",\"pPr\":{\"ind\":{\"left\":2520,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%8)\",\"pPr\":{\"ind\":{\"left\":2880,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"%9)\",\"pPr\":{\"ind\":{\"left\":3240,\"firstLine\":-360}}}]}",
		"{\"Type\":\"number\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.\",\"pPr\":{\"ind\":{\"left\":360,\"firstLine\":-360}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.\",\"pPr\":{\"ind\":{\"left\":792,\"firstLine\":-432}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.\",\"pPr\":{\"ind\":{\"left\":1224,\"firstLine\":-504}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.\",\"pPr\":{\"ind\":{\"left\":1728,\"firstLine\":-648}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.\",\"pPr\":{\"ind\":{\"left\":2232,\"firstLine\":-792}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.\",\"pPr\":{\"ind\":{\"left\":2736,\"firstLine\":-936}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.%7.\",\"pPr\":{\"ind\":{\"left\":3240,\"firstLine\":-1080}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.%7.%8.\",\"pPr\":{\"ind\":{\"left\":3744,\"firstLine\":-1224}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.%7.%8.%9.\",\"pPr\":{\"ind\":{\"left\":4320,\"firstLine\":-1440}}}]}",
		"{\"Type\":\"bullet\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"v\",\"pPr\":{\"ind\":{\"left\":360,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"Ø\",\"pPr\":{\"ind\":{\"left\":720,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"§\",\"pPr\":{\"ind\":{\"left\":1080,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"·\",\"pPr\":{\"ind\":{\"left\":1440,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Symbol\",\"cs\":\"Symbol\",\"eastAsia\":\"Symbol\",\"hAnsi\":\"Symbol\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"¨\",\"pPr\":{\"ind\":{\"left\":1800,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Symbol\",\"cs\":\"Symbol\",\"eastAsia\":\"Symbol\",\"hAnsi\":\"Symbol\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"Ø\",\"pPr\":{\"ind\":{\"left\":2160,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"§\",\"pPr\":{\"ind\":{\"left\":2520,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Wingdings\",\"cs\":\"Wingdings\",\"eastAsia\":\"Wingdings\",\"hAnsi\":\"Wingdings\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"·\",\"pPr\":{\"ind\":{\"left\":2880,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Symbol\",\"cs\":\"Symbol\",\"eastAsia\":\"Symbol\",\"hAnsi\":\"Symbol\"}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"bullet\"},\"lvlText\":\"¨\",\"pPr\":{\"ind\":{\"left\":3240,\"firstLine\":-360}},\"rPr\":{\"rFonts\":{\"ascii\":\"Symbol\",\"cs\":\"Symbol\",\"eastAsia\":\"Symbol\",\"hAnsi\":\"Symbol\"}}}]}",
		"{\"Type\":\"number\",\"Headings\":\"true\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"upperRoman\"},\"lvlText\":\"Article %1.\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimalZero\"},\"lvlText\":\"Section %1.%2\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"(%3)\",\"pPr\":{\"ind\":{\"left\":720,\"firstLine\":-432}}},{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"(%4)\",\"pPr\":{\"ind\":{\"left\":864,\"firstLine\":-144}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%5)\",\"pPr\":{\"ind\":{\"left\":1008,\"firstLine\":-432}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%6)\",\"pPr\":{\"ind\":{\"left\":1152,\"firstLine\":-432}}},{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"%7)\",\"pPr\":{\"ind\":{\"left\":1296,\"firstLine\":-288}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%8.\",\"pPr\":{\"ind\":{\"left\":1440,\"firstLine\":-432}}},{\"lvlJc\":\"right\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"%9.\",\"pPr\":{\"ind\":{\"left\":1584,\"firstLine\":-144}}}]}",
		"{\"Type\":\"number\",\"Headings\":\"true\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"space\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"Chapter %1\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"nothing\",\"numFmt\":{\"val\":\"none\"},\"lvlText\":\"\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}}]}",
		"{\"Type\":\"number\",\"Headings\":\"true\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"upperRoman\"},\"lvlText\":\"%1.\",\"pPr\":{\"ind\":{\"left\":0,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"upperLetter\"},\"lvlText\":\"%2.\",\"pPr\":{\"ind\":{\"left\":720,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%3.\",\"pPr\":{\"ind\":{\"left\":1440,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"%4)\",\"pPr\":{\"ind\":{\"left\":2160,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"(%5)\",\"pPr\":{\"ind\":{\"left\":2880,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"(%6)\",\"pPr\":{\"ind\":{\"left\":3600,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"(%7)\",\"pPr\":{\"ind\":{\"left\":4320,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerLetter\"},\"lvlText\":\"(%8)\",\"pPr\":{\"ind\":{\"left\":5040,\"firstLine\":0}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"lowerRoman\"},\"lvlText\":\"(%9)\",\"pPr\":{\"ind\":{\"left\":5760,\"firstLine\":0}}}]}",
		"{\"Type\":\"number\",\"Headings\":\"true\",\"Lvl\":[{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.\",\"pPr\":{\"ind\":{\"left\":432,\"firstLine\":-432}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.\",\"pPr\":{\"ind\":{\"left\":576,\"firstLine\":-576}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.\",\"pPr\":{\"ind\":{\"left\":720,\"firstLine\":-720}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.\",\"pPr\":{\"ind\":{\"left\":864,\"firstLine\":-864}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.\",\"pPr\":{\"ind\":{\"left\":1008,\"firstLine\":-1008}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.\",\"pPr\":{\"ind\":{\"left\":1152,\"firstLine\":-1152}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.%7.\",\"pPr\":{\"ind\":{\"left\":1296,\"firstLine\":-1296}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.%7.%8.\",\"pPr\":{\"ind\":{\"left\":1440,\"firstLine\":-1440}}},{\"lvlJc\":\"left\",\"suff\":\"tab\",\"numFmt\":{\"val\":\"decimal\"},\"lvlText\":\"%1.%2.%3.%4.%5.%6.%7.%8.%9.\",\"pPr\":{\"ind\":{\"left\":1584,\"firstLine\":-1584}}}]}"
	]
};
var PRESENTATION_LIST_PRESETS = {
	"bullets": [
		{ "subtype": 1, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Symbol\"},\"bulletType\":{\"type\":\"char\",\"char\":\"·\",\"startAt\":null}}" },
		{ "subtype": 2, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Courier New\"},\"bulletType\":{\"type\":\"char\",\"char\":\"o\",\"startAt\":null}}" },
		{ "subtype": 3, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Wingdings\"},\"bulletType\":{\"type\":\"char\",\"char\":\"§\",\"startAt\":null}}" },
		{ "subtype": 4, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Wingdings\"},\"bulletType\":{\"type\":\"char\",\"char\":\"v\",\"startAt\":null}}" },
		{ "subtype": 5, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Wingdings\"},\"bulletType\":{\"type\":\"char\",\"char\":\"Ø\",\"startAt\":null}}" },
		{ "subtype": 6, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Wingdings\"},\"bulletType\":{\"type\":\"char\",\"char\":\"ü\",\"startAt\":null}}" },
		{ "subtype": 7, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Symbol\"},\"bulletType\":{\"type\":\"char\",\"char\":\"¨\",\"startAt\":null}}" }
	],
	"numbers": [
		{ "subtype": 4, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"alphaUcPeriod\",\"startAt\":null}}" },
		{ "subtype": 5, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"alphaLcParenR\",\"startAt\":null}}" },
		{ "subtype": 6, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"alphaLcPeriod\",\"startAt\":null}}" },
		{ "subtype": 1, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"arabicPeriod\",\"startAt\":null}}" },
		{ "subtype": 2, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"arabicParenR\",\"startAt\":null}}" },
		{ "subtype": 3, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"romanUcPeriod\",\"startAt\":null}}" },
		{ "subtype": 7, "bullet": "{\"bulletTypeface\":{\"type\":\"bufont\",\"typeface\":\"Arial\"},\"bulletType\":{\"type\":\"autonum\",\"char\":null,\"autoNumType\":\"romanLcPeriod\",\"startAt\":null}}" }
	]
};

// The size of the pictures of list presets (mm)
var LIST_PREVIEW_SIZE = 20;

// Draws a list preset's picture (numbering info as sdkjs' preview takes it; type 0 bullets, 1
// numbers, 2 multilevel) with sdkjs' bullet preview drawer, given the tile's graphics instead
// of a canvas of the web page
function drawListPreview(api, info, type, g, size) {
	var drawingInfo = api.ParseBulletPreviewInformation(api.CheckDeprecatedBulletPreviewInfo([{ "numberingInfo": info, "divId": "eo" }], type));
	var drawer = new AscCommon.CBulletPreviewDrawer(drawingInfo, type);
	var pixels = size / AscCommon.g_dKoef_pix_to_mm;
	var canvas = {
		clientWidth: pixels, clientHeight: pixels, width: pixels, height: pixels,
		getContext: function () { return { beginPath: function () {} }; }
	};
	drawer.getCanvas = function () { return canvas; };
	drawer.getGraphics = function () { return g; };
	// The drawer moves the canvas' coordinates (pixels) to a paragraph's place: a transform here
	drawer.drawParagraph = function (graphics, paragraph, x, y) {
		var viewMode = api.isViewMode, marks = api.ShowParaMarks;
		api.isViewMode = true;
		api.ShowParaMarks = false;
		graphics.transform(1, 0, 0, 1, x * AscCommon.g_dKoef_pix_to_mm, y * AscCommon.g_dKoef_pix_to_mm);
		paragraph.Draw(0, graphics);
		graphics.transform(1, 0, 0, 1, 0, 0);
		// The lines' pen again, as the canvas' restore would have it
		var line = drawer.m_oSecondaryLineTextColor;
		graphics.p_color(line.r, line.g, line.b, 255);
		api.isViewMode = viewMode;
		api.ShowParaMarks = marks;
	};
	drawer.draw();
}

// Pictures of choices (chart styles, table styles, slide layouts), drawn as pages with negative
// numbers: previews(kind) lists them as [{id, name, width, height}] (sizes in mm) and
// drawTile(-1 - i, ...) draws the ith (getPageWidth and getPageHeight give its size).
// kinds: kind -> [{id, name, width, height, draw(graphics)}]. Returns {draw(index, ...), size(index)}
function previewCommands(engine, resources, kinds) {
	var items = [];
	engine["previews"] = function (kind) {
		items = kinds[kind] ? kinds[kind]() : [];
		return JSON.stringify(items.map(function (item) {
			return { "id": item.id, "name": item.name, "width": item.width, "height": item.height };
		}));
	};
	function size(index) {
		var item = items[index];
		return item ? [item.width, item.height] : [1, 1];
	}
	// Draws the area (x, y, width, height) of preview index rendered at pageWidth x pageHeight pixels
	function draw(index, pageWidth, pageHeight, x, y, width, height) {
		var item = items[index];
		var g = engine["tile"];
		try {
			if (!item)
				return false;
			g.width = width;
			g.height = height;
			g.create(resources, width, height, width * item.width / pageWidth, height * item.height / pageHeight);
			g.CoordTransformOffset(-x, -y);
			g.transform(1, 0, 0, 1, 0, 0);
			g.b_color1(255, 255, 255, 255);
			g._s(); g._m(0, 0); g._l(item.width, 0); g._l(item.width, item.height); g._l(0, item.height); g._z(); g.df();
			AscFormat.ExecuteNoHistory(function () { item.draw(g); }, this, []);
			return true;
		} finally {
			g.Native["Destroy"]();
			engine["tile"] = null;
		}
	}
	return { draw: draw, size: size };
}

// Charts, the same in all editors. options: selectedDrawings() as in the editors, insert(type),
// action(name, change) for one undo step that redraws, sheet: data comes from cells
function chartCommands(engine, api, options) {
	function selectedChart() {
		var items = options.selectedDrawings();
		for (var i = 0; i < items.length; i++) {
			var drawing = items[i].drawing;
			if (drawing.getObjectType && drawing.getObjectType() === AscDFH.historyitem_type_ChartSpace)
				return drawing;
		}
		return null;
	}
	// The settings of the selected chart; true: without opening the "frame editor", which stops saving
	function settings() {
		loadChartStyles();
		return api.asc_getChartSettings(true);
	}

	// The chart styles (AscCommon.g_oChartStyles), which the web editor loads as a script of its
	// own (ChartStyles.js, with sdkjs' files here): read once a chart is edited
	function loadChartStyles() {
		var styles = AscCommon.g_oChartStyles;
		if (styles && styles[Asc.c_oAscChartTypeSettings.barNormal])
			return;
		var bytes = window["native"]["GetFileBinary"](window["native"]["GetFontsDirectory"]() + "/Charts/ChartStyles.js");
		if (!bytes || !bytes.length)
			return;
		var text = "";
		for (var i = 0; i < bytes.length; i += 8192)
			text += String.fromCharCode.apply(null, bytes.subarray(i, i + 8192));
		new Function(text)();
	}

	// Asc.c_oAscChartTypeSettings
	engine["insertChart"] = function (type) { options.insert(type); };

	// SmartArt of the type (Asc.c_oAscSmartArtTypes) from its definition file [name].bin. sdkjs
	// loads these over the web; here they are read from the engine's sdkjs files first.
	// It is added in a promise: read the state with the next command.
	engine["insertSmartArt"] = function (type, name) {
		var directory = window["native"]["GetFontsDirectory"]() + "/SmartArts";
		var cache = AscCommon.g_oBinarySmartArts;
		if (!cache.drawingBin.bin)
			cache.initDrawingFromBin(window["native"]["GetFileBinary"](directory + "/SmartArtDrawing/SmartArtDrawings.bin"));
		if (!cache.dataBin[type])
			cache.initDataFromBin(type, window["native"]["GetFileBinary"](directory + "/SmartArtData/" + name + ".bin"));
		api.asc_createSmartArt(type);
	};

	// The text of a chart's title or an axis' title (CTitle), "" without
	function titleText(title) {
		var content = title && title.getDocContent && title.getDocContent();
		return content ? content.GetText({ ParaSeparator: " " }).trim() : "";
	}
	function axes(chart) {
		var plotArea = chart.chart.plotArea;
		return { horizontal: plotArea.getHorizontalAxis(), vertical: plotArea.getVerticalAxis() };
	}

	// The selected chart: {type, title, titleText, legend (Asc.c_oAscChartLegendShowSettings),
	// labels, gridlines, axes (whether it has a horizontal and vertical axis), horizontalTitle,
	// verticalTitle (their titles' texts), dataInCells}, or null
	engine["chartState"] = function () {
		var chart = selectedChart();
		if (!chart)
			return null;
		loadChartStyles();
		var current = chart.getAscSettings();
		var axis = axes(chart);
		return {
			"type": current.getType(),
			"title": current.getTitle() !== Asc.c_oAscChartTitleShowSettings.none,
			"titleText": titleText(chart.chart.title),
			"axes": !!(axis.horizontal && axis.vertical),
			"horizontalTitle": titleText(axis.horizontal && axis.horizontal.title),
			"verticalTitle": titleText(axis.vertical && axis.vertical.title),
			// Spreadsheets: the cells of its data, as "Sheet1!$A$1:$C$5"
			"range": options.sheet ? current.getRange() || "" : "",
			"legend": current.getLegendPos(),
			"labels": !!current.getShowVal(),
			"gridlines": current.getVertGridLines() !== Asc.c_oAscGridLinesSettings.none || current.getHorGridLines() !== Asc.c_oAscGridLinesSettings.none,
			"dataInCells": !!options.sheet,
			// Its style (1-based, null if none of the type's) and how many the type has
			"style": current.getStyle(),
			"styles": (AscCommon.g_oChartStyles[current.getType()] || []).length,
			"layout": layoutJson(current),
			"valueAxis": axisJson(chartAxes(current).value),
			"categoryAxis": axisJson(chartAxes(current).category)
		};
	};

	// The chart's value axis and category axis (asc_ValAxisSettings, asc_CatAxisSettings), as
	// the web editor finds them: vertical, horizontal for horizontal bars; null without one
	// (pies). put(settings, axis) gives settings the changed axis.
	function chartAxes(current) {
		var vertical = current.getVertAxisProps(), horizontal = current.getHorAxisProps();
		var isValue = function (axis) { return axis && axis.getAxisType() === Asc.c_oAscAxisType.val; };
		var isCategory = function (axis) { return axis && axis.getAxisType() !== Asc.c_oAscAxisType.val; };
		var put = function (axis) {
			return function (settings, changed) {
				if (axis === vertical)
					settings.putVertAxisProps(changed);
				else
					settings.putHorAxisProps(changed);
			};
		};
		if (isValue(vertical))
			return { value: vertical, category: isCategory(horizontal) ? horizontal : null, putValue: put(vertical), putCategory: put(horizontal) };
		if (isValue(horizontal))
			return { value: horizontal, category: isCategory(vertical) ? vertical : null, putValue: put(horizontal), putCategory: put(vertical) };
		return { value: null, category: null };
	}

	// Asc.c_oAscChartTitleShowSettings, c_oAscChartLegendShowSettings,
	// c_oAscChartHorAxisLabelShowSettings, c_oAscChartVertAxisLabelShowSettings,
	// c_oAscGridLinesSettings, c_oAscChartDataLabelsPos; axes' settings null without the axis
	function layoutJson(current) {
		var horizontal = current.getHorAxisProps(), vertical = current.getVertAxisProps();
		return {
			"title": current.getTitle(),
			"legend": current.getLegendPos(),
			"horizontalTitle": horizontal ? horizontal.getLabel() : null,
			"verticalTitle": vertical ? vertical.getLabel() : null,
			"horizontalGridlines": vertical ? vertical.getGridlines() : null,
			"verticalGridlines": horizontal ? horizontal.getGridlines() : null,
			"dataLabels": current.getDataLabelsPos()
		};
	}

	// An axis' settings: min and max (null: automatic), units (Asc.c_oAscValAxUnits), crosses
	// (Asc.c_oAscCrossesRule) at crossesValue, majorTicks and minorTicks (Asc.c_oAscTickMark),
	// labels (Asc.c_oAscTickLabelsPos), reverse; category axes position (Asc.c_oAscLabelsPosition)
	// instead of min, max and units
	function axisJson(axis) {
		if (!axis)
			return null;
		var value = axis.getAxisType() === Asc.c_oAscAxisType.val;
		var result = {
			"crosses": axis.getCrossesRule(),
			"crossesValue": axis.getCrosses(),
			"majorTicks": axis.getMajorTickMark(),
			"minorTicks": axis.getMinorTickMark(),
			"labels": axis.getTickLabelsPos(),
			"reverse": !!(value ? axis.getInvertValOrder() : axis.getInvertCatOrder())
		};
		if (value) {
			result["min"] = axis.getMinValRule() === Asc.c_oAscValAxisRule.fixed ? axis.getMinVal() : null;
			result["max"] = axis.getMaxValRule() === Asc.c_oAscValAxisRule.fixed ? axis.getMaxVal() : null;
			result["units"] = axis.getDispUnitsRule();
		} else {
			result["position"] = axis.getLabelsPosition();
		}
		return result;
	}

	// The selected chart's style, 1 to the type's count, in one undo step
	engine["setChartStyle"] = function (style) {
		var changed = settings();
		changed.startEdit();
		changed.putStyle(style);
		changed.endEdit();
	};

	// Settings of the layout, as in layoutJson: {name: value} of those to change
	engine["setChartLayout"] = function (layout) {
		var changed = settings();
		var horizontal = changed.getHorAxisProps(), vertical = changed.getVertAxisProps();
		Object.keys(layout).forEach(function (name) {
			var value = layout[name];
			switch (name) {
				case "title": changed.putTitle(value); break;
				case "legend": changed.putLegendPos(value); break;
				// sdkjs' putVertAxisLabel doesn't set it: the axes' settings do
				case "horizontalTitle": if (horizontal) horizontal.putLabel(value); break;
				case "verticalTitle": if (vertical) vertical.putLabel(value); break;
				case "horizontalGridlines": if (vertical) vertical.putGridlines(value); break;
				case "verticalGridlines": if (horizontal) horizontal.putGridlines(value); break;
				case "dataLabels":
					changed.putDataLabelsPos(value);
					changed.putShowVal(value !== Asc.c_oAscChartDataLabelsPos.none);
					break;
			}
		});
		api.asc_applyChartSettings(changed);
	};

	// Settings of the value or category axis (kind "value", "category"), as in axisJson:
	// {name: value} of those to change
	engine["setChartAxis"] = function (kind, values) {
		var changed = settings();
		var found = chartAxes(changed);
		var axis = kind === "value" ? found.value : found.category;
		if (!axis)
			return;
		var value = kind === "value";
		Object.keys(values).forEach(function (name) {
			var v = values[name];
			switch (name) {
				case "min":
				case "max":
					var rule = v === null ? Asc.c_oAscValAxisRule.auto : Asc.c_oAscValAxisRule.fixed;
					if (name === "min") {
						axis.putMinValRule(rule);
						if (v !== null) axis.putMinVal(v);
					} else {
						axis.putMaxValRule(rule);
						if (v !== null) axis.putMaxVal(v);
					}
					break;
				case "units": axis.putDispUnitsRule(v); break;
				case "crosses": axis.putCrossesRule(v); break;
				case "crossesValue":
					axis.putCrossesRule(Asc.c_oAscCrossesRule.value);
					axis.putCrosses(v);
					break;
				case "majorTicks": axis.putMajorTickMark(v); break;
				case "minorTicks": axis.putMinorTickMark(v); break;
				case "labels": axis.putTickLabelsPos(v); break;
				case "position": axis.putLabelsPosition(v); break;
				case "reverse":
					if (value) axis.putInvertValOrder(v); else axis.putInvertCatOrder(v);
					break;
			}
		});
		(value ? found.putValue : found.putCategory)(changed, axis);
		api.asc_applyChartSettings(changed);
	};

	// Pictures of the selected chart's type in its styles, with sdkjs' sample data
	if (options.previews) {
		options.previews["chartStyles"] = function () {
			var chart = selectedChart();
			loadChartStyles();
			var type = chart ? chart.getAscSettings().getType() : -1;
			var styles = AscCommon.g_oChartStyles[type] || [];
			var manager = api.chartPreviewManager;
			return styles.map(function (style, i) {
				return {
					id: i + 1, name: String(i + 1), width: 75, height: 75,
					draw: function (g) { manager.createChartPreview(g, type, style); }
				};
			});
		};
	}

	// As the web editor: changed on the chart itself, in one undo step
	engine["setChartType"] = function (type) {
		var changed = settings();
		changed.startEdit();
		if (changed.changeType(type) === false)
			changed.cancelEdit();
		else
			changed.endEdit();
	};

	// The texts of the chart's title and its axes' titles; "" removes one. The title keeps the
	// size and weight of its text
	engine["setChartTitles"] = function (title, horizontal, vertical) {
		var chart = selectedChart();
		if (!chart)
			return;
		options.action(function () {
			function textPr(old) {
				var content = old && old.getDocContent && old.getDocContent();
				if (!content)
					return {};
				content.SetApplyToAll(true);
				var pr = content.GetCalculatedTextPr();
				content.SetApplyToAll(false);
				return pr || {};
			}
			var pr = textPr(chart.chart.title);
			if (titleText(chart.chart.title) !== title)
				AscFormat.builder_SetChartTitle(chart, title, pr.FontSize, pr.Bold);
			var axis = axes(chart);
			if (axis.horizontal && titleText(axis.horizontal.title) !== horizontal) {
				pr = textPr(axis.horizontal.title);
				AscFormat.builder_SetChartHorAxisTitle(chart, horizontal, pr.FontSize, pr.Bold);
			}
			if (axis.vertical && titleText(axis.vertical.title) !== vertical) {
				pr = textPr(axis.vertical.title);
				AscFormat.builder_SetChartVertAxisTitle(chart, vertical, pr.FontSize, pr.Bold);
			}
		});
	};

	engine["setChartElements"] = function (title, legend, labels, gridlines) {
		var changed = settings();
		changed.putTitle(title ? Asc.c_oAscChartTitleShowSettings.noOverlay : Asc.c_oAscChartTitleShowSettings.none);
		changed.putLegendPos(legend);
		changed.putShowVal(labels);
		changed.putDataLabelsPos(labels ? Asc.c_oAscChartDataLabelsPos.bestFit : Asc.c_oAscChartDataLabelsPos.none);
		var lines = gridlines ? Asc.c_oAscGridLinesSettings.major : Asc.c_oAscGridLinesSettings.none;
		// The value axis' lines: vertical for horizontal bars
		var horizontalBars = changed.getType() >= Asc.c_oAscChartTypeSettings.hBarNormal && changed.getType() <= Asc.c_oAscChartTypeSettings.hBarPercent3d;
		if (horizontalBars)
			changed.putVertGridLines(lines);
		else
			changed.putHorGridLines(lines);
		api.asc_applyChartSettings(changed);
	};

	// Spreadsheets: the cells the chart shows ("Sheet1!$A$1:$C$5"), as web-apps' "Select data".
	// Returns 0 or the error (Asc.c_oAscError.ID: an invalid range, too much data)
	engine["setChartRange"] = function (range) {
		if (!options.sheet || !selectedChart())
			return 0;
		var changed = settings();
		var error = changed.isValidRange(range);
		if (error !== Asc.c_oAscError.ID.No)
			return error;
		error = new AscFormat.CChartDataRefs(null).checkDataRange(range, changed.getInRows(), changed.getType());
		if (error !== Asc.c_oAscError.ID.No)
			return error;
		changed.startEdit();
		changed.setRange(range);
		changed.endEdit();
		return 0;
	};
	// Spreadsheets: series from rows instead of columns, or the other way round
	engine["switchChartRowCol"] = function () {
		if (!options.sheet || !selectedChart())
			return 0;
		var changed = settings();
		changed.startEdit();
		var error = changed.switchRowCol();
		if (error !== Asc.c_oAscError.ID.No) {
			changed.cancelEdit();
			return error;
		}
		changed.endEdit();
		return 0;
	};
	// Spreadsheets: choosing the chart's cells on the sheet. startChartRange remembers the
	// selected chart while cells are selected; endChartRange selects it again and, with apply,
	// gives it the selected cells (setChartRange's result)
	var rangeChart = null;
	engine["startChartRange"] = function () {
		rangeChart = options.sheet ? selectedChart() : null;
		// Taps select cells, not the chart
		if (rangeChart)
			options.sheet.deselect();
	};
	engine["endChartRange"] = function (apply) {
		var chart = rangeChart;
		rangeChart = null;
		if (!chart || chart.bDeleted)
			return 0;
		var range = options.sheet.selectedRange();
		options.sheet.select(chart);
		return apply ? engine["setChartRange"](range) : 0;
	};

	// Documents and presentations: the data in the chart, as a table {series: [names],
	// categories: [names], values: [[per category] per series]}
	function pointValues(cache) {
		var values = [];
		if (cache && cache.pts) {
			cache.pts.forEach(function (point) { values[point.idx] = point.val; });
		}
		return values;
	}
	function categories(series) {
		var cat = series && (series.cat || series.xVal);
		if (!cat)
			return [];
		var cache = (cat.strRef && cat.strRef.strCache) || (cat.numRef && cat.numRef.numCache) || cat.strLit || cat.numLit;
		return pointValues(cache).map(function (value) { return value === undefined ? "" : String(value); });
	}
	engine["getChartData"] = function () {
		var chart = selectedChart();
		if (!chart || options.sheet)
			return "null";
		var all = chart.getAllSeries();
		return JSON.stringify({
			"series": all.map(function (series) {
				var tx = series.tx;
				var names = tx && tx.strRef ? pointValues(tx.strRef.strCache) : [];
				return names.length ? String(names[0]) : (tx && tx.val ? String(tx.val) : "");
			}),
			"categories": categories(all[0]),
			"values": all.map(function (series) {
				var val = series.val || series.yVal;
				var cache = val && ((val.numRef && val.numRef.numCache) || val.numLit);
				return pointValues(cache).map(function (value) { return value === undefined || value === "" ? null : Number(value); });
			})
		});
	};
	engine["setChartData"] = function (data) {
		var chart = selectedChart();
		if (!chart || options.sheet)
			return;
		options.action(function () {
			var rows = data["categories"].length;
			function column(index) {
				var name = "";
				for (index += 1; index > 0; index = Math.floor((index - 1) / 26))
					name = String.fromCharCode(65 + (index - 1) % 26) + name;
				return name;
			}
			function item(value) {
				return { numFormatStr: "General", isDateTimeFormat: false, val: value, isHidden: false };
			}
			// As the default data of a new chart (getSeriesDefault): categories in A, series in B, C, ...
			var cat = {
				Formula: "Sheet1!$A$2:$A$" + (rows + 1),
				NumCache: data["categories"].map(function (name) { return item(name); })
			};
			var plotCharts = chart.chart.plotArea.charts;
			var target = plotCharts[plotCharts.length - 1];
			var all = chart.getAllSeries();
			data["series"].forEach(function (name, index) {
				var col = column(index + 1);
				var seria = new AscFormat.asc_CChartSeria();
				seria.Val.Formula = "Sheet1!$" + col + "$2:$" + col + "$" + (rows + 1);
				seria.Val.NumCache = data["values"][index].map(function (value) { return item(value === null ? "" : value); });
				seria.TxCache.Formula = "Sheet1!$" + col + "$1";
				seria.TxCache.NumCache = [item(name)];
				seria.Cat = cat;
				seria.xVal = cat;
				var series = all[index];
				if (!series) {
					// As CChartSpace.addSeries, inside this undo step
					series = target.series[0] ? target.series[0].createDuplicate() : target.getEmptySeries();
					chart.setNewSeriesIdxAndOrder(series);
					target.addSer(series);
				}
				series.fillFromAscSeries(seria, true);
			});
			for (var i = data["series"].length; i < all.length; i++)
				all[i].remove();
			chart.reorderSeries();
			// The embedded workbook no longer matches: it is written again from the data on saving
			chart.setXLSX(new Uint8Array(0));
			chart.onDataUpdate();
		});
	};
}

// Co-editing with a Document Server. sdkjs runs its own co-authoring client (DocsCoApi) on a
// socket the app connects: window.io, which sdkjs takes as its socket.io client, queues what
// sdkjs sends (coTakeOutbox) and gets what the server sends (coReceive). The app downloads the
// files the server converted (Editor.bin) before passing its message on (coSetFile), because
// sdkjs would load them over the web.
//
// Object ids must be the same as in the other editors of the session: changes name the objects
// they change. docbuilder's load of a document gives the ids the web editors give, so the
// server's version is loaded the same way, from the same id, and the engine starts again on it
// (eoStartEngine). The session's state is kept across that (window.eoCoState).
// repaint: draws all pages again (others' locks and pictures); repaintOnMessages: also after
// the server's messages (spreadsheets: others' changes and the answers to locks, after which
// sdkjs carries out what waited for them)
// The pages as drawing commands (sdkjs' asc_nativeGetPDF), which core writes into a PDF
// (Document::ExportPdf); sdkjs gives their length through native.Save_End
function pdfCommands(api) {
	var native = window["native"], saveEnd = native["Save_End"], length = -1;
	native["Save_End"] = function (type, size) { length = size; };
	try {
		var data = api["asc_nativeGetPDF"](null);
	} finally {
		native["Save_End"] = saveEnd;
	}
	return length >= 0 ? data.slice(0, length) : data;
}

// A font name as shown: theme fonts ("+mn-lt", "+mj-lt") by the theme's font
function themeFontName(theme, name) {
	var scheme = theme && theme.themeElements && theme.themeElements.fontScheme;
	return name && scheme && scheme.checkFont ? scheme.checkFont(name) : name || "";
}

// A document's font names, sorted, without the theme's placeholders (+mn-lt, ...); the engine
// may draw some with others, as the web editor does
function documentFonts(names) {
	var found = names.filter(function (name) { return name && name.charAt(0) !== "+"; });
	found.sort(function (a, b) { return a.localeCompare(b); });
	return found;
}

// Color schemes ("Office", "Grayscale", ...: the theme's colors), as web-apps lists them: the
// built-in ones and the document's. Choosing one recolors what uses the theme's colors.
function colorSchemeCommands(engine, api, changed) {
	function hex(value) {
		return (value < 16 ? "0" : "") + value.toString(16).toUpperCase();
	}
	// {current: index or -1, schemes: [{name, colors: ["RRGGBB"]}]}
	engine["getColorSchemes"] = function () {
		var theme = api.getCurrentTheme();
		var found = theme ? api.getColorSchemes(theme) : { schemes: [], index: -1 };
		return JSON.stringify({
			"current": found.index,
			"schemes": found.schemes.map(function (scheme) {
				return {
					"name": scheme.get_name() || "",
					"colors": scheme.get_colors().map(function (color) { return hex(color.get_r()) + hex(color.get_g()) + hex(color.get_b()); })
				};
			})
		});
	};
	engine["setColorScheme"] = function (index) {
		api.asc_ChangeColorSchemeByIdx(index);
		changed();
	};

	// The colors of web-apps' palettes: {theme: ["RRGGBB"], standard: ["RRGGBB"]}. theme has 6
	// for each of the theme's 10 colors (background 1, text 1, background 2, text 2, accents 1 to
	// 6): the color, then lighter and darker ones; the Nth is "theme:N" in the commands (see
	// ascColor). sdkjs sends them when the theme's colors change, and again when asked.
	var themeColors = [];
	api.asc_registerCallback("asc_onSendThemeColors", function (colors) {
		themeColors = colors.map(function (color) { return hexOfRgb(color.get_r(), color.get_g(), color.get_b()); });
	});
	engine["getThemeColors"] = function () {
		var drawingDocument = api.WordControl && api.WordControl.m_oDrawingDocument;
		if (drawingDocument) {
			drawingDocument.GuiControlColorsMap = null;
			drawingDocument.CheckGuiControlColors(true);
		} else {
			api.GuiControlColorsMap = null;
			api.asc_CheckGuiControlColors();
		}
		return JSON.stringify({ "theme": themeColors, "standard": standardColors() });
	};
}

function coEditingCommands(engine, api, repaint, repaintOnMessages) {
	var co = window["eoCoState"] = window["eoCoState"] || {
		outbox: [], socket: null, files: {}, loading: false,
		participants: [], cursors: {}, reconnecting: false, disconnected: false, sentAuth: null
	};
	co.repaint = repaint;
	co.repaintOnMessages = !!repaintOnMessages;

	// The socket's settings go to the app's socket.io client: reconnecting (sdkjs' settings from
	// the server) and the tokens to authenticate with when it does
	function reconnection(name) {
		return function (value) { co.outbox.push({ "type": "reconnection", "name": name, "value": value }); };
	}

	function EngineSocket(options) {
		var self = this;
		this.options = options;
		this.events = {};
		this.managerEvents = {};
		this.io = {
			opts: { transports: options["transports"] },
			on: function (name, callback) { (self.managerEvents[name] = self.managerEvents[name] || []).push(callback); },
			reconnectionAttempts: reconnection("attempts"),
			reconnectionDelay: reconnection("delay"),
			reconnectionDelayMax: reconnection("delayMax"),
			setOpenToken: function (token) { options["auth"]["token"] = token; },
			setSessionToken: function (token) { options["auth"]["session"] = token; }
		};
		co.sentAuth = authTokens(options);
		co.outbox.push({ "type": "connect", "options": options });
	}

	function authTokens(options) {
		var auth = options["auth"] || {};
		return JSON.stringify({ "token": auth["token"] || null, "session": auth["session"] || null });
	}
	EngineSocket.prototype.on = function (name, callback) {
		(this.events[name] = this.events[name] || []).push(callback);
	};
	EngineSocket.prototype.emit = function (name, data) {
		co.outbox.push({ "type": "emit", "name": name, "data": data });
	};
	EngineSocket.prototype.connect = function () {
		co.outbox.push({ "type": "connect", "options": this.options });
	};
	EngineSocket.prototype.disconnect = function () {
		co.outbox.push({ "type": "disconnect" });
	};
	EngineSocket.prototype.close = EngineSocket.prototype.disconnect;
	EngineSocket.prototype.open = EngineSocket.prototype.connect;
	EngineSocket.prototype.fire = function (events, name, args) {
		(events[name] || []).forEach(function (callback) { callback.apply(null, args); });
	};

	window["io"] = function (options) {
		co.socket = new EngineSocket(options);
		return co.socket;
	};

	// Pictures: sdkjs learns their URLs on the server (the document's, then those of pictures
	// others add); the engine draws them from its images directory, so the app downloads them
	// there (coImageLoaded)
	if (!co.urlsHooked) {
		co.urlsHooked = true;
		var documentUrls = AscCommon.g_oDocumentUrls;
		var addUrls = documentUrls.addUrls;
		documentUrls.addUrls = function (urls) {
			addUrls.apply(this, arguments);
			if (!co.socket)
				return;
			for (var name in urls) {
				if (name.indexOf(documentUrls.mediaPrefix) === 0)
					co.outbox.push({ "type": "fetch", "url": urls[name], "name": name.substring(documentUrls.mediaPrefix.length) });
			}
		};
	}

	// Others' cursors, which the web editor draws on its overlay (positions on the page, mm)
	function foreignCursor(id, shortId, x, y, size, page, transform) {
		function point(px, py) {
			return transform ? [transform.TransformPointX(px, py), transform.TransformPointY(px, py)] : [px, py];
		}
		var top = point(x, y);
		var bottom = point(x, y + size);
		co.cursors[id] = { "user": id, "shortId": shortId, "page": page, "x1": top[0], "y1": top[1], "x2": bottom[0], "y2": bottom[1] };
	}
	var drawingDocument = api.WordControl && api.WordControl.m_oDrawingDocument;
	if (drawingDocument) {
		drawingDocument.Collaborative_UpdateTarget = foreignCursor;
		drawingDocument.Collaborative_RemoveTarget = function (id) { delete co.cursors[id]; };
		drawingDocument.Collaborative_TargetsUpdate = function () {};
	}

	// Parts others locked are framed in red, as in the web editor; core's graphics would frame
	// all of them in green, own ones too
	var graphics = AscCommon.CNativeGraphics.prototype;
	function isOthersLock(type) {
		return type !== AscCommon.c_oAscLockTypes.kLockTypeNone && !api.isViewMode &&
			!(type === AscCommon.c_oAscLockTypes.kLockTypeMine && AscCommon.CollaborativeEditing.Is_Fast());
	}
	graphics.DrawLockParagraph = function (type, x, y1, y2) {
		if (!isOthersLock(type))
			return;
		this.p_color(238, 53, 37, 255);
		this.p_width(300);
		this._s();
		this._m(x + 1, y1);
		this._l(x, y1);
		this._l(x, y2);
		this._l(x + 1, y2);
		this.ds();
	};
	graphics.DrawLockObjectRect = function (type, x, y, w, h) {
		if (!isOthersLock(type) || this.IsThumbnail)
			return;
		var margin = 1;
		this.p_color(238, 53, 37, 255);
		this.p_width(300);
		this._s();
		this._m(x - margin, y - margin);
		this._l(x + w + margin, y - margin);
		this._l(x + w + margin, y + h + margin);
		this._l(x - margin, y + h + margin);
		this._z();
		this.ds();
	};
	// A lock changes: pages are drawn again (the web editor repaints its canvas)
	if (!co.locksHooked) {
		co.locksHooked = true;
		var setType = AscCommon.CLock.prototype.Set_Type;
		AscCommon.CLock.prototype.Set_Type = function () {
			setType.apply(this, arguments);
			co.locksChanged = true;
		};
	}

	// The web editors number objects from 0 until the user is known, and load the document right
	// after the table of objects (id 1): the document's objects are numbered from there, by the
	// same code that loads it here
	var isSpreadsheet = api.editorId === AscCommon.c_oEditorId.Spreadsheet;
	var ID_START = 1;

	// Loading a document sets up the web editor's text input element and touch scrolling; the
	// app has its own
	AscCommon.InitBrowserInputContext = function () {};
	if (api.WordControl)
		api.WordControl.initEventsMobile = function () {};

	// docbuilder makes sdkjs hand its changes to docbuilder instead of the server
	// (asc_nativeOpenFile): sdkjs' own versions again (common/docscoapi.js)
	function sendChangesToServer() {
		var coApi = AscCommon.CDocsCoApi.prototype;
		coApi.askSaveChanges = function (callback) {
			if (this._CoAuthoringApi && this._onlineWork) {
				this._CoAuthoringApi.askSaveChanges(callback);
			} else {
				window.setTimeout(function () {
					if (callback)
						callback({ "saveLock": false });
				}, 100);
			}
		};
		coApi.saveChanges = function (arrayChanges, deleteIndex, excelAdditionalInfo, canUnlockDocument, canReleaseLocks) {
			if (this._CoAuthoringApi && this._onlineWork) {
				this._CoAuthoringApi.canUnlockDocument = canUnlockDocument;
				this._CoAuthoringApi.canReleaseLocks = canReleaseLocks;
				this._CoAuthoringApi.saveChanges(arrayChanges, null, deleteIndex, excelAdditionalInfo);
			}
		};
	}
	sendChangesToServer();
	co.sendChangesToServer = sendChangesToServer;

	// The document as the server converted it, from the file the app downloaded: loaded as
	// docbuilder loads (the same ids as the web editors), then the session's changes are applied
	// as in the web editors and the engine starts again on the new document
	api._onOpenCommand = function (url) {
		var path = co.files[url];
		var data = path ? window["native"]["GetFileBinary"](path) : null;
		if (!data) {
			api.sendEvent("asc_onError", Asc.c_oAscError.ID.DownloadError, Asc.c_oAscError.Level.Critical);
			return;
		}
		var counter = AscCommon.g_oIdCounter;
		var userId = counter.m_sUserId;
		var user = api.User;
		// The table of objects keeps its id: changes that add objects are addressed to it
		var table = AscCommon.g_oTableId;
		var tableId = table.Id;
		table.Clear();
		delete table.m_aPairs[table.Id];
		table.Id = tableId;
		table.m_aPairs[tableId] = table;
		counter.Clear();
		counter.m_nIdCounterLoad = ID_START;
		counter.Set_Load(true);
		// Presentations: the web editor's page (panes, scroll bars) was set up with the first
		// document; again it fails without a page
		var initPage = api.editorId === AscCommon.c_oEditorId.Presentation && api.WordControl.Init;
		if (initPage)
			api.WordControl.Init = function () {};
		// Spreadsheets: the load starts co-editing, which runs already
		var coAuthoringInit = api._coAuthoringInit;
		api._coAuthoringInit = function () {};
		try {
			api.asc_nativeOpenFile(data, undefined, true);
		} finally {
			if (initPage)
				api.WordControl.Init = initPage;
			api._coAuthoringInit = coAuthoringInit;
		}
		counter.Set_Load(false);
		if (userId !== null)
			counter.Set_UserId(userId);
		api.User = user;
		if (isSpreadsheet) {
			sendChangesToServer();
			co.loading = true;
			api.isDocumentLoadComplete = false;
			// The end of the web editor's open, without its page: the session's changes and
			// locks (onDocumentContentReady when the changes are applied)
			api.asc_nativeCalculateFile();
			api._applyFirstLoadChanges();
			api._applyPreOpenLocks();
			// Opened: sdkjs doesn't save while it opens
			api.advancedOptionsAction = AscCommon.c_oAscAdvancedOptionsAction.None;
			window.setTimeout(restartEngine, 0);
			return;
		}
		// A document opened from data, as the web editors' open sets it (not a new one)
		api.DocumentType = 2;
		sendChangesToServer();
		co.loading = true;
		api.isDocumentLoadComplete = false;
		// The web editors wait for the document's images here; docbuilder's load has them
		api.ServerImagesWaitComplete = true;
		try {
			api._openDocumentEndCallback();
		} catch (e) {
			// Handlers of the web editor's page (presentations: thumbnails) fail without one
			console.log("co-editing: opening: " + e);
		}
		window.setTimeout(restartEngine, 0);
	};

	// The server's document is ready (now or after the session's changes): the engine starts
	// again on it
	function restartEngine() {
		if (!co.loading || !api.isDocumentLoadComplete)
			return;
		co.loading = false;
		// The engine starts by leaving the silent mode docbuilder's load leaves documents in
		api.asc_SetSilentMode(true);
		window["eoStartEngine"]();
		co.reloaded = true;
	}

	// Joins the session of the editor configuration the integration made (JSON: document,
	// editorConfig, token, ...)
	engine["coOpen"] = function (json) {
		var config = JSON.parse(json);
		var documentConfig = config["document"] || {};
		var editorConfig = config["editorConfig"] || {};
		var userConfig = editorConfig["user"] || {};
		var user = new Asc.asc_CUserInfo();
		user.put_Id(userConfig["id"]);
		user.put_FullName(userConfig["name"]);
		var info = new Asc.asc_CDocInfo();
		info.put_Id(documentConfig["key"]);
		info.put_Url(documentConfig["url"]);
		info.put_Title(documentConfig["title"]);
		info.put_Format(documentConfig["fileType"]);
		info.put_Token(config["token"]);
		info.put_Permissions(documentConfig["permissions"] || {});
		info.put_CallbackUrl(editorConfig["callbackUrl"]);
		info.put_Mode(editorConfig["mode"]);
		info.put_UserInfo(user);
		// Fast unless the integration says otherwise, as in web-apps (the connector leaves it out
		// for viewers, who get the others' changes only in fast co-editing)
		if (info.put_CoEditingMode)
			info.put_CoEditingMode((editorConfig["coEditing"] && editorConfig["coEditing"]["mode"]) || "fast");
		api.asc_setDocInfo(info);
		// After the server's license the document is opened, as web-apps does (once: the
		// permissions may come again, and each load starts an action that blocks saving)
		// (spreadsheets: sdkjs loads it itself, when connected)
		var loading = false;
		var loadDocument = api.asc_LoadDocument;
		api.asc_LoadDocument = function () {
			loading = true;
			return loadDocument.apply(this, arguments);
		};
		api.asc_registerCallback("asc_onGetEditorPermissions", function () {
			if (!loading)
				api.asc_LoadDocument();
		});
		// After sdkjs finished: it leaves its silent mode after this event, which the engine's
		// start leaves too (layout would stay off)
		api.asc_registerCallback("asc_onDocumentContentReady", function () {
			window.setTimeout(restartEngine, 0);
		});
		// Who else is in the session
		function participants(users) {
			var me = api.CoAuthoringApi.getUserConnectionId();
			co.participants = Object.keys(users || {}).map(function (id) {
				var user = users[id];
				return { "id": user.asc_getId(), "name": user.asc_getUserName(), "color": user.asc_getColor(),
					"view": !!user.asc_getView(), "me": user.asc_getId() === me };
			});
		}
		api.asc_registerCallback("asc_onAuthParticipantsChanged", participants);
		api.asc_registerCallback("asc_onParticipantsChanged", participants);
		// The connection: sdkjs blocks editing while it reconnects, and turns to viewing when it
		// can't (asc_onCoAuthoringDisconnect)
		api.asc_registerCallback("asc_onStartAction", function (type, id) {
			if (id === Asc.c_oAscAsyncAction.Disconnect)
				co.reconnecting = true;
		});
		api.asc_registerCallback("asc_onEndAction", function (type, id) {
			if (id === Asc.c_oAscAsyncAction.Disconnect)
				co.reconnecting = false;
		});
		api.asc_registerCallback("asc_onCoAuthoringDisconnect", function () {
			co.disconnected = true;
			co.reconnecting = false;
		});
		// Changes go to the others at once (fast co-editing), sent each second
		api.asc_SetFastCollaborative(true);
		api.asc_setAutoSaveGap(1);
		// Someone who may only view joins as a viewer, as in web-apps: sdkjs applies the others'
		// changes as they come (live viewer) and edits nothing
		co.viewing = editorConfig["mode"] === "view";
		// The PDF editor isn't in view mode for viewers (they fill forms in), as in web-apps
		if (co.viewing && api.isPdfEditor && api.isPdfEditor())
			api.asc_setPdfViewer(true);
		else if (co.viewing)
			api.asc_setViewMode(true);
		// The real client (in docbuilder sdkjs would work offline)
		api.CoAuthoringApi.set_url(null);
		api._coAuthoringInit();
	};

	// What sdkjs does on its 40 ms interval in the web editor (sending changes, unlocking); the
	// app calls it on a timer while co-editing
	engine["coTick"] = function () {
		if (api.isDocumentLoadComplete)
			api._autoSave();
	};
	// Before leaving the session: the changes not sent yet go now, not when sdkjs would send them
	// (a second or two after the last one). True while some still wait for the server's answer;
	// the app asks again (carrying the outbox) until none do
	engine["coFlush"] = function () {
		if (!api.isDocumentLoadComplete || !co.socket)
			return false;
		if (api.canSave && api._haveChanges())
			api.asc_Save(true);
		return !api.canSave || api._haveChanges();
	};

	// What sdkjs sends, as JSON: [{type: "connect", options} | {type: "emit", name, data} |
	// {type: "disconnect"} | {type: "auth", auth: {token, session}} (new tokens for reconnecting) |
	// {type: "reconnection", name: "attempts" | "delay" | "delayMax", value} |
	// {type: "fetch", url, name} (a picture to download into the images directory)]
	engine["coTakeOutbox"] = function () {
		// sdkjs changes the tokens in the socket's options
		if (co.socket) {
			var tokens = authTokens(co.socket.options);
			if (tokens !== co.sentAuth) {
				co.sentAuth = tokens;
				co.outbox.push({ "type": "auth", "auth": JSON.parse(tokens) });
			}
		}
		if (co.locksChanged) {
			co.locksChanged = false;
			if (co.repaint)
				co.repaint();
		}
		var messages = co.outbox;
		co.outbox = [];
		return JSON.stringify(messages);
	};

	// An event of the socket (connect, message, disconnect, connect_error) or of its manager
	// (reconnect_failed), with its arguments as a JSON array
	engine["coReceive"] = function (name, argsJson) {
		var socket = co.socket;
		if (!socket)
			return;
		var args = argsJson ? JSON.parse(argsJson) : [];
		if (name === "reconnect_failed")
			socket.fire(socket.managerEvents, name, args);
		else
			socket.fire(socket.events, name, args);
		if (name === "message" && co.repaintOnMessages && co.repaint && args[0] && args[0]["type"] !== "cursor")
			co.repaint();
	};

	// A file the app downloaded for a URL of the server
	engine["coSetFile"] = function (url, path) {
		co.files[url] = path;
	};

	// Whether the engine started again on the server's document since the last call: the app
	// reads pages and sets languages, translations and the like again
	engine["coTakeReloaded"] = function () {
		var reloaded = !!co.reloaded;
		co.reloaded = false;
		return reloaded;
	};

	// A picture the app downloaded (a fetch of coTakeOutbox) is in the images directory
	engine["coImageLoaded"] = function (name) {
		if (co.repaint)
			co.repaint();
	};

	// Where the app uploads a picture to insert (JSON: {url, token}): the server answers with
	// its name in the document and URL ({"media/name.png": url}), for coAddUrls; then the
	// picture is inserted by that name (insertImage)
	engine["coUploadInfo"] = function () {
		return JSON.stringify({ "documentId": api.documentId, "token": api.CoAuthoringApi.get_jwt() });
	};

	engine["coAddUrls"] = function (json) {
		AscCommon.g_oDocumentUrls.addUrls(JSON.parse(json));
	};

	engine["coState"] = function () {
		return JSON.stringify(engine["coEditingState"]());
	};

	// The session for the app's view: state (sdkjs' ConnectionState), whether it reconnects or
	// has ended (disconnected: sdkjs turned to viewing), the participants ({id, name, color,
	// view, me}) and others' cursors ({user, name, color, page, x1, y1, x2, y2}); null without one
	engine["coEditingState"] = function () {
		var coApi = api.CoAuthoringApi && api.CoAuthoringApi._CoAuthoringApi;
		if (!co.socket)
			return null;
		// sdkjs moves others' cursors after changes when it draws a page
		var collaborative = AscCommon.CollaborativeEditing;
		if (Object.keys(co.cursors).length && collaborative && collaborative.Update_ForeignCursorsPositions)
			collaborative.Update_ForeignCursorsPositions();
		var colors = {};
		co.participants.forEach(function (user) { colors[user.id] = user; });
		var cursors = Object.keys(co.cursors).map(function (id) {
			var cursor = co.cursors[id];
			var user = colors[id];
			return {
				"user": id, "name": user ? user.name : "", "page": cursor.page,
				"color": user ? user.color : "#" + ("000000" + AscCommon.getUserColorById(cursor.shortId, null, true, true).toString(16)).substr(-6),
				"x1": cursor.x1, "y1": cursor.y1, "x2": cursor.x2, "y2": cursor.y2
			};
		});
		return {
			"state": coApi ? coApi.get_state() : -1,
			"reconnecting": co.reconnecting,
			"disconnected": co.disconnected,
			"participants": co.participants,
			"cursors": cursors,
			"selections": foreignSelections(colors)
		};
	};

	// Spreadsheets: the cells others selected on the active sheet ({user, name, color, editing,
	// ranges: [[c1, r1, c2, r2]]}), which the web editor frames in their color
	function foreignSelections(users) {
		var collaborative = isSpreadsheet && api.collaborativeEditing;
		if (!collaborative || !api.wbModel)
			return [];
		var sheetId = api.wbModel.getActiveWs().getId();
		var data = collaborative.m_aForeignCursorsData;
		return Object.keys(data).filter(function (id) {
			return data[id] && data[id].sheetId === sheetId && data[id].ranges;
		}).map(function (id) {
			var selection = data[id];
			var user = users[id];
			return {
				"user": id, "name": user ? user.name : "", "editing": !!selection.isEdit,
				"color": user ? user.color : "#" + ("000000" + AscCommon.getUserColorById(selection.shortId, null, true, true).toString(16)).substr(-6),
				"ranges": selection.ranges.map(function (range) { return [range.c1, range.r1, range.c2, range.r2]; })
			};
		});
	}
}

// Starts the engine on sdkjs' current document (again after co-editing loaded the server's)
window["eoStartEngine"] = function () {
	var api = window["Asc"]["editor"];
	if (api.editorId === AscCommon.c_oEditorId.Spreadsheet) {
		spreadsheetEngine(window, api);
		return;
	}
	var logicDocument = api.WordControl.m_oLogicDocument;
	var drawingDocument = api.WordControl.m_oDrawingDocument;
	var native = window["native"];
	var isPresentation = api.editorId === AscCommon.c_oEditorId.Presentation;

	window["eoCanvas"]();

	// Lay out with timers, as the web editor does, instead of the whole document at once
	window["NATIVE_EDITOR_ENJINE_SYNC_RECALC"] = false;

	// docpostype_DrawingObjects of word/Editor/Document.js (not exported)
	var DOC_POS_DRAWING_OBJECTS = 0x03;

	// What differs between the editors: pages, layout and where selections come from.
	// Selections are collected from the document in getState(), because the web editor draws
	// them on an overlay canvas the engine doesn't have.
	var documentEditor = {
		layout: function () {
			logicDocument.MoveCursorToStartPos();
			logicDocument.RecalculateFromStart();
		},
		pageCount: function () { return drawingDocument.m_lPagesCount; },
		pageWidth: function (page) { return drawingDocument.m_arrPages[page].width_mm; },
		pageHeight: function (page) { return drawingDocument.m_arrPages[page].height_mm; },
		isLayoutPending: function () {
			return logicDocument.FullRecalc.Id !== null || !!logicDocument.HdrFtrRecalc.Id;
		},
		drawTextSelection: function () {
			if (!logicDocument.IsSelectionUse() || logicDocument.IsSelectionEmpty())
				return;
			for (var page = 0; page < drawingDocument.m_lPagesCount; ++page)
				logicDocument.DrawSelectionOnPage(page);
		},
		drawingController: function () { return logicDocument.DrawingObjects; },
		// Selected pictures and shapes, with the page each one is on
		selectedDrawings: function () {
			// Not while editing the text of a shape
			var controller = logicDocument.DrawingObjects;
			if (!controller || logicDocument.GetDocPosType() !== DOC_POS_DRAWING_OBJECTS || controller.getTargetDocContent())
				return [];
			return controller.getSelectedArray().map(function (drawing) {
				return { drawing: drawing, page: drawing.selectStartPage !== undefined && drawing.selectStartPage !== -1
					? drawing.selectStartPage : drawing.parent.PageNum };
			});
		}
	};

	var presentationEditor = {
		layout: function () {
			api.asc_nativeCalculateFile();
		},
		pageCount: function () { return logicDocument.GetSlidesCount(); },
		pageWidth: function () { return logicDocument.GetWidthMM(); },
		pageHeight: function () { return logicDocument.GetHeightMM(); },
		isLayoutPending: function () { return false; },
		// Text in a shape on the current slide; sdkjs draws it as page 0 of the shape's text
		drawTextSelection: function () {
			var controller = logicDocument.GetCurrentController();
			var content = controller && controller.getTargetDocContent();
			if (!content || !content.IsSelectionUse() || content.IsSelectionEmpty())
				return;
			selectionPage = logicDocument.CurPage;
			controller.drawTextSelection(logicDocument.CurPage);
			selectionPage = null;
		},
		drawingController: function () { return logicDocument.GetCurrentController(); },
		selectedDrawings: function () {
			var controller = logicDocument.GetCurrentController();
			if (!controller || controller.getTargetDocContent())
				return [];
			return controller.getSelectedArray().map(function (drawing) {
				return { drawing: drawing, page: logicDocument.CurPage };
			});
		}
	};

	var editor = isPresentation ? presentationEditor : documentEditor;
	drawingDocument.CanvasHitContext = createHitContext();

	// sdkjs switches slides (after adding one, ...) through the web editor's view, which
	// returns early without one
	if (isPresentation) {
		// Nor is there an animation pane; the web editor's would keep the first document's
		// slides when co-editing loads the server's version
		api.WordControl.m_oAnimPaneApi = null;
		// The page fits its zoom after layout, drawing the slide on its canvas (which fails
		// when co-editing loads the server's version); the engine draws slides itself
		api.WordControl.CalculateDocumentSize = function () {};
		api.WordControl.GoToPage = function (slide) {
			if (slide < 0 || slide >= logicDocument.GetSlidesCount())
				return;
			drawingDocument.SlideCurrent = slide;
			logicDocument.Set_CurPage(slide);
		};
		api.WordControl.GetSlidesCount = function () { return logicDocument.GetSlidesCount(); };
		api.WordControl.onNextPage = function () { api.WordControl.GoToPage(logicDocument.CurPage + 1); };
		api.WordControl.onPrevPage = function () { api.WordControl.GoToPage(logicDocument.CurPage - 1); };
		// The app scrolls to the cursor itself. The web editor's view scrolls there and moves its
		// cursor element after each paint; without scroll bars that threw, and as the paint never
		// ended, then every update of the cursor, applying others' changes too
		Object.defineProperty(drawingDocument, "UpdateTargetFromPaint", { get: function () { return false; }, set: function () {} });
	}
	// Page for selections sdkjs draws relative to a shape (presentations)
	var selectionPage = null;

	// Builder mode opens documents without layout, interface events or undo history
	api.asc_SetSilentMode(false);
	AscCommon.History.TurnOnChanges();
	editor.layout();
	api.ShowParaMarks = false;

	// Directories for fonts and the document's images; passing a plain object (not the
	// native control) keeps the app image the engine attached to the graphics object
	var resources = {
		"isResourcesObject": true,
		"fontsDirectory": native["GetFontsDirectory"](),
		"imagesDirectory": native["GetImagesPath"]()
	};

	var engine = window["eoEngine"] = {};
	engine["takeImage"] = takeImage;
	coEditingCommands(engine, api, allPagesChanged);
	// Texts sdkjs puts into documents (table of contents, headers, placeholders), by their English text
	engine["setTranslations"] = function (map) {
		AscCommon.translateManager.init(map);
	};

	// Graphics object for the next tile; the engine attaches its pixel buffer before drawTile()
	engine["tile"] = null;

	engine["getPageCount"] = function () {
		return editor.pageCount();
	};

	engine["getPageWidth"] = function (page) {
		return page < 0 ? previews.size(-1 - page)[0] : editor.pageWidth(page);
	};

	engine["getPageHeight"] = function (page) {
		return page < 0 ? previews.size(-1 - page)[1] : editor.pageHeight(page);
	};

	engine["beginTile"] = function () {
		engine["tile"] = new AscCommon.CNativeGraphics();
	};

	// Draws the area (x, y, width, height) of a page rendered at pageWidth x pageHeight pixels
	var previewKinds = {};
	var previews = previewCommands(engine, resources, previewKinds);
	// Of a slide being shown (slides.js)
	var slideLayers = null;

	engine["drawTile"] = function (page, pageWidth, pageHeight, x, y, width, height) {
		if (page < 0)
			return previews.draw(-1 - page, pageWidth, pageHeight, x, y, width, height);
		var widthMm = editor.pageWidth(page);
		var heightMm = editor.pageHeight(page);
		var mmPerPixelX = widthMm / pageWidth;
		var mmPerPixelY = heightMm / pageHeight;

		var g = engine["tile"];
		g.width = width;
		g.height = height;
		g.create(resources, width, height, width * mmPerPixelX, height * mmPerPixelY);
		g.CoordTransformOffset(-x, -y);
		g.transform(1, 0, 0, 1, 0, 0);

		if (slideLayers && slideLayers.hasLayer()) {
			slideLayers.drawLayer(g);
			g.Native["Destroy"]();
			engine["tile"] = null;
			return;
		}

		// Paper
		g.b_color1(255, 255, 255, 255);
		g._s();
		g._m(0, 0);
		g._l(widthMm, 0);
		g._l(widthMm, heightMm);
		g._l(0, heightMm);
		g._z();
		g.df();

		logicDocument.DrawPage(page, g);

		// Releases the engine's app image, not its pixel buffer
		g.Native["Destroy"]();
		engine["tile"] = null;
	};

	// ---------------------------------------------------------------------------------
	// Editing. The app reads the editor's view state after each command (getState):
	// cursor, selection, pages to draw again and the toolbar state. The drawing document
	// computes these for the web editor's overlay; its methods are wrapped to keep them.
	// Positions are page millimeters, already transformed for text in shapes.

	var state = {
		"cursor": null,       // {page, x1, y1, x2, y2} of the cursor line, or null when hidden
		"selection": [],      // [{page, points: [x1, y1, ... x4, y4]}]
		"drawings": [],       // selected pictures and shapes: [{page, points: [x1, y1, ... x4, y4]}]
		"guides": [],         // presentations: lines a shape being moved is in line with: [[0, x] or [1, y]] (mm)
		"dirtyPages": {},     // pages to draw again
		"layoutChanged": false,
		"layoutPending": false, // pages still to lay out: call tick()
		"currentPage": -1,     // presentations: the current slide
		"mobileView": false,   // documents: laid out for the screen (setMobileView)
		"navigate": null,      // {page, y}: a place to show (setMobileView keeps one in view), reported once
		"modified": false,     // changed since opening or the last save
		"error": null,         // exception of the last command (see reportError), reported once
		"interface": {}       // asc_on* values: bold, italic, canUndo, ...
	};
	var cursorVisible = false;
	var cursorPosition = null;

	function transformPoint(x, y) {
		var matrix = drawingDocument.TextMatrix;
		if (!matrix)
			return [x, y];
		return [matrix.TransformPointX(x, y), matrix.TransformPointY(x, y)];
	}

	function updateCursor() {
		if (!cursorVisible || !cursorPosition) {
			state["cursor"] = null;
			return;
		}
		var height = drawingDocument.m_dTargetSize;
		var top = transformPoint(cursorPosition.x, cursorPosition.y);
		var bottom = transformPoint(cursorPosition.x, cursorPosition.y + height);
		state["cursor"] = { "page": cursorPosition.page, "x1": top[0], "y1": top[1], "x2": bottom[0], "y2": bottom[1] };
	}

	function wrap(name, after) {
		var original = drawingDocument[name];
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
	wrap("TargetShow", function () {
		cursorVisible = true;
		updateCursor();
	});
	wrap("TargetEnd", function () {
		cursorVisible = false;
		updateCursor();
	});
	// Collects the selection drawn by sdkjs (see updateSelection) instead of drawing it
	drawingDocument["AddPageSelection"] = function (page, x, y, w, h) {
		var points = [];
		[[x, y], [x + w, y], [x + w, y + h], [x, y + h]].forEach(function (corner) {
			points = points.concat(transformPoint(corner[0], corner[1]));
		});
		state["selection"].push({ "page": selectionPage !== null ? selectionPage : page, "points": points });
	};

	function updateSelection() {
		state["selection"] = [];
		// Text in shapes sets its transform while drawing; the cursor keeps its own
		var textMatrix = drawingDocument.TextMatrix;
		editor.drawTextSelection();
		drawingDocument.TextMatrix = textMatrix;

		state["drawings"] = drawingStates(editor.selectedDrawings(), editor.drawingController(), isPresentation);
	}

	function pageChanged(page) {
		state["dirtyPages"][page] = true;
		state["layoutChanged"] = true;
	}

	if (isPresentation) {
		// Replaced: the web editor also redraws its cached slide picture and thumbnails here
		drawingDocument["OnRecalculateSlide"] = function (index) {
			api.sendEvent("asc_onDocumentChanged");
			pageChanged(index);
		};
	} else {
		wrap("OnRecalculatePage", pageChanged);
		wrap("OnRepaintPage", function (page) {
			state["dirtyPages"][page] = true;
		});
	}
	wrap("OnEndRecalculate", function () {
		state["layoutChanged"] = true;
	});

	["asc_onBold", "asc_onItalic", "asc_onUnderline", "asc_onStrikeout", "asc_onCanUndo", "asc_onCanRedo",
		"asc_onPrAlign", "asc_onDocumentModifiedChanged"].forEach(function (name) {
		api.asc_registerCallback(name, function (value) {
			state["interface"][name.substring("asc_on".length)] = value;
		});
	});

	// Interface updates (bold, italic, ...) wait for the web editor's "document loaded"
	// step (onDocumentContentReady), which builder mode doesn't run
	api.isDocumentLoadComplete = true;

	// Cursor and toolbar state for the start
	logicDocument.Document_UpdateInterfaceState();
	logicDocument.Document_UpdateSelectionState();

	// Text formatting of the selected pictures, shapes and charts (not of text in them): bold, sizes
	// and colors go to their text, but sdkjs reports it only for paragraphs (UpdateTextPr)
	function drawingTextPr() {
		if (editor.selectedDrawings().length === 0)
			return null;
		var controller = editor.drawingController();
		return controller && controller.getParagraphTextPr ? controller.getParagraphTextPr() || null : null;
	}

	// The last change in the history, null for none; the one the state is known for
	function lastChange() {
		var history = AscCommon.History;
		return history.Index >= 0 ? history.Points[history.Index] : null;
	}
	var knownChange = lastChange();

	// State as JSON; pages to draw again and layout changes are reported once
	engine["getState"] = function () {
		updateSelection();
		var textPr = drawingTextPr();
		if (textPr) {
			state["interface"]["Bold"] = !!textPr.Bold;
			state["interface"]["Italic"] = !!textPr.Italic;
			state["interface"]["Underline"] = !!textPr.Underline;
		}
		// Some of sdkjs' actions end without saying that something changed (a bookmark, the crop of a
		// picture): it would be lost when the document is closed
		if (lastChange() !== knownChange) {
			knownChange = lastChange();
			logicDocument.Document_UpdateUndoRedoState();
		}
		// A new password (Document::SetPassword) is saved like a change
		state["modified"] = api.isDocumentModified() || !!engine["passwordChanged"];
		state["layoutPending"] = isLayoutPending();
		state["currentPage"] = isPresentation ? logicDocument.CurPage : -1;
		state["mobileView"] = !!mobileView;
		try {
			state["format"] = formatState();
		} catch (e) {
			state["format"] = {};
		}
		try {
			// Presentations: only whether the cursor is in a table or an equation
			state["structure"] = isPresentation ? { "inTable": !!selectedElement(Asc.c_oAscTypeSelectElement.Table) } : structureState();
			state["structure"]["inEquation"] = !!selectedMath();
			state["structure"]["table"] = isPresentation ? null : tableBorders();
			state["structure"]["canMergeCells"] = state["structure"]["inTable"] && !!api.CheckBeforeMergeCells();
		} catch (e) {
			state["structure"] = null;
		}
		try {
			state["forms"] = isPresentation ? null : formState();
		} catch (e) {
			state["forms"] = null;
		}
		try {
			state["chart"] = engine["chartState"]();
		} catch (e) {
			state["chart"] = null;
		}
		try {
			state["spelling"] = engine["spellState"]();
		} catch (e) {
			state["spelling"] = null;
		}
		try {
			state["link"] = linkAtCursor();
		} catch (e) {
			state["link"] = null;
		}
		state["coEditing"] = engine["coEditingState"]();
		var result = JSON.stringify(state);
		state["dirtyPages"] = {};
		state["layoutChanged"] = false;
		state["error"] = null;
		state["openUrl"] = null;
		state["shownComments"] = [];
		state["navigate"] = null;
		return result;
	};

	// Another view shows the document from now on (the app's window was made anew): what the state
	// tells only when it changes, again
	engine["showAgain"] = function () {
		engine["finishComposingText"]();
		state["layoutChanged"] = true;
	};

	// Commands run in try/catch (EditorDocument): an exception in sdkjs is reported with the
	// state instead of losing it
	engine["reportError"] = function (e) {
		state["error"] = String(e) + (e && e.stack ? "\n" + e.stack : "");
	};

	function isLayoutPending() {
		return timers.length > 0 && editor.isLayoutPending();
	}

	engine["tick"] = runTimers;

	// Mouse/touch input at page coordinates (mm). type: 0 down, 1 move, 2 up
	// addToSelection: like Ctrl+click, adds a picture or shape to the selected ones
	// extend: like Shift+click, extends the selection to the point
	engine["mouse"] = function (type, page, x, y, clickCount, addToSelection, extend) {
		engine["finishComposingText"]();
		state["guides"] = [];
		var e = mouseEvent(type, clickCount, addToSelection, extend);
		if (type === 0)
			logicDocument.OnMouseDown(e, x, y, page);
		else if (type === 1)
			logicDocument.OnMouseMove(e, x, y, page);
		else
			logicDocument.OnMouseUp(e, x, y, page);
		if (type === 2)
			state["guides"] = [];
	};
	// The web editor draws them on its overlay
	if (isPresentation) {
		drawingDocument.DrawVerAnchor = function (page, x) { state["guides"].push([0, x]); };
		drawingDocument.DrawHorAnchor = function (page, y) { state["guides"].push([1, y]); };
	}

	// Selects from the start to the end point (page coordinates, mm): selection handles.
	// The old selection goes first, so pressing on it doesn't start dragging its text.
	engine["select"] = function (startPage, startX, startY, endPage, endX, endY) {
		engine["finishComposingText"]();
		logicDocument.RemoveSelection();
		var e = new AscCommon.CMouseEventHandler();
		e.Button = 0;
		e.ClickCount = 1;
		e.Type = AscCommon.g_mouse_event_type_down;
		logicDocument.OnMouseDown(e, startX, startY, startPage);
		e.Type = AscCommon.g_mouse_event_type_move;
		e.IsPressed = true;
		e.IsLocked = true;
		logicDocument.OnMouseMove(e, endX, endY, endPage);
		e.Type = AscCommon.g_mouse_event_type_up;
		e.IsPressed = false;
		logicDocument.OnMouseUp(e, endX, endY, endPage);
	};

	// Dragging text and pictures: where in the text they go at a point of a page (mm)
	function nearestText(page, x, y) {
		if (isPresentation && page !== logicDocument.CurPage)
			api.WordControl.GoToPage(page);
		var place = logicDocument.Get_NearestPos(page, x, y);
		return place && place.Paragraph ? place : null;
	}

	// That place as a cursor line, as the state's: {page, x1, y1, x2, y2}; "" where there is no text
	engine["dropPlace"] = function (page, x, y) {
		if (isPresentation && page !== logicDocument.CurPage)
			return "";
		var place = nearestText(page, x, y);
		if (!place)
			return "";
		var matrix = place.transform || place.Transform;
		function point(left, top) {
			return matrix ? [matrix.TransformPointX(left, top), matrix.TransformPointY(left, top)] : [left, top];
		}
		var top = point(place.X, place.Y);
		var bottom = point(place.X, place.Y + place.Height);
		return JSON.stringify({ "page": isPresentation ? page : place.PageNum, "x1": top[0], "y1": top[1], "x2": bottom[0], "y2": bottom[1] });
	};

	// The cursor to that place, with nothing selected: what is dropped there is pasted next
	engine["dropAt"] = function (page, x, y) {
		engine["finishComposingText"]();
		var place = nearestText(page, x, y);
		logicDocument.RemoveSelection();
		if (!place)
			return;
		place.Paragraph.Cursor_MoveToNearPos(place);
		place.Paragraph.Document_SetThisElementCurrent(false);
		logicDocument.Document_UpdateSelectionState();
		logicDocument.Document_UpdateInterfaceState();
	};

	// The selected text to that place, in one step of undo; dropped on itself it stays
	engine["moveSelectionTo"] = function (page, x, y) {
		engine["finishComposingText"]();
		var place = nearestText(page, x, y);
		if (place)
			logicDocument.OnEndTextDrag(place, false);
	};

	// Keys with web key codes (8 backspace, 13 enter, 37-40 arrows, 46 delete, ...)
	// A tap on a chart also selects the part of it under the finger (legend, title, ...), which
	// Delete, Backspace, copy and cut would take instead: they take the chart, unless its text
	// is edited
	function selectWholeChart() {
		var controller = editor.drawingController();
		var chart = controller && controller.selection && controller.selection.chartSelection;
		if (!chart || chart.selection.textSelection)
			return;
		chart.resetSelection();
		controller.selection.chartSelection = null;
	}

	// sdkjs has most of the desktop editors' shortcuts (word/Editor/Shortcuts.js): Ctrl+Enter, Ctrl+]...
	engine["keyDown"] = function (keyCode, shift, ctrl, alt) {
		// Keyboards may send keys (Enter) while composing a word: the word stays where it is,
		// later words are composed where the cursor is then
		engine["finishComposingText"]();
		if (!isPresentation && ctrl) {
			// Word's keys for styles: Ctrl+Alt+1 to 3 for headings (Alt+1 to 3 in sdkjs), Ctrl+Shift+N
			// for the usual text
			if (alt && keyCode >= 49 && keyCode <= 51)
				ctrl = false;
			else if (shift && !alt && keyCode === 78) {
				var styles = logicDocument.Get_Styles();
				api.put_Style(styles.Get(styles.Get_Default_Paragraph()).Get_Name());
				return;
			}
		}
		if (keyCode === 8 || keyCode === 46)
			selectWholeChart();
		var e = new AscCommon.CKeyboardEvent();
		e.KeyCode = keyCode;
		e.ShiftKey = shift;
		e.CtrlKey = ctrl;
		e.AltKey = !!alt;
		logicDocument.OnKeyDown(e);
	};

	// Typing with a drawing selected (its frame, no text cursor): a shape takes it into its text
	// (sdkjs adds a text body). Documents: a picture or group has no text, so sdkjs leaves it for
	// the text next to it on the first letter, which it drops; here the typing goes there whole.
	// Presentations ignore typing on those, as the web editor does.
	// Drawings selected in a group are its (selectedDrawings), and sdkjs leaves the group for the text.
	function leaveDrawingForText() {
		if (isPresentation)
			return;
		var selected = editor.selectedDrawings();
		if (selected.length === 0)
			return;
		var controller = editor.drawingController();
		var group = controller.selection.groupSelection;
		if (controller.selection.chartSelection || (group && group.selection.chartSelection))
			return;
		var drawing = selected[0].drawing;
		var type = drawing.getObjectType();
		if (selected.length === 1 && ((type === AscDFH.historyitem_type_Shape && drawing.canEditText()) || type === AscDFH.historyitem_type_GraphicFrame))
			return;
		var parent = (group || drawing).parent;
		if (parent && parent.GoToText) {
			parent.GoToText();
			controller.resetSelection();
		}
	}

	engine["enterText"] = function (text) {
		leaveDrawingForText();
		api.asc_enterText(text);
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

	// Text the keyboard is still composing (suggestions); replaced until it's committed
	var composing = false;

	engine["setComposingText"] = function (text) {
		if (!composing)
			composing = api.Begin_CompositeInput() !== false;
		api.Replace_CompositeText(codePoints(text));
	};

	engine["finishComposingText"] = function () {
		if (composing)
			api.End_CompositeInput();
		composing = false;
	};

	// Text from the keyboard: replaces the composed text, if any
	engine["commitText"] = function (text) {
		if (composing) {
			engine["setComposingText"](text);
			engine["finishComposingText"]();
		} else {
			engine["enterText"](text);
		}
	};

	// What was dictated: its lines, with Enter between them. Composed text isn't joined with what was
	// typed before, so all of it can be taken back; undoDictated undoes only the last step if
	// something else was done since.
	var dictated = [];
	engine["dictate"] = function (text) {
		engine["finishComposingText"]();
		leaveDrawingForText();
		var from = AscCommon.History.Index;
		text.split("\n").forEach(function (line, index) {
			if (index > 0)
				engine["keyDown"](13, false, false, false);
			if (line) {
				engine["setComposingText"](line);
				engine["finishComposingText"]();
			}
		});
		dictated.push({ from: from, to: AscCommon.History.Index });
	};
	engine["undoDictated"] = function () {
		var last = dictated.pop();
		if (!last || last.to !== AscCommon.History.Index || last.from >= last.to) {
			dictated = [];
			engine["undo"]();
			return;
		}
		for (var steps = last.to - last.from; steps > 0; steps--)
			engine["undo"]();
	};

	// Clipboard. Copy returns the selection as plain text, in sdkjs' internal format (for pasting
	// into documents here) and as HTML (for other apps), as JSON: see eoHtml.copy.
	var clipboardFormat = AscCommon.c_oAscClipboardDataFormat;

	// The web editor initializes the paste helper with its clipboard; without it, pastes
	// never end (the document's action stays open)
	AscCommon.g_specialPasteHelper.Init(api);

	engine["copy"] = function () {
		selectWholeChart();
		return eoHtml.copy(api);
	};

	engine["cut"] = function () {
		selectWholeChart();
		api.asc_SelectionCut();
	};

	// Pastes the internal format if given (pictures: see eoHtml.pasteInternal), else the text with the
	// format in html, else plain text
	engine["paste"] = function (text, internal, html, pictures) {
		engine["finishComposingText"]();
		if (internal)
			eoHtml.pasteInternal(api, internal, pictures);
		else if (!html || !eoHtml.paste(api, html, text, !isPresentation))
			api.asc_PasteData(clipboardFormat.Text, text);
	};

	engine["selectAll"] = function () {
		engine["finishComposingText"]();
		logicDocument.SelectAll();
	};

	// Saving (Document::Save). After exporting to PDF, docbuilder turns builder mode's
	// silent mode back on (its recalculation counter is balanced, the interface flags
	// are not) and lays the document out again; editing continues where it was.
	var savedState = null;

	engine["beforeSave"] = function () {
		engine["finishComposingText"]();
		if (!isPresentation)
			savedState = logicDocument.SaveDocumentState();
	};

	engine["afterSave"] = function (success) {
		logicDocument.TurnOn_InterfaceEvents(false);
		if (!isPresentation)
			logicDocument.TurnOn_RecalculateCurPos(false);
		if (savedState) {
			logicDocument.LoadDocumentState(savedState);
			logicDocument.UpdateSelection();
			logicDocument.Document_UpdateInterfaceState();
		}
		savedState = null;
		// savesCopy: what is written is a copy, the document itself still isn't saved
		if (success && !engine["savesCopy"]) {
			api.SetUnchangedDocument();
			knownChange = lastChange();
			engine["passwordChanged"] = false;
		}
	};

	// ---------------------------------------------------------------------------------
	// Text and paragraph formatting

	function hexOf(color) {
		if (!color || color.Auto)
			return "";
		var r = color.r !== undefined ? color.r : color.R, g = color.g !== undefined ? color.g : color.G, b = color.b !== undefined ? color.b : color.B;
		if (r === undefined)
			return "";
		return [r, g, b].map(function (v) { return ("0" + v.toString(16)).slice(-2); }).join("").toUpperCase();
	}

	// Formatting at the cursor or of the selection, for the formatting panel
	function formatState() {
		var textPr = drawingTextPr() || (logicDocument.GetCalculatedTextPr ? logicDocument.GetCalculatedTextPr() : null);
		var paraPr = logicDocument.GetCalculatedParaPr ? logicDocument.GetCalculatedParaPr() : null;
		var result = {};
		if (textPr) {
			var theme = isPresentation ? logicDocument.Get_Theme() : logicDocument.GetTheme();
			result["FontName"] = themeFontName(theme, textPr.FontFamily ? textPr.FontFamily.Name : "");
			result["FontSize"] = textPr.FontSize || 0;
			result["Strikeout"] = !!textPr.Strikeout;
			result["Caps"] = !!textPr.Caps;
			result["SmallCaps"] = !!textPr.SmallCaps;
			result["VertAlign"] = textPr.VertAlign || 0;
			var color = textPr.Color;
			if (textPr.Unifill && textPr.Unifill.fill && textPr.Unifill.fill.color) {
				// Theme colors as the color scheme has them now
				textPr.Unifill.check(theme, logicDocument.Get_ColorMap());
				color = textPr.Unifill.fill.color.RGBA;
			}
			result["Color"] = hexOf(color);
			result["Highlight"] = textPr.HighLight && textPr.HighLight !== -1 ? hexOf(textPr.HighLight) : "";
		}
		result["Rtl"] = !!(paraPr && paraPr.Bidi);
		if (paraPr && paraPr.Spacing) {
			result["LineRule"] = paraPr.Spacing.LineRule;
			result["Line"] = paraPr.Spacing.Line;
			result["SpacingBefore"] = paraPr.Spacing.Before;
			result["SpacingAfter"] = paraPr.Spacing.After;
		}
		// -1 no list, 0 bullets, 1 numbers (documents' bullets are numbering too: by its level)
		if (isPresentation) {
			result["List"] = paraPr && paraPr.Bullet ? AscFormat.fGetListTypeFromBullet(paraPr.Bullet).Type : -1;
		} else {
			var numId = api.asc_GetCurrentNumberingId ? api.asc_GetCurrentNumberingId() : null;
			var num = numId !== null ? logicDocument.GetNumbering().GetNum(numId) : null;
			var level = num ? num.GetLvl(paraPr && paraPr.NumPr && paraPr.NumPr.Lvl ? paraPr.NumPr.Lvl : 0) : null;
			result["List"] = level ? (level.IsBulleted() ? 0 : 1) : -1;
			// The advanced settings (setParagraphOption, setFirstLineIndent)
			if (paraPr) {
				result["ContextualSpacing"] = !!paraPr.ContextualSpacing;
				result["PageBreakBefore"] = !!paraPr.PageBreakBefore;
				result["WidowControl"] = !!paraPr.WidowControl;
				result["KeepLines"] = !!paraPr.KeepLines;
				result["KeepNext"] = !!paraPr.KeepNext;
				result["SuppressLineNumbers"] = !!paraPr.SuppressLineNumbers;
				result["FirstLine"] = paraPr.Ind && paraPr.Ind.FirstLine ? paraPr.Ind.FirstLine : 0;
				// The background color, "" for none
				var shd = paraPr.Shd;
				var shdColor = shd && !shd.IsNil() ? shd.GetSimpleColor(logicDocument.GetTheme(), logicDocument.Get_ColorMap ? logicDocument.Get_ColorMap() : null) : null;
				result["Shading"] = shdColor && !shdColor.Auto ? hexOf(shdColor) : "";
			}
			var styles = logicDocument.Get_Styles();
			var styleId = paraPr && paraPr.PStyle ? paraPr.PStyle : styles.Get_Default_Paragraph();
			var style = styleId && styles.Get(styleId);
			result["Style"] = style ? style.Get_Name() : "";
		}
		return result;
	}

	engine["setFontName"] = function (name) { api.put_TextPrFontName(name); };
	engine["setFontSize"] = function (size) { api.put_TextPrFontSize(size); };
	engine["setStrikeout"] = function (value) { api.put_TextPrStrikeout(value); };
	// Text documents: all caps or small caps
	// Presentations have them in the paragraph settings only, as web-apps' advanced settings set
	// them (the paragraph's own settings left as they are); one turns the other off
	function presentationCaps(allCaps, smallCaps) {
		var properties = new Asc.asc_CParagraphProperty();
		properties.Ind = null;
		properties.Spacing = null;
		properties.put_AllCaps(allCaps);
		properties.put_SmallCaps(smallCaps);
		api.paraApply(properties);
	}
	engine["setCaps"] = function (value) {
		if (isPresentation)
			presentationCaps(value, value ? false : undefined);
		else
			api.put_TextPrCaps(value);
	};
	engine["setSmallCaps"] = function (value) {
		if (isPresentation)
			presentationCaps(value ? false : undefined, value);
		else
			api.put_TextPrSmallCaps(value);
	};
	// 0 baseline, 1 subscript, 2 superscript
	engine["setBaseline"] = function (value) { api.put_TextPrBaseline(value); };
	// A color (see ascColor), or "" for automatic
	engine["setTextColor"] = function (hex) {
		if (hex) {
			api.put_TextColor(ascColor(hex));
		} else {
			var auto = new Asc.asc_CColor();
			auto.Auto = true;
			api.put_TextColor(auto);
		}
	};
	// "RRGGBB", or "" for none. SetMarkerFormat also starts the web editor's highlighter mode; it is ended right away
	engine["setHighlight"] = function (hex) {
		if (hex)
			api.SetMarkerFormat(true, true, parseInt(hex.substring(0, 2), 16), parseInt(hex.substring(2, 4), 16), parseInt(hex.substring(4, 6), 16));
		else
			api.SetMarkerFormat(true, false);
		api.SetMarkerFormat(false);
	};
	engine["clearFormatting"] = function () { api.ClearFormating(); };

	// Lists: type 0 bullets, 1 numbers; subtype: bullets 1 dot, 2 circle, 3 square, ...; numbers
	// 1 "1.", 2 "1)", 3 "I.", 4 "A.", 5 "a)", 6 "a.", 7 "i."; -1 removes the list. Text documents
	// apply it in a promise: the state is right only in the next script (see EditorDocument.setList)
	engine["setList"] = function (type, subtype) { api.put_ListType(type, subtype); };

	// List presets (DOCUMENT_LIST_PRESETS, PRESENTATION_LIST_PRESETS) by kind ("bullets",
	// "numbers", documents' "multilevel") and index; previews "list-<kind>" are their pictures.
	// Documents apply them in a promise, as setList.
	var listPresets = isPresentation ? PRESENTATION_LIST_PRESETS : DOCUMENT_LIST_PRESETS;
	engine["setListPreset"] = function (kind, index) {
		var preset = listPresets[kind][index];
		if (isPresentation)
			api.put_ListType(kind === "bullets" ? 0 : 1, preset["subtype"]);
		else
			api.put_ListTypeCustom(JSON.parse(preset));
	};
	// Multilevel lists of documents by their levels' formats and texts: sdkjs moves the levels'
	// indents by the paragraph's own, after which its comparison (asc_IsCurrentNumberingPreset)
	// finds them different
	function isMultilevelPreset(preset) {
		var paragraph = logicDocument.GetCurrentParagraph();
		var numPr = paragraph && paragraph.GetNumPr();
		var num = numPr && numPr.IsValid() ? logicDocument.GetNumbering().GetNum(numPr.NumId) : null;
		if (!num)
			return false;
		var current = AscWord.CNumInfo.FromNum(num, null, logicDocument.GetStyles()).ToJson();
		var levels = JSON.parse(preset)["Lvl"];
		return levels.every(function (level, i) {
			var other = current["Lvl"][i];
			return other && other["numFmt"]["val"] === level["numFmt"]["val"] && other["lvlText"] === level["lvlText"];
		});
	}
	// The presets of the paragraph at the cursor: {kind: index, -1 for none of them}
	engine["getListPresets"] = function () {
		var listType = isPresentation ? AscFormat.fGetListTypeFromBullet((logicDocument.GetCalculatedParaPr() || {}).Bullet) : null;
		var result = {};
		Object.keys(listPresets).forEach(function (kind) {
			result[kind] = -1;
			listPresets[kind].forEach(function (preset, index) {
				var current = isPresentation
					? listType && listType.Type === (kind === "bullets" ? 0 : 1) && listType.SubType === preset["subtype"]
					: kind === "multilevel" ? isMultilevelPreset(preset) : api.asc_IsCurrentNumberingPreset(preset, true);
				if (current && result[kind] < 0)
					result[kind] = index;
			});
		});
		return JSON.stringify(result);
	};
	Object.keys(listPresets).forEach(function (kind, type) {
		previewKinds["list-" + kind] = function () {
			return listPresets[kind].map(function (preset, index) {
				var info = isPresentation ? { "bullet": JSON.parse(preset["bullet"]) } : JSON.parse(preset);
				return {
					id: String(index), name: "", width: LIST_PREVIEW_SIZE, height: LIST_PREVIEW_SIZE,
					draw: function (g) { drawListPreview(api, info, type, g, LIST_PREVIEW_SIZE); }
				};
			});
		};
	});
	// Documents: numbers and multilevel lists in one ("list-numbering"), ids "<kind>-<index>"
	// and the kind as name
	if (!isPresentation) {
		previewKinds["list-numbering"] = function () {
			return ["numbers", "multilevel"].reduce(function (items, kind) {
				return items.concat(previewKinds["list-" + kind]().map(function (item) {
					item.id = kind + "-" + item.id;
					item.name = kind;
					return item;
				}));
			}, []);
		};
	}
	// Documents: numbering the current list from 1 again, or on from the list before it
	engine["restartNumbering"] = function () { api.asc_RestartNumbering(1); };
	engine["continueNumbering"] = function () { api.asc_ContinueNumbering(); };
	engine["indent"] = function (increase) {
		if (increase)
			api.IncreaseIndent();
		else
			api.DecreaseIndent();
	};
	// rule: 0 at least, 1 multiple (value e.g. 1.15), 2 exactly (value in mm)
	engine["setLineSpacing"] = function (rule, value) { api.put_PrLineSpacing(rule, value); };
	// Space before and after paragraphs in mm (-1: automatic)
	engine["setParagraphSpacing"] = function (before, after) {
		api.put_LineSpacingBeforeAfter(0, before);
		api.put_LineSpacingBeforeAfter(1, after);
	};
	// Text documents: the paragraphs' advanced settings, as web-apps sets them: "contextualSpacing"
	// (no space between paragraphs of the same style), "pageBreakBefore", "widowControl"
	// (orphan control), "keepLines", "keepNext", "suppressLineNumbers"; the first line's indent (mm)
	var paragraphOptions = {
		"pageBreakBefore": "put_PageBreakBefore", "widowControl": "put_WidowControl", "keepLines": "put_KeepLines",
		"keepNext": "put_KeepNext"
	};
	// Paragraph properties that change only what is put into them (their constructor turns
	// line numbers' suppression off, which paraApply would apply)
	function paragraphProperties() {
		var properties = new Asc.asc_CParagraphProperty();
		properties.SuppressLineNumbers = undefined;
		return properties;
	}
	engine["setParagraphOption"] = function (name, value) {
		if (name === "contextualSpacing") {
			api.put_AddSpaceBetweenPrg(value);
			return;
		}
		if (name === "suppressLineNumbers") {
			api.asc_SetParagraphSuppressLineNumbers(value);
			return;
		}
		var properties = paragraphProperties();
		properties[paragraphOptions[name]](value);
		api.paraApply(properties);
	};
	engine["setFirstLineIndent"] = function (mm) {
		var properties = paragraphProperties();
		properties.get_Ind().put_FirstLine(mm);
		api.paraApply(properties);
	};
	// The paragraphs' direction: right to left (true) or left to right
	engine["setRtl"] = function (rtl) { api.asc_setRtlTextDirection(rtl); };

	// Text documents: paragraph styles
	engine["getStyles"] = function () {
		if (isPresentation)
			return "[]";
		var styles = logicDocument.Get_Styles().Style, names = [];
		for (var id in styles) {
			var style = styles[id];
			// styletype_Paragraph of word/Editor/Styles.js (not exported)
			if (style && style.Get_Type && style.Get_Type() === 1 && !(style.IsHidden && style.IsHidden()) && style.qFormat !== false)
				names.push(style.Get_Name());
		}
		return JSON.stringify(names);
	};
	engine["setStyle"] = function (name) { api.put_Style(name); };
	// Pictures of the paragraph styles (getStyles' order, ids their names): the name in the
	// style, as the web editor shows them (wider, for longer names), in the language
	// setStyleLabels gave ({name: label})
	var styleLabels = {};
	engine["setStyleLabels"] = function (json) { styleLabels = JSON.parse(json); };
	var STYLE_PREVIEW_WIDTH = 150 * AscCommon.g_dKoef_pix_to_mm;
	var STYLE_PREVIEW_HEIGHT = 40 * AscCommon.g_dKoef_pix_to_mm;
	previewKinds["paragraphStyles"] = function () {
		if (isPresentation)
			return [];
		var styles = logicDocument.Get_Styles();
		var generator = new AscCommonWord.CStylesPainter().previewGenerator;
		generator.api = api;
		generator.STYLE_THUMBNAIL_WIDTH = 150;
		generator.STYLE_THUMBNAIL_HEIGHT = 40;
		return JSON.parse(engine["getStyles"]()).map(function (name) {
			return {
				id: name, name: name, width: STYLE_PREVIEW_WIDTH, height: STYLE_PREVIEW_HEIGHT,
				draw: function (g) {
					var id = styles.GetStyleIdByName(name);
					var style = styles.Get_Pr(id, AscWord.styletype_Paragraph);
					style.Name = name;
					style.Id = id;
					// The flat design's picture (the canvas' white background is the tile's)
					var flat = window["flat_desine"];
					window["flat_desine"] = true;
					g.m_oContext = { fillRect: function () {} };
					try {
						generator.drawStyle(api, g, style, styleLabels[name] || name);
					} finally {
						window["flat_desine"] = flat;
						delete g.m_oContext;
					}
				}
			};
		});
	};

	// Fonts the engine has (from the font index), sorted
	engine["getFonts"] = function () {
		var names = (AscFonts.g_font_infos || []).map(function (info) { return info.Name; });
		names.sort(function (a, b) { return a.localeCompare(b); });
		return JSON.stringify(names);
	};
	// Fonts the document uses (its text, styles and theme)
	engine["getDocumentFonts"] = function () {
		var used = typeof logicDocument.Document_Get_AllFontNames === "function" ? logicDocument.Document_Get_AllFontNames() : {};
		return JSON.stringify(documentFonts(Object.keys(used)));
	};

	// Search: find selects the next or previous match (from the cursor); the state has the
	// number of matches, the current one (0-based, -1 for none) and, after replace all,
	// how many were replaced
	var search = null;
	api.asc_registerCallback("asc_onSetSearchCurrent", function (index, count) {
		if (search) {
			search["current"] = index;
			search["count"] = count;
		}
	});
	api.asc_registerCallback("asc_onReplaceAll", function (overall, replaced) {
		if (search)
			search["replaced"] = replaced;
	});
	function searchSettings(text, matchCase, wholeWords) {
		var settings = new AscCommon.CSearchSettings();
		settings.put_Text(text);
		settings.put_MatchCase(matchCase);
		settings.put_WholeWords(wholeWords);
		return settings;
	}
	engine["find"] = function (text, matchCase, wholeWords, forward) {
		search = { "count": 0, "current": -1, "replaced": -1 };
		search["count"] = api.asc_findText(searchSettings(text, matchCase, wholeWords), forward) || 0;
		if (!search["count"])
			search["current"] = -1;
		state["search"] = search;
	};
	// Replaces the current match and goes to the next one, or replaces all
	engine["replace"] = function (text, replacement, matchCase, wholeWords, all) {
		var settings = searchSettings(text, matchCase, wholeWords);
		if (!search)
			engine["find"](text, matchCase, wholeWords, true);
		search["replaced"] = -1;
		api.asc_replaceText(settings, replacement, all);
		// The matches after replacing
		var searchEngine = logicDocument.SearchEngine;
		search["count"] = all ? 0 : searchEngine.Count;
		search["current"] = all || !searchEngine.Count ? -1 : searchEngine.GetElementIndexById(searchEngine.CurId);
		allPagesChanged();
		state["search"] = search;
	};
	engine["endFind"] = function () {
		api.asc_endFindText();
		search = null;
		state["search"] = null;
	};

	// The hyperlink at the cursor ({url, anchor}) or null
	function linkAtCursor() {
		if (logicDocument.IsSelectionUse && logicDocument.IsSelectionUse())
			return null;
		var elements = api.getSelectedElements() || [];
		for (var i = 0; i < elements.length; i++) {
			if (elements[i].get_ObjectType() !== Asc.c_oAscTypeSelectElement.Hyperlink)
				continue;
			var link = elements[i].get_ObjectValue();
			return {
				"url": link.get_Value() || "",
				"anchor": (link.get_Bookmark && link.get_Bookmark()) || (link.is_TopOfDocument && link.is_TopOfDocument() ? "_top" : "")
			};
		}
		return null;
	}
	// Links within the document (bookmarks, slides) are followed here; web addresses come
	// back in the state as openUrl
	api.asc_registerCallback("asc_onHyperlinkClick", function (url) {
		state["openUrl"] = url;
	});
	engine["followLink"] = function () {
		var link = linkAtCursor();
		if (!link)
			return;
		if (!isPresentation && !link["url"]) {
			// A place in the document: the cursor goes to it
			if (link["anchor"] === "_top")
				logicDocument.MoveCursorToStartOfDocument();
			else
				logicDocument.GoToBookmark(link["anchor"], false);
			logicDocument.Document_UpdateSelectionState();
		} else {
			api.sync_HyperlinkClickCallback(link["url"] + (link["anchor"] && !isPresentation ? "#" + link["anchor"] : ""));
		}
		allPagesChanged();
	};

	// The link to edit: the one at the cursor or in the selection ({url, anchor, text, exists: true}),
	// or what a new one would go on ({text, exists: false}: the selected text, "" for none, null for
	// a picture or shape); null where there can't be one
	engine["getLinkTarget"] = function () {
		var link = selectedElement(Asc.c_oAscTypeSelectElement.Hyperlink);
		if (link)
			return JSON.stringify({ "url": link.get_Value() || "", "anchor": (link.get_Bookmark && link.get_Bookmark()) || "", "text": link.get_Text(), "exists": true });
		var text = api.can_AddHyperlink();
		return JSON.stringify(text === false ? null : { "url": "", "anchor": "", "text": text, "exists": false });
	};
	// text: what the link shows; null keeps it (or for a picture)
	engine["setLink"] = function (url, text) {
		engine["finishComposingText"]();
		var link = selectedElement(Asc.c_oAscTypeSelectElement.Hyperlink);
		if (link) {
			link.put_Value(url);
			link.put_Text(text === link.get_Text() ? null : text);
			if (link.put_Bookmark)
				link.put_Bookmark(null);
			api.change_Hyperlink(link);
		} else {
			link = new Asc.CHyperlinkProperty();
			link.put_Value(url);
			link.put_Text(text);
			api.add_Hyperlink(link);
		}
		allPagesChanged();
	};
	engine["removeLink"] = function () {
		var link = selectedElement(Asc.c_oAscTypeSelectElement.Hyperlink);
		if (link)
			api.remove_Hyperlink(link);
		allPagesChanged();
	};
	// The pages' color, borders and watermark, bookmarks and links to them (pages.js)
	if (!isPresentation) {
		window["eoPages"](engine, api, logicDocument, {
			changed: function () { allPagesChanged(); }, ascColor: ascColor,
			link: function () { return selectedElement(Asc.c_oAscTypeSelectElement.Hyperlink); },
			preloadImage: function (name, width, height) { preloadImage(api, name, width, height); },
			headings: function () {
				var outline = api.asc_ShowDocumentOutline();
				var paragraphs = outline.Elements.map(function (element) { return element.Paragraph; });
				api.asc_HideDocumentOutline();
				return paragraphs;
			}
		});
	}

	// ---------------------------------------------------------------------------------
	// Equations, written in LaTeX or as on a line

	function selectedMath() {
		var info = logicDocument.GetSelectedElementsInfo ? logicDocument.GetSelectedElementsInfo() : null;
		return info && info.GetMath ? info.GetMath() || null : null;
	}
	// sdkjs writes a function (its name, then U+2061) and what follows a script right after what is
	// before them, and reads that back as other names and scripts: "VIcos φ", "i^2dt". With a space
	// between, the same equation comes out.
	function spacedLinear(text) {
		var names = AscMath.functionNames.concat(AscMath.LimitFunctions);
		return text.replace(/([A-Za-z0-9\u0370-\u03FF]+)(?=\u2061)/g, function (run) {
			var name = names.filter(function (name) { return run.endsWith(name); })
				.sort(function (a, b) { return b.length - a.length; })[0];
			return !name || name === run ? run : run.slice(0, -name.length) + " " + name;
		}).replace(/([\^_]\d+)(?=[A-Za-z\u0370-\u03FF])/g, "$1 ")
			// What a sum or an integral is of (see readableEquation)
			.replace(/▒〖([^〖〗]*)〗(?=[A-Za-z0-9\u0370-\u03FF])/g, " $1 ").replace(/▒〖([^〖〗]*)〗/g, " $1").replace(/▒/g, " ");
	}
	// What sdkjs reads otherwise than others do. LaTeX: columns need spaces around &, and \% is a
	// sign. On a line: without ▒ what follows the limits of a sum or an integral isn't its, and an
	// empty box stays in its place.
	function readableEquation(text, linear) {
		if (!linear)
			return text.replace(/\s*&\s*/g, " & ").replace(/\\([%#$])/g, "$1");
		var result = "";
		for (var i = 0; i < text.length;) {
			result += text[i];
			if (!/[∑∏∐∫∬∭∮∯∰⋃⋂⋁⋀]/.test(text[i++]))
				continue;
			var limits = i;
			while (text[i] === "_" || text[i] === "^") {
				++i;
				if (text[i] === "(") {
					var depth = 0;
					do {
						depth += text[i] === "(" ? 1 : text[i] === ")" ? -1 : 0;
						++i;
					} while (i < text.length && depth > 0);
				} else {
					while (i < text.length && /[^\s_^()+\-⋅×=/▒]/.test(text[i]))
						++i;
				}
			}
			result += text.slice(limits, i);
			var operand = /^\s+(?=\S)/.exec(text.slice(i));
			if (operand && i > limits) {
				result += "▒";
				i += operand[0].length;
			}
		}
		return result;
	}
	// The equation at the cursor as LaTeX or as it is typed on a line (linear), or null
	engine["getEquation"] = function (linear) {
		var math = selectedMath();
		if (!math)
			return JSON.stringify(null);
		var text = math.GetTextOfElement(!linear);
		if (typeof text !== "string")
			text = text.GetText();
		return JSON.stringify(linear ? spacedLinear(text) : text);
	};
	// Writes an equation at the cursor, or the one there anew; the cursor goes after it. linear: the
	// text is as it is typed on a line, "x=(a+b)/2" (UnicodeMath), not LaTeX
	engine["setEquation"] = function (text, linear) {
		engine["finishComposingText"]();
		if (logicDocument.Document_Is_SelectionLocked(AscCommon.changestype_Paragraph_Content))
			return;
		logicDocument.StartAction(AscDFH.historydescription_Document_AddMath);
		try {
			var math = selectedMath();
			if (math) {
				logicDocument.RemoveSelection();
				math.Root.Remove_Content(0, math.Root.Content.length);
				math.Root.CurPos = 0;
			} else {
				if (logicDocument.RemoveBeforePaste)
					logicDocument.RemoveBeforePaste();
				logicDocument.RemoveSelection();
				var textPr = logicDocument.GetDirectTextPr();
				logicDocument.AddToParagraph(new AscCommonWord.MathMenu(undefined, textPr ? textPr.Copy() : null));
				math = selectedMath();
			}
			if (math) {
				math.ConvertView(false, linear ? Asc.c_oAscMathInputType.Unicode : Asc.c_oAscMathInputType.LaTeX, readableEquation(text, linear));
				if (math.MoveCursorOutsideElement)
					math.MoveCursorOutsideElement(false);
			}
			logicDocument.Recalculate();
			logicDocument.UpdateSelection();
			logicDocument.UpdateInterface();
		} finally {
			logicDocument.FinalizeAction();
		}
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// Formatting copied from one text to another, upper and lower case

	engine["copyFormat"] = function () { logicDocument.Document_Format_Copy(); };
	engine["pasteFormat"] = function () {
		if (logicDocument.Document_Is_SelectionLocked(isPresentation ? AscCommon.changestype_Drawing_Props : AscCommon.changestype_Paragraph_Content))
			return;
		// The text keeps its language: the format's, often none of its own, would leave it without one
		var data = api.getFormatPainterData();
		if (data && data.TextPr)
			data.TextPr.Lang = undefined;
		logicDocument.StartAction(AscDFH.historydescription_Document_FormatPasteHotKey);
		logicDocument.Document_Format_Paste();
		logicDocument.FinalizeAction();
		allPagesChanged();
	};
	// Asc.c_oAscChangeTextCaseType: 0 sentence, 1 lower, 2 upper, 3 each word, 4 toggle
	engine["changeCase"] = function (type) {
		api.asc_ChangeTextCase(type);
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// Tables: fill and borders of the selected cells (the cell with the cursor)

	// "" for no fill
	engine["setTableCellFill"] = function (hex) {
		var background = new Asc.CBackground();
		background.put_Value(hex ? 0 : 1);
		if (hex)
			background.put_Color(ascColor(hex));
		var properties = new Asc.CTableProp();
		properties.put_CellsBackground(background);
		properties.put_CellSelect(true);
		api.tblApply(properties);
		allPagesChanged();
	};
	// kind: "all", "outer", "inner", "none"; width in points
	engine["setTableBorders"] = function (kind, hex, width) {
		function border(on) {
			var result = new Asc.asc_CTextBorder();
			result.put_Value(on ? 1 : 0);
			result.put_Size(width * 25.4 / 72);
			result.put_Color(ascColor(hex || "000000"));
			return result;
		}
		var borders = new Asc.CBorders();
		if (kind !== "inner")
			["Left", "Top", "Right", "Bottom"].forEach(function (side) { borders["put_" + side](border(kind !== "none")); });
		if (kind !== "outer")
			["InsideH", "InsideV"].forEach(function (side) { borders["put_" + side](border(kind !== "none")); });
		var properties = new Asc.CTableProp();
		properties.put_CellBorders(borders);
		properties.put_CellSelect(true);
		api.tblApply(properties);
		allPagesChanged();
	};

	// The table at the cursor and the selected cells (the cell with the cursor): the width and height
	// are in mm, null when they differ; headerRow: its rows are repeated on each page, null where they
	// can't be (not the first ones); null outside of tables
	engine["getTableLayout"] = function () {
		var properties = selectedElement(Asc.c_oAscTypeSelectElement.Table);
		if (!properties)
			return JSON.stringify(null);
		function number(value) { return typeof value === "number" ? value : null; }
		var look = properties.get_TableLook() || {};
		return JSON.stringify({
			"columnWidth": isPresentation ? null : number(properties.get_ColumnWidth()),
			"rowHeight": number(properties.get_RowHeight()),
			"headerRow": isPresentation || typeof properties.get_RowsInHeader() !== "boolean" ? null : properties.get_RowsInHeader(),
			"canMerge": !!api.CheckBeforeMergeCells(), "canSplit": !!api.CheckBeforeSplitCells(),
			"look": {
				"FirstRow": !!look.FirstRow, "LastRow": !!look.LastRow, "BandHor": !!look.BandHor,
				"FirstCol": !!look.FirstCol, "LastCol": !!look.LastCol, "BandVer": !!look.BandVer
			}
		});
	};
	function applyTable(change) {
		var properties = new Asc.CTableProp();
		change(properties);
		api.tblApply(properties);
		allPagesChanged();
	}
	engine["setTableColumnWidth"] = function (mm) { applyTable(function (properties) { properties.put_ColumnWidth(mm); }); };
	engine["setTableRowHeight"] = function (mm) { applyTable(function (properties) { properties.put_RowHeight(mm); }); };
	engine["setTableHeaderRow"] = function (on) { applyTable(function (properties) { properties.put_RowsInHeader(on); }); };
	// Which parts of the table its style formats apart: a name of getTableLayout's look
	engine["setTableLook"] = function (part, on) {
		var current = selectedElement(Asc.c_oAscTypeSelectElement.Table);
		if (!current)
			return;
		var old = current.get_TableLook();
		var look = new AscCommon.CTableLook(old.FirstCol, old.FirstRow, old.LastCol, old.LastRow, old.BandHor, old.BandVer);
		look[part] = on;
		applyTable(function (properties) { properties.put_TableLook(look); });
	};
	engine["splitTableCells"] = function (cols, rows) {
		if (api.CheckBeforeSplitCells())
			api.SplitCell(cols, rows);
		allPagesChanged();
	};
	// The selected cells (all of the table's, with none selected) as wide or as high as each other
	engine["distributeTableCells"] = function (columns) {
		api.asc_DistributeTableCells(columns);
		allPagesChanged();
	};

	// Documents: where the borders of the table at the cursor are on its page, to move them by hand:
	// {page, columns: the places (mm) of those of the cursor's row, rows: of those on this page}.
	// null outside of a table, and in one within a drawing.
	var rulerTable = null;
	drawingDocument.Set_RulerState_Table = function (markup, transform) { rulerTable = transform ? null : markup; };
	["Paragraph", "HdrFtr", "Columns"].forEach(function (kind) {
		drawingDocument["Set_RulerState_" + kind] = function () {};
	});
	function tableAtCursor() {
		rulerTable = null;
		if (!isPresentation && selectedElement(Asc.c_oAscTypeSelectElement.Table))
			logicDocument.Document_UpdateRulersState();
		return rulerTable;
	}
	function tableBorders() {
		var markup = tableAtCursor();
		if (!markup || !markup.Cols.length || !markup.Rows.length)
			return null;
		var columns = [markup.X], rows = markup.Rows.map(function (row) { return row.Y; });
		markup.Cols.forEach(function (width) { columns.push(columns[columns.length - 1] + width); });
		var last = markup.Rows[markup.Rows.length - 1];
		rows.push(last.Y + last.H);
		return { "page": markup.Table.GetAbsolutePage(markup.Internal.PageNum), "columns": columns, "rows": rows };
	}
	// Moves a border of tableBorders' columns or rows by mm. A column's border between two takes from
	// one what it gives to the other; the last one makes the table wider. A row's makes the row above
	// it higher.
	engine["moveTableBorder"] = function (isColumn, index, mm) {
		var markup = tableAtCursor();
		if (!markup || logicDocument.Document_Is_SelectionLocked(AscCommon.changestype_Table_Properties))
			return;
		var table = markup.Table;
		logicDocument.StartAction(isColumn ? AscDFH.historydescription_Document_SetTableMarkup_Hor : AscDFH.historydescription_Document_SetTableMarkup_Ver);
		try {
			if (isColumn) {
				var least = 2;
				if (index > 0)
					mm = Math.max(mm, least - markup.Cols[index - 1]);
				var between = index > 0 && index < markup.Cols.length;
				if (between)
					mm = Math.min(mm, markup.Cols[index] - least);
				var moved = markup.CreateDublicate();
				if (index > 0)
					moved.Cols[index - 1] += mm;
				else
					moved.X += mm;
				table.Update_TableMarkupFromRuler(moved, true, index);
				if (between) {
					moved = markup.CreateDublicate();
					moved.Cols[index] -= mm;
					table.Update_TableMarkupFromRuler(moved, true, index + 1);
				}
			} else if (index > 0) {
				var higher = markup.CreateDublicate();
				higher.Rows[index - 1].H = Math.max(1, higher.Rows[index - 1].H + mm);
				table.Update_TableMarkupFromRuler(higher, false, index);
			}
			logicDocument.Recalculate();
			logicDocument.UpdateSelection();
			logicDocument.UpdateInterface();
		} finally {
			logicDocument.FinalizeAction();
		}
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// The place and size of the selected pictures and shapes

	// {wrap (documents: Asc.c_oAscWrapStyle2, -1 for several; null on slides), width, height, angle (degrees)} or null
	engine["getDrawingLayout"] = function () {
		var selected = editor.selectedDrawings();
		if (!selected.length)
			return JSON.stringify(null);
		var drawing = selected[0].drawing;
		var properties = selectedElement(Asc.c_oAscTypeSelectElement.Image);
		var wrap = !isPresentation && properties ? properties.get_WrappingStyle() : undefined;
		return JSON.stringify({
			"wrap": isPresentation ? null : wrap === undefined || wrap === null ? -1 : wrap, "width": drawing.extX, "height": drawing.extY,
			"angle": Math.round((drawing.rot || 0) * 180 / Math.PI)
		});
	};
	function applyDrawingLayout(change) {
		var properties = new Asc.asc_CImgProperty();
		change(properties);
		if (isPresentation)
			logicDocument.Slides[logicDocument.CurPage].graphicObjects.setGraphicObjectProps(properties);
		else
			api.ImgApply(properties);
		allPagesChanged();
	}
	engine["setDrawingWrap"] = function (wrap) {
		applyDrawingLayout(function (properties) { properties.put_WrappingStyle(wrap); });
	};
	engine["setDrawingSize"] = function (width, height) {
		applyDrawingLayout(function (properties) {
			properties.put_Width(width);
			properties.put_Height(height);
		});
	};
	engine["rotateDrawing"] = function (degrees) {
		applyDrawingLayout(function (properties) { properties.asc_putRotAdd(degrees * Math.PI / 180); });
	};
	engine["flipDrawing"] = function (horizontal) {
		applyDrawingLayout(function (properties) {
			if (horizontal)
				properties.asc_putFlipHInvert(true);
			else
				properties.asc_putFlipVInvert(true);
		});
	};

	// A numbered caption under (or above) the selected picture or table, as "Figure 1. text"
	engine["addCaption"] = function (label, text, above) {
		var properties = new Asc.CAscCaptionProperties();
		properties.put_Label(label);
		properties.put_Before(above);
		properties.put_ExcludeLabel(false);
		properties.put_Format(Asc.c_oAscNumberingFormat.Decimal);
		properties.put_IncludeChapterNumber(false);
		properties.put_Additional(text ? ". " + text : "");
		api.asc_AddObjectCaption(properties);
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// Documents: what the paragraph styles are like, for the whole document

	// {font, size, bold, italic, underline, color, align, lineRule, line, before, after}, with what the
	// style takes from the ones it is based on
	engine["getStyleFormat"] = function (name) {
		var styles = logicDocument.Get_Styles(), id = styles.GetStyleIdByName(name);
		if (id === null || id === undefined)
			return JSON.stringify(null);
		var format = styles.Get_Pr(id, AscWord.styletype_Paragraph), textPr = format.TextPr, paraPr = format.ParaPr;
		var theme = logicDocument.GetTheme(), color = textPr.Color;
		if (textPr.Unifill && textPr.Unifill.fill && textPr.Unifill.fill.color) {
			textPr.Unifill.check(theme, logicDocument.Get_ColorMap());
			color = textPr.Unifill.fill.color.RGBA;
		}
		return JSON.stringify({
			"font": themeFontName(theme, textPr.RFonts && textPr.RFonts.Ascii ? textPr.RFonts.Ascii.Name : textPr.FontFamily ? textPr.FontFamily.Name : ""),
			"size": textPr.FontSize || 0, "bold": !!textPr.Bold, "italic": !!textPr.Italic, "underline": !!textPr.Underline,
			"color": hexOf(color), "align": paraPr.Jc === undefined ? 1 : paraPr.Jc,
			"lineRule": paraPr.Spacing.LineRule, "line": paraPr.Spacing.Line,
			"before": paraPr.Spacing.Before, "after": paraPr.Spacing.After
		});
	};
	// Changes the style, and with it all paragraphs that have it; changes has getStyleFormat's names,
	// those left out stay
	engine["setStyleFormat"] = function (name, changes) {
		engine["finishComposingText"]();
		var styles = logicDocument.Get_Styles(), id = styles.GetStyleIdByName(name);
		if (id === null || id === undefined || logicDocument.Document_Is_SelectionLocked(AscCommon.changestype_Document_Styles))
			return;
		if (changes["font"] !== undefined)
			AscCommon.g_font_loader.LoadFont(AscFonts.g_fontApplication.GetFontInfo(changes["font"]));
		function changeText(textPr) {
			if (changes["font"] !== undefined) {
				textPr.RFonts = new AscCommonWord.CTextPr().RFonts;
				textPr.RFonts.SetAll(changes["font"], -1);
				textPr.FontFamily = { Name: changes["font"], Index: -1 };
			}
			if (changes["size"] !== undefined)
				textPr.FontSize = textPr.FontSizeCS = changes["size"];
			if (changes["bold"] !== undefined)
				textPr.Bold = textPr.BoldCS = changes["bold"];
			if (changes["italic"] !== undefined)
				textPr.Italic = textPr.ItalicCS = changes["italic"];
			if (changes["underline"] !== undefined)
				textPr.Underline = changes["underline"];
			if (changes["color"] !== undefined) {
				// "" for the automatic one, "theme:N" (see ascColor) to follow the document's colors
				var value = parseInt(changes["color"] || "0", 16), theme = /^theme:/.test(changes["color"]);
				textPr.Color = theme ? undefined : new AscCommonWord.CDocumentColor(value >> 16 & 255, value >> 8 & 255, value & 255, !changes["color"]);
				textPr.Unifill = theme ? AscFormat.CreateUnifillFromAscColor(ascColor(changes["color"]), 1) : undefined;
			}
			return textPr;
		}
		logicDocument.StartAction(AscDFH.historydescription_Document_AddNewStyle);
		try {
			var style = styles.Get(id);
			style.Set_TextPr(changeText(style.TextPr.Copy()));
			// The same on a part of a paragraph's text
			var linked = style.Get_Link() ? styles.Get(style.Get_Link()) : null;
			if (linked && linked.TextPr)
				linked.Set_TextPr(changeText(linked.TextPr.Copy()));
			var paraPr = style.ParaPr.Copy();
			if (changes["align"] !== undefined)
				paraPr.Jc = changes["align"];
			if (changes["line"] !== undefined) {
				paraPr.Spacing.LineRule = changes["lineRule"];
				paraPr.Spacing.Line = changes["line"];
			}
			if (changes["before"] !== undefined) {
				paraPr.Spacing.Before = changes["before"];
				paraPr.Spacing.BeforeAutoSpacing = false;
			}
			if (changes["after"] !== undefined) {
				paraPr.Spacing.After = changes["after"];
				paraPr.Spacing.AfterAutoSpacing = false;
			}
			style.Set_ParaPr(paraPr, true);
			style.GetRelatedParagraphs().forEach(function (paragraph) { paragraph.RecalcCompiledPr(); });
			logicDocument.Recalculate();
			logicDocument.UpdateInterface();
		} finally {
			logicDocument.FinalizeAction();
		}
		allPagesChanged();
	};
	// A style (a new one, or one there is) with the format of the text at the cursor
	engine["styleFromSelection"] = function (name) {
		engine["finishComposingText"]();
		var style = api.asc_GetStyleFromFormatting();
		style.put_Name(name);
		api.asc_AddNewStyle(style);
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// Documents: the ruler of the page with the cursor, in mm from its left (top) edge

	// {page, width, height, the margins' places left, right, top, bottom, the paragraph's indents (from
	// the margins; first: from its left indent) indentLeft, indentRight, first, tabs: [{at (from the
	// left margin), type (Asc.c_oAscTabType)}], everyTab}
	engine["getRuler"] = function () {
		if (isPresentation)
			return JSON.stringify(null);
		var section = api.asc_GetSectionProps(), paraPr = logicDocument.GetCalculatedParaPr(), page = logicDocument.CurPage;
		var paragraph = logicDocument.GetCurrentParagraph();
		if (paragraph)
			page = paragraph.GetAbsolutePage(paragraph.CurPos.PagesPos);
		var left = section.get_LeftMargin(), right = section.get_W() - section.get_RightMargin();
		// In a cell, a column or a text box, its own sides
		var place = paragraph && paragraph.Pages[paragraph.CurPos.PagesPos];
		if (place) {
			left = place.X;
			right = place.XLimit;
		}
		var indents = paraPr && paraPr.Ind ? paraPr.Ind : {};
		return JSON.stringify({
			"page": page, "width": section.get_W(), "height": section.get_H(),
			"left": left, "right": right, "top": section.get_TopMargin(), "bottom": section.get_H() - section.get_BottomMargin(),
			"pageLeft": section.get_LeftMargin(), "pageRight": section.get_W() - section.get_RightMargin(),
			"indentLeft": indents.Left || 0, "indentRight": indents.Right || 0, "first": indents.FirstLine || 0,
			"tabs": (paraPr && paraPr.Tabs ? paraPr.Tabs.Tabs : []).map(function (tab) { return { "at": tab.Pos, "type": tab.Value }; }),
			"everyTab": AscCommonWord.Default_Tab_Stop
		});
	};
	// The indents of the selected paragraphs (as getRuler's)
	engine["setIndents"] = function (left, right, first) {
		var properties = paragraphProperties(), indents = properties.get_Ind();
		indents.put_Left(left);
		indents.put_Right(right);
		indents.put_FirstLine(first);
		api.paraApply(properties);
		allPagesChanged();
	};
	// Their tabs, instead of the ones they have
	engine["setTabs"] = function (tabs) {
		var properties = paragraphProperties(), all = new Asc.asc_CParagraphTabs();
		tabs.forEach(function (tab) { all.asc_addTab(new Asc.asc_CParagraphTab(tab["at"], tab["type"])); });
		properties.asc_putTabs(all);
		api.paraApply(properties);
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// Document structure (documents): tables, breaks, headers and footers, page setup,
	// notes, table of contents, outline, statistics, track changes

	function selectedElement(type) {
		var elements = api.getSelectedElements() || [];
		for (var i = 0; i < elements.length; i++) {
			if (elements[i].get_ObjectType() === type)
				return elements[i].get_ObjectValue();
		}
		return null;
	}

	// styleId: a table style's id (previews("tableStyles")), or the default style
	engine["insertTable"] = function (cols, rows, styleId) {
		if (isPresentation)
			api.put_Table(cols, rows, undefined, styleId || undefined);
		else
			api.put_Table(cols, rows, styleId || undefined);
	};
	engine["setTableStyle"] = function (styleId) {
		var properties = new Asc.CTableProp();
		properties.put_TableStyle(styleId);
		api.tblApply(properties);
	};
	// Pictures of the table styles, a table of 5 x 5 cells as the web editor shows them
	previewKinds["tableStyles"] = function () {
		var generator = new AscCommon.CTableStylesPreviewGenerator(logicDocument);
		generator.TableLook = logicDocument.GetDrawingDocument().GetTableLook(true);
		return logicDocument.GetAllTableStyles().map(function (style) {
			return {
				id: style.GetId(), name: style.GetName(), width: 297, height: 210,
				draw: onDocumentPages(function (g) { generator.DrawTable(g, generator.GetTable(style)); })
			};
		});
	};
	var tableActions = {
		"rowAbove": function () { api.addRowAbove(1); },
		"rowBelow": function () { api.addRowBelow(1); },
		"columnLeft": function () { api.addColumnLeft(1); },
		"columnRight": function () { api.addColumnRight(1); },
		"deleteRow": function () { api.remRow(); },
		"deleteColumn": function () { api.remColumn(); },
		"deleteTable": function () { api.remTable(); },
		"merge": function () { if (api.CheckBeforeMergeCells()) api.MergeCells(); },
		"split": function () { if (api.CheckBeforeSplitCells()) api.SplitCell(2, 1); },
		"select": function () { api.selectTable(); }
	};
	engine["tableAction"] = function (name) {
		tableActions[name]();
		if (/^(row|column)/.test(name))
			goToNewCells();
	};
	// sdkjs selects the cells it puts, where typing does nothing: the cursor goes to the first one
	function goToNewCells() {
		var table = logicDocument.GetCurrentTable && logicDocument.GetCurrentTable();
		var cells = table && table.IsCellSelection() ? table.GetSelectionArray() : null;
		var row = cells && cells.length ? table.GetRow(cells[0].Row) : null;
		var cell = row && row.GetCell(cells[0].Cell);
		if (!cell)
			return;
		logicDocument.RemoveSelection();
		cell.Content.MoveCursorToStartPos(false);
		cell.Content.SetThisElementCurrent(false);
		logicDocument.UpdateSelection();
		logicDocument.UpdateInterface();
	}

	// Asc.c_oAscSectionBreakType: 0 next page, 3 continuous
	engine["insertBreak"] = function (kind) {
		if (kind === "page") {
			api.put_AddPageBreak();
		} else if (kind === "column") {
			api.put_AddColumnBreak();
		} else if (kind === "sectionNextPage") {
			api.add_SectionBreak(0);
		} else if (kind === "sectionContinuous") {
			api.add_SectionBreak(3);
		} else if (kind === "line") {
			// As put_AddPageBreak; there is no API call for it
			if (logicDocument.IsSelectionLocked(AscCommon.changestype_Paragraph_Content))
				return;
			logicDocument.StartAction(AscDFH.historydescription_Document_AddPageBreak);
			logicDocument.AddToParagraph(new AscWord.CRunBreak(AscWord.break_Line));
			logicDocument.FinalizeAction();
		}
	};

	// Headers and footers: a double tap in their area edits them, as does this for the page
	engine["editHeaderFooter"] = function (page, footer) {
		if (footer)
			api.GoToFooter(page);
		else
			api.GoToHeader(page);
		allPagesChanged();
	};
	engine["endHeaderFooter"] = function () {
		api.asc_CancelHdrFtrEditing();
		allPagesChanged();
	};
	engine["setHeaderFooterOption"] = function (name, value) {
		if (name === "differentFirst")
			api.HeadersAndFooters_DifferentFirstPage(value);
		else if (name === "differentOddEven")
			api.HeadersAndFooters_DifferentOddandEvenPage(value);
		allPagesChanged();
	};
	// where: 1 header, 2 footer, -1 at the cursor; align: 0 right, 1 left, 2 center
	engine["insertPageNumber"] = function (where, align) {
		api.put_PageNum(where, align);
		allPagesChanged();
	};

	// Page setup of the current section, in mm
	engine["getPageSetup"] = function () {
		var section = api.asc_GetSectionProps();
		var columns = api.asc_GetColumnsProps();
		return JSON.stringify({
			"width": section.get_W(), "height": section.get_H(),
			"landscape": section.get_Orientation() === 1,
			"left": section.get_LeftMargin(), "top": section.get_TopMargin(),
			"right": section.get_RightMargin(), "bottom": section.get_BottomMargin(),
			"columns": columns ? columns.get_Num() : 1
		});
	};
	// The size as portrait (width < height), in the current orientation
	engine["setPageSetup"] = function (setup) {
		if (setup["landscape"] !== undefined && setup["landscape"] !== (api.asc_GetSectionProps().get_Orientation() === 1))
			api.change_PageOrient(!setup["landscape"]);
		var section = api.asc_GetSectionProps();
		if (setup["width"] !== undefined) {
			var isLandscape = section.get_Orientation() === 1;
			var shorter = Math.min(setup["width"], setup["height"]);
			var longer = Math.max(setup["width"], setup["height"]);
			section.put_W(isLandscape ? longer : shorter);
			section.put_H(isLandscape ? shorter : longer);
		}
		if (setup["left"] !== undefined) {
			section.put_LeftMargin(setup["left"]);
			section.put_TopMargin(setup["top"]);
			section.put_RightMargin(setup["right"]);
			section.put_BottomMargin(setup["bottom"]);
		}
		api.asc_SetSectionProps(section);
		if (setup["columns"] !== undefined) {
			var columns = api.asc_GetColumnsProps();
			columns.put_Num(setup["columns"]);
			columns.put_EqualWidth(true);
			api.asc_SetColumnsProps(columns);
		}
		allPagesChanged();
	};

	colorSchemeCommands(engine, api, allPagesChanged);
	// Presentations: the slides' size in mm
	engine["getSlideSize"] = function () {
		return JSON.stringify({ "width": api.get_PresentationWidth() / 36000, "height": api.get_PresentationHeight() / 36000 });
	};
	// 16:9 or 4:3, the height kept, as web-apps changes it
	engine["setSlideSize"] = function (wide) {
		var height = api.get_PresentationHeight();
		api.changeSlideSize(height * (wide ? 16 / 9 : 4 / 3), height, wide ? Asc.c_oAscSlideSZType.SzCustom : Asc.c_oAscSlideSZType.SzScreen4x3);
		allPagesChanged();
	};

	engine["addFootnote"] = function () { api.asc_AddFootnote(); };
	engine["addEndnote"] = function () { api.asc_AddEndnote(); };

	// Text documents: the paragraphs' background color (see ascColor), "" for none
	engine["setParagraphShading"] = function (hex) {
		if (hex)
			api.put_ParagraphShade(true, ascColor(hex));
		else
			api.put_ParagraphShade(false);
	};

	// Footnotes' or endnotes' settings, as web-apps' note settings set them (for the whole
	// document): {pos, format, start, restart} by these names (the values only text documents have)
	function noteValues() {
		return {
			pos: { "pageBottom": Asc.c_oAscFootnotePos.PageBottom, "beneathText": Asc.c_oAscFootnotePos.BeneathText,
				"sectEnd": Asc.c_oAscEndnotePos.SectEnd, "docEnd": Asc.c_oAscEndnotePos.DocEnd },
			format: { "decimal": Asc.c_oAscNumberingFormat.Decimal, "lowerLetter": Asc.c_oAscNumberingFormat.LowerLetter,
				"upperLetter": Asc.c_oAscNumberingFormat.UpperLetter, "lowerRoman": Asc.c_oAscNumberingFormat.LowerRoman,
				"upperRoman": Asc.c_oAscNumberingFormat.UpperRoman },
			restart: { "continuous": Asc.c_oAscFootnoteRestart.Continuous, "eachSect": Asc.c_oAscFootnoteRestart.EachSect,
				"eachPage": Asc.c_oAscFootnoteRestart.EachPage }
		};
	}
	// The name of a value; footnotes' and endnotes' positions share values: theirs only
	function nameOf(names, value, positions) {
		var keys = Object.keys(names).filter(function (key) { return !positions || positions.indexOf(key) >= 0; });
		return keys.filter(function (key) { return names[key] === value; })[0] || keys[0];
	}
	engine["getNoteSettings"] = function (endnote) {
		var values = noteValues();
		var props = endnote ? api.asc_GetEndnoteProps() : api.asc_GetFootnoteProps();
		return JSON.stringify({
			"pos": nameOf(values.pos, props.get_Pos(), endnote ? ["sectEnd", "docEnd"] : ["pageBottom", "beneathText"]),
			"format": nameOf(values.format, props.get_NumFormat()),
			"start": props.get_NumStart(),
			"restart": nameOf(values.restart, props.get_NumRestart())
		});
	};
	engine["setNoteSettings"] = function (endnote, settings) {
		var values = noteValues();
		var props = new Asc.CAscFootnotePr();
		props.put_Pos(values.pos[settings["pos"]]);
		props.put_NumFormat(values.format[settings["format"]]);
		props.put_NumStart(settings["start"]);
		props.put_NumRestart(values.restart[settings["restart"]]);
		if (endnote)
			api.asc_SetEndnoteProps(props, true);
		else
			api.asc_SetFootnoteProps(props, true);
	};
	// All footnotes to endnotes ("toEndnotes"), endnotes to footnotes ("toFootnotes") or both ("swap")
	engine["convertNotes"] = function (how) {
		api.asc_ConvertFootnoteType(false, how !== "toFootnotes", how !== "toEndnotes");
	};
	engine["removeNotes"] = function (footnotes, endnotes) { api.asc_RemoveAllFootnotes(footnotes, endnotes); };
	// From a note back to its reference in the text
	engine["endNoteEditing"] = function () {
		var endnote = api.asc_IsCursorInEndnote();
		var note = endnote ? logicDocument.Endnotes.GetCurEndnote() : logicDocument.Footnotes.GetCurFootnote();
		var ref = note && note.GetRef();
		if (endnote)
			logicDocument.EndEndnotesEditing();
		else
			logicDocument.EndFootnotesEditing();
		// sdkjs leaves the cursor at the document's start
		var run = ref && ref.GetRun();
		if (run && run.IsUseInDocument()) {
			run.State.ContentPos = run.Content.indexOf(ref) + 1;
			run.Make_ThisElementCurrent(true);
		}
		allPagesChanged();
	};

	engine["addTableOfContents"] = function () { api.asc_AddTableOfContents(null); };
	// The one at the cursor, else the document's first
	engine["updateTableOfContents"] = function () {
		api.asc_UpdateTableOfContents(false, logicDocument.GetTableOfContents(true) || undefined);
	};

	// Headings: [{text, level}]
	// Where a paragraph starts: its page and the millimeters from the page's top; not on a page
	// yet (laid out later), its page is -1
	function placeOf(paragraph) {
		if (!paragraph || !paragraph.IsRecalculated())
			return { "page": -1, "y": 0 };
		return { "page": paragraph.GetAbsolutePage(0), "y": paragraph.GetPageBounds(0).Top };
	}
	engine["getOutline"] = function () {
		var outline = api.asc_ShowDocumentOutline();
		var result = [];
		for (var i = 0; i < outline.get_ElementsCount(); i++) {
			if (i === 0 && outline.isFirstItemNotHeader())
				continue;
			var text = (outline.get_Text(i) || "").trim();
			if (text)
				result.push(Object.assign({ "index": i, "text": text, "level": outline.get_Level(i) }, placeOf(outline.Elements[i].Paragraph)));
		}
		api.asc_HideDocumentOutline();
		return JSON.stringify(result);
	};
	engine["gotoOutline"] = function (index) {
		var outline = api.asc_ShowDocumentOutline();
		outline.goto(index);
		api.asc_HideDocumentOutline();
	};

	// Counted now (sdkjs counts in timer steps; this is the document builder's way)
	engine["getStatistics"] = function () {
		var statistics = logicDocument.Statistics;
		statistics.StartPos = 0;
		statistics.CurPage = 0;
		statistics.Pages = 0;
		statistics.Words = 0;
		statistics.Paragraphs = 0;
		statistics.SymbolsWOSpaces = 0;
		statistics.SymbolsWhSpaces = 0;
		statistics.Update_Pages(logicDocument.Pages.length);
		for (var page = 0; page < logicDocument.Pages.length; page++)
			logicDocument.DrawingObjects.documentStatistics(page, statistics);
		logicDocument.Content.forEach(function (element) { element.CollectDocumentStatistics(statistics); });
		return JSON.stringify({
			// Not the screen's pages of mobile view
			"pages": mobileView ? -1 : statistics.Pages, "words": statistics.Words, "paragraphs": statistics.Paragraphs,
			"symbols": statistics.SymbolsWOSpaces, "symbolsWithSpaces": statistics.SymbolsWhSpaces
		});
	};

	// Track changes; the change at the cursor (selected by next/previous) is in the state
	var revisions = [];
	api.asc_registerCallback("asc_onShowRevisionsChange", function (changes) {
		revisions = changes || [];
	});
	engine["setTrackChanges"] = function (value) { api.asc_SetTrackRevisions(value); };
	engine["reviewAction"] = function (name) {
		if (name === "next")
			api.asc_GetNextRevisionsChange();
		else if (name === "previous")
			api.asc_GetPrevRevisionsChange();
		else if (name === "accept")
			api.asc_AcceptChangesBySelection(true);
		else if (name === "reject")
			api.asc_RejectChangesBySelection(true);
		else if (name === "acceptAll")
			api.asc_AcceptAllChanges();
		else if (name === "rejectAll")
			api.asc_RejectAllChanges();
		allPagesChanged();
	};
	// Asc.c_oAscDisplayModeInReview: 0 markup, 1 final, 2 original
	engine["setReviewMode"] = function (mode) {
		api.asc_SetDisplayModeInReview(mode);
		allPagesChanged();
	};

	// ---------------------------------------------------------------------------------
	// Forms (content controls of docxf, oform and PDF forms)

	// Filling: only form fields take input; role: only that role's fields ("" for all)
	engine["setFillMode"] = function (fill, role) {
		if (!fill) {
			api.asc_setRestriction(Asc.c_oAscRestrictionType.None);
			return;
		}
		// Without a role, the form's first (usually "Anyone"): fields of other roles can't be filled
		var settings = new AscCommon.CRestrictionSettings();
		var roles = JSON.parse(engine["getFormRoles"]());
		var name = role || (roles.length ? roles[0]["name"] : "");
		if (name)
			settings.put_OFormRole(name);
		api.asc_setRestriction(Asc.c_oAscRestrictionType.OnlyForms, settings);
		allPagesChanged();
	};

	// Asc.c_oAscContentControlSpecificType as names
	function formType(form) {
		if (form.IsCheckBox && form.IsCheckBox())
			return form.IsRadioButton && form.IsRadioButton() ? "radio" : "checkBox";
		if (form.IsComboBox && form.IsComboBox())
			return "comboBox";
		if (form.IsDropDownList && form.IsDropDownList())
			return "dropDownList";
		if (form.IsPictureForm && form.IsPictureForm())
			return form.IsSignatureForm && form.IsSignatureForm() ? "signature" : "picture";
		if (form.IsDatePicker && form.IsDatePicker())
			return "date";
		if (form.IsComplexForm && form.IsComplexForm())
			return "complex";
		return "text";
	}

	function formJson(form) {
		var type = formType(form);
		var bounds = form.GetBoundingRect ? form.GetBoundingRect() : null;
		var result = {
			"id": form.GetId(), "key": form.GetFormKey ? form.GetFormKey() || "" : "", "type": type,
			"placeholder": form.GetPlaceholderText ? form.GetPlaceholderText() || "" : "",
			"required": !!(form.IsFormRequired && form.IsFormRequired()),
			"empty": !!(form.IsPlaceHolder && form.IsPlaceHolder()),
			"text": form.IsPlaceHolder && form.IsPlaceHolder() ? "" : (form.GetInnerText ? form.GetInnerText() || "" : ""),
			"role": form.GetFormRole ? form.GetFormRole() || "" : "",
			"help": form.GetFormPr && form.GetFormPr() && form.GetFormPr().GetHelpText ? form.GetFormPr().GetHelpText() || "" : "",
			"page": bounds && !bounds.Invalid ? bounds.Page : -1,
			"x": bounds ? bounds.X : 0, "y": bounds ? bounds.Y : 0, "width": bounds ? bounds.W : 0, "height": bounds ? bounds.H : 0
		};
		if (type === "checkBox" || type === "radio") {
			result["checked"] = !!form.IsCheckBoxChecked();
			result["group"] = form.GetCheckBoxPr && form.GetCheckBoxPr().GetGroupKey ? form.GetCheckBoxPr().GetGroupKey() || "" : "";
		}
		if (type === "comboBox" || type === "dropDownList") {
			var list = type === "comboBox" ? form.GetComboBoxPr() : form.GetDropDownListPr();
			var items = [];
			for (var i = 0; list && i < list.GetItemsCount(); i++)
				items.push({ "text": list.GetItemDisplayText(i) || "", "value": list.GetItemValue(i) || "" });
			result["items"] = items;
		}
		if (type === "date") {
			var date = form.GetDatePickerPr();
			result["dateFormat"] = date && date.GetDateFormat ? date.GetDateFormat() || "" : "";
		}
		return result;
	}

	// All fields in document order
	engine["getForms"] = function () {
		var forms = logicDocument.GetFormsManager ? logicDocument.GetFormsManager().GetAllForms() : [];
		return JSON.stringify(forms.map(formJson));
	};

	// Text, checked (true/false), a list item's value, a date (ISO) or a picture (its name in the images directory)
	engine["setFormValue"] = function (id, type, value) {
		engine["finishComposingText"]();
		if (type === "text" || type === "complex") {
			// From inside the field: filling allows changes only there
			var control = AscCommon.g_oTableId.Get_ById(id);
			if (control) {
				logicDocument.RemoveSelection();
				control.MoveCursorToContentControl(true);
			}
			if (value)
				api.asc_SetContentControlText(value, id);
			else
				api.asc_ClearContentControl(id);
		} else if (type === "checkBox" || type === "radio") {
			api.asc_SetContentControlCheckBoxChecked(!!value, id);
		} else if (type === "comboBox" || type === "dropDownList") {
			api.asc_SelectContentControlListItem(value, id);
		} else if (type === "date") {
			var date = new AscCommon.CSdtDatePickerPr();
			date.put_FullDate(value);
			api.asc_SetContentControlDatePickerDate(date, id);
		} else if (type === "picture" || type === "signature") {
			preloadImage(api, value["name"], value["width"], value["height"]);
			api.asc_SetFormValue(value["name"], id);
		}
		allPagesChanged();
	};

	// next, previous, nextRequired, clear (all fields)
	engine["formAction"] = function (name) {
		engine["finishComposingText"]();
		if (name === "next" || name === "previous")
			api.asc_MoveToFillingForm(name === "next", false, false);
		else if (name === "nextRequired")
			api.asc_MoveToFillingForm(true, true, true);
		else if (name === "clear")
			api.asc_ClearAllSpecialForms();
		allPagesChanged();
	};

	// Roles of an oform: [{name, color "RRGGBB", fieldCount}]
	engine["getFormRoles"] = function () {
		var form = api.asc_GetOForm ? api.asc_GetOForm() : null;
		var roles = form ? form.asc_getAllRoles() : [];
		return JSON.stringify(roles.map(function (role) {
			var settings = role.asc_getSettings();
			var color = settings.getAscColor();
			return {
				"name": settings.getName() || "",
				"color": color ? [color.asc_getR(), color.asc_getG(), color.asc_getB()].map(function (v) { return ("0" + v.toString(16)).slice(-2); }).join("") : "",
				"fieldCount": settings.getFieldCount ? settings.getFieldCount() : 0
			};
		}));
	};

	// The form at the cursor and whether required ones are filled
	function formState() {
		var id = api.asc_GetCurrentContentControl ? api.asc_GetCurrentContentControl() : null;
		var control = id ? AscCommon.g_oTableId.Get_ById(id) : null;
		var hasForms = logicDocument.GetFormsManager && logicDocument.GetFormsManager().GetAllForms().length > 0;
		if (!hasForms)
			return null;
		return {
			"current": control && control.IsForm && control.IsForm() ? formJson(control) : null,
			"filling": !!(api.isRestrictionForms && api.isRestrictionForms()),
			"allRequiredFilled": !!api.asc_IsAllRequiredFormsFilled()
		};
	}

	function structureState() {
		var header = selectedElement(Asc.c_oAscTypeSelectElement.Header);
		var change = revisions[0];
		return {
			"inTable": !!selectedElement(Asc.c_oAscTypeSelectElement.Table),
			"inHeaderFooter": !!header,
			"differentFirst": !!(header && header.get_DifferentFirst && header.get_DifferentFirst()),
			"differentOddEven": !!(header && header.get_DifferentEvenOdd && header.get_DifferentEvenOdd()),
			"inNote": !!(api.asc_IsCursorInFootnote() || api.asc_IsCursorInEndnote()),
			"inContents": !!logicDocument.GetTableOfContents(true),
			"trackChanges": !!api.asc_IsTrackRevisions(),
			"hasChanges": !!api.asc_HaveRevisionsChanges(),
			"change": change ? {
				"type": change.get_Type(), "user": change.get_UserName() || "",
				"date": String(change.get_DateTime() || ""), "text": typeof change.get_Value() === "string" ? change.get_Value() : ""
			} : null
		};
	}

	// Toolbar commands
	engine["setBold"] = function (value) { api.put_TextPrBold(value); };
	engine["setItalic"] = function (value) { api.put_TextPrItalic(value); };
	engine["setUnderline"] = function (value) { api.put_TextPrUnderline(value); };
	engine["setAlign"] = function (value) { api.put_PrAlign(value); };
	// Undoing a change of a drawing doesn't report the pages either: all are drawn again (the
	// app renders only the visible ones right away)
	function allPagesChanged() {
		for (var page = 0; page < editor.pageCount(); ++page)
			state["dirtyPages"][page] = true;
	}
	engine["undo"] = function () { api.Undo(); allPagesChanged(); };

	// ---------------------------------------------------------------------------------
	// Pictures and shapes

	engine["getImagesDirectory"] = function () { return native["GetImagesPath"](); };
	engine["pdfCommands"] = function () {
		// The document's pages, not the screen's
		var view = mobileView;
		if (view)
			engine["setMobileView"](false);
		try {
			// All pages laid out
			for (var i = 0; i < 10000 && isLayoutPending(); ++i)
				runTimers(100);
			return pdfCommands(api);
		} finally {
			if (view)
				engine["setMobileView"](true, view.width, view.height, view.scale);
		}
	};

	// Mobile view (documents): the text laid out again on pages of the screen's width (mm), its
	// letters scaled by scale, without headers and footers, as ONLYOFFICE's mobile editors do it
	// (sdkjs' read layout). Only the view changes: the document, saving, the changes sent to
	// others are the same; PDFs (and printing) have the document's pages.
	// The text at (page, x, y) before, if given, is where it is afterwards: state's navigate.
	var mobileView = null;
	// What depends on the size of the document's pages, whatever the view: a table or a picture put
	// in the mobile view is as wide as on them, and not as the screen
	function onDocumentPages(action) {
		return function () {
			var layout = logicDocument.Layout;
			if (!mobileView)
				return action.apply(this, arguments);
			logicDocument.Layout = logicDocument.Layouts.Print;
			// The pages laid out are the screen's: the section's instead
			logicDocument.Get_PageFields = function () {
				var element = logicDocument.Content[logicDocument.CurPos.ContentPos];
				var section = element && logicDocument.SectionsInfo.GetSectPrByElement(element) || logicDocument.GetFinalSectPr();
				var frame = section.GetContentFrame(0);
				return { X: frame.Left, Y: frame.Top, XLimit: frame.Right, YLimit: frame.Bottom };
			};
			try {
				return action.apply(this, arguments);
			} finally {
				logicDocument.Layout = layout;
				delete logicDocument.Get_PageFields;
			}
		};
	}
	if (!isPresentation) {
		["controller_AddInlineTable", "controller_GetColumnSize"].forEach(function (name) {
			logicDocument[name] = onDocumentPages(logicDocument[name]);
		});
	}
	engine["setMobileView"] = function (on, width, height, scale, page, x, y) {
		if (isPresentation)
			return;
		var place = page === undefined || page < 0 ? null : logicDocument.Get_NearestPos(page, x, y, true);
		if (on) {
			mobileView = { width: width, height: height, scale: scale };
			logicDocument.SetDocumentReadMode(width, height, scale);
		} else if (mobileView) {
			mobileView = null;
			logicDocument.SetDocumentPrintMode();
		}
		state["layoutChanged"] = true;
		allPagesChanged();
		if (place && place.Paragraph && place.ContentPos) {
			// Laid out that far (the whole document, unless it takes long)
			for (var end = Date.now() + 2000; isLayoutPending() && Date.now() < end;)
				runTimers(100);
			var moved = place.Paragraph.Get_XYByContentPos(place.ContentPos);
			if (moved && typeof moved.PageNum === "number")
				state["navigate"] = { "page": moved.PageNum, "y": moved.Y };
		}
	};

	// Changes of pictures and shapes that don't change the layout (fill, outline, order) don't
	// tell the drawing document which pages to repaint (the web editor repaints its canvas):
	// the pages of the selected drawings are drawn again
	function drawingCommand(action) {
		return function () {
			var before = editor.selectedDrawings();
			action.apply(null, arguments);
			before.concat(editor.selectedDrawings()).forEach(function (item) {
				// The new fill or outline is only compiled when the shape is recalculated
				if (item.drawing.recalculate)
					item.drawing.recalculate();
				state["dirtyPages"][item.page] = true;
			});
		};
	}

	// The part of a picture that shows (pages.js)
	window["eoPictures"](engine, api, {
		isPresentation: isPresentation, changed: function () { allPagesChanged(); },
		selected: function () { return editor.selectedDrawings().map(function (item) { return item.drawing; }); },
		action: function (change) {
			editor.drawingController().checkSelectedObjectsAndCallback(change, [], false, AscDFH.historydescription_Document_ApplyImagePr);
		}
	});
	engine["setCrop"] = drawingCommand(engine["setCrop"]);
	// The slides' animations (slides.js)
	if (isPresentation)
		slideLayers = window["eoSlides"](engine, api, logicDocument, { changed: function () { allPagesChanged(); } });
	// The tools of the app's side panels (tools.js)
	previewKinds["wordArt"] = function () { return window["eoTools"].wordArtPreviews(api); };
	window["eoTools"][isPresentation ? "presentations" : "documents"](engine, api, logicDocument, {
		changed: function () { allPagesChanged(); }, ascColor: ascColor, table: applyTable,
		drawing: function (action) { drawingCommand(action)(); },
		selectedTable: function () { return selectedElement(Asc.c_oAscTypeSelectElement.Table); },
		headings: function () { return api.asc_GetAllHeadingParagraphs(); }
	});

	// Inserts a picture the app copied into the images directory as name; its size in pixels
	// goes into sdkjs' image loader, which would load it in a browser
	engine["insertImage"] = function (name, width, height) {
		engine["finishComposingText"]();
		preloadImage(api, name, width, height);
		api.AddImageUrlAction(name);
	};

	// A text box taking the typing. Presentations: centered on (x, y) of the slide (mm), 60 % of
	// its width, its height fitting its text (sdkjs adds shapes at a place and size of its own,
	// small and mostly over the title); documents: as sdkjs adds it at the cursor
	engine["insertTextBox"] = function (page, x, y) {
		if (!isPresentation) {
			engine["insertShape"]("textRect");
			return;
		}
		engine["finishComposingText"]();
		api.AddShapeOnCurrentPage("textRect");
		var width = logicDocument.GetWidthMM() * 0.6, height = 20;
		if (page !== logicDocument.CurPage) {
			x = logicDocument.GetWidthMM() / 2;
			y = logicDocument.GetHeightMM() / 2;
		}
		var properties = new Asc.asc_CImgProperty();
		properties.asc_putWidth(width);
		properties.asc_putHeight(height);
		properties.asc_putPosition(new Asc.CPosition({ "X": x - width / 2, "Y": y - height / 2 }));
		api.ImgApply(properties);
		state["dirtyPages"][logicDocument.CurPage] = true;
	};

	// A shape (preset name like "rect", "ellipse", "rightArrow", "line") in the middle of the
	// current page or slide, selected
	engine["insertShape"] = function (preset) {
		engine["finishComposingText"]();
		if (isPresentation) {
			api.AddShapeOnCurrentPage(preset);
		} else {
			// As the web editor's AddShapeOnCurrentPage, on the cursor's page
			logicDocument.DrawingObjects.addShapeOnPage(preset, Math.max(0, logicDocument.GetCurPage()));
		}
	};

	// Fill of the selected shapes: a color (see ascColor), or "" for none
	engine["setShapeFill"] = drawingCommand(function (hex) {
		chartParts(editor.selectedDrawings());
		api.ShapeApply(shapeFill(hex));
	});

	// Outline of the selected shapes: a color (see ascColor; "" for none), a width in mm and a
	// dash (Asc.c_oDashType)
	engine["setShapeOutline"] = drawingCommand(function (hex, width, dash) {
		chartParts(editor.selectedDrawings());
		api.ShapeApply(shapeOutline(hex, width, dash));
	});

	engine["setChartPart"] = function (part) { chartPart = part; };
	// The selected drawings' fill's opacity (percent) and shadow (see shapeOpacity, shapeShadow)
	engine["setShapeOpacity"] = drawingCommand(function (percent) {
		chartParts(editor.selectedDrawings());
		api.ShapeApply(shapeOpacity(percent));
	});
	engine["setShapeShadow"] = drawingCommand(function (preset) { api.ShapeApply(shapeShadow(preset)); });

	// The direction of the selected shapes' text (see shapeTextVert)
	engine["setTextVert"] = drawingCommand(function (vert) {
		api.ShapeApply(shapeTextVert(vert));
	});

	// Fills (see ascFill) of "shape", the selected shapes, or "slide", the current slide's background
	engine["getFillResources"] = fillResourcesJson;
	engine["setFill"] = function (target, fill) {
		if (target === "slide") {
			var properties = new Asc.CAscSlideProps();
			properties.put_background(ascFill(api, fill));
			api.SetSlideProps(properties);
			allPagesChanged();
		} else {
			setShapeFill(fill);
		}
	};
	var setShapeFill = drawingCommand(function (fill) {
		chartParts(editor.selectedDrawings());
		var properties = new Asc.asc_CShapeProperty();
		properties.asc_putFill(ascFill(api, fill));
		api.ShapeApply(properties);
	});
	engine["getFill"] = function (target) {
		if (target === "slide") {
			var slide = isPresentation ? logicDocument.Slides[logicDocument.CurPage] : null;
			return JSON.stringify(slide ? fillJson(slide.backgroundFill) : null);
		}
		var selected = editor.selectedDrawings();
		var drawing = selected.length ? selected[0].drawing : null;
		return JSON.stringify(drawing ? fillJson(fillOf(drawing)) : null);
	};

	// z-order of the selected drawings: 0 to front, 1 forward, 2 to back, 3 backward
	engine["arrange"] = drawingCommand(function (level) {
		if (isPresentation) {
			[api.shapes_bringToFront, api.shapes_bringForward, api.shapes_bringToBack, api.shapes_bringBackward][level].call(api);
		} else {
			var properties = new Asc.asc_CImgProperty();
			properties.ChangeLevel = level;
			api.ImgApply(properties);
		}
	});

	engine["group"] = drawingCommand(function (group) {
		if (isPresentation) {
			if (group)
				api.groupShapes();
			else
				api.unGroupShapes();
		} else {
			var properties = new Asc.asc_CImgProperty();
			properties.Group = group ? 1 : -1;
			api.ImgApply(properties);
		}
	});

	inkCommands(engine, api, {
		controller: function (page) {
			if (!isPresentation) {
				// Out of a selected picture or shape (or its text), back to the text at its place:
				// the stroke doesn't stay selected instead
				if (logicDocument.GetDocPosType() === DOC_POS_DRAWING_OBJECTS)
					logicDocument.DrawingObjects.resetSelection2();
				return logicDocument.DrawingObjects;
			}
			if (page < 0 || page >= logicDocument.GetSlidesCount())
				return null;
			// sdkjs adds to and locks the current slide's drawings
			if (logicDocument.CurPage !== page)
				engine["gotoSlide"](page);
			return logicDocument.Slides[page].graphicObjects;
		},
		remove: function (drawings, page) {
			if (isPresentation) {
				if (logicDocument.Document_Is_SelectionLocked(AscCommon.changestype_None, { Type: AscCommon.changestype_2_ElementsArray_and_Type,
						CheckType: AscCommon.changestype_Drawing_Props, Elements: drawings }))
					return;
				logicDocument.StartAction(AscDFH.historydescription_RemoveAllInks);
				logicDocument.Slides[page].graphicObjects.removeAllInks(drawings);
				logicDocument.FinalizeAction();
				return;
			}
			// As sdkjs removes all ink (CGraphicObjects.removeAllInks), only these
			var controller = logicDocument.DrawingObjects;
			var places = drawings.map(function (drawing) { return drawing.GetParaDrawing(); }).filter(Boolean);
			if (logicDocument.Document_Is_SelectionLocked(AscCommon.changestype_None, { Type: AscCommon.changestype_2_ElementsArray_and_Type,
					CheckType: AscCommon.changestype_Drawing_Props, Elements: places }))
				return;
			logicDocument.StartAction(AscDFH.historydescription_RemoveAllInks);
			drawings.forEach(function (drawing) {
				if (drawing.parent instanceof AscCommonWord.ParaDrawing) {
					drawing.parent.Remove_FromDocument(false);
					controller.deselectObject(drawing);
				}
			});
			logicDocument.UpdateSelection();
			logicDocument.Recalculate();
			logicDocument.FinalizeAction();
		},
		savePlace: function () { return isPresentation ? null : logicDocument.SaveDocumentState(false); },
		restorePlace: function (place) {
			logicDocument.DrawingObjects.resetSelection();
			logicDocument.LoadDocumentState(place);
		},
		changed: function (page) {
			state["dirtyPages"][page] = true;
			// Presentations don't report a change (undo, modified) when an action ends, as documents do
			if (isPresentation)
				logicDocument.Document_UpdateUndoRedoState();
		}
	});

	// Comments: [{id, text, user, time, quote, solved, replies, page, x, y}] (page -1: on the presentation)
	var commentUser = { "id": "", "name": "" };
	var CommentData = isPresentation ? Asc.asc_CCommentDataSlide : Asc.asc_CCommentDataWord;
	engine["setCommentUser"] = function (id, name) { commentUser = { "id": id, "name": name }; };
	function commentData(id) {
		if (!isPresentation) {
			var comment = logicDocument.Comments.Get_ById(id);
			return comment ? new CommentData(comment.GetData()) : null;
		}
		var found = logicDocument.GetAllComments().filter(function (item) { return item.comment.Get_Id() === id; })[0];
		return found ? new CommentData(found.comment.Data) : null;
	}
	engine["getComments"] = function () {
		var result = [];
		if (isPresentation) {
			logicDocument.GetAllComments().forEach(function (item) {
				result.push(commentJson(item.comment.Get_Id(), new CommentData(item.comment.Data),
					{ "page": item.slide ? logicDocument.Slides.indexOf(item.slide) : -1, "x": item.comment.x || 0, "y": item.comment.y || 0 }));
			});
		} else {
			var all = logicDocument.Comments.GetAllComments();
			for (var id in all) {
				var start = all[id].m_oStartInfo || {};
				result.push(commentJson(id, new CommentData(all[id].GetData()),
					{ "page": typeof start.PageNum === "number" ? start.PageNum : -1, "x": start.X || 0, "y": start.Y || 0 }));
			}
		}
		return JSON.stringify(result);
	};
	// On the selection (or the word at the cursor; in presentations the slide)
	engine["addComment"] = function (text) {
		engine["finishComposingText"]();
		var data = newCommentData(CommentData, commentUser, text);
		data.asc_putDocumentFlag(false);
		api.asc_addComment(data);
		allPagesChanged();
	};
	function changeComment(id, change) {
		var data = commentData(id);
		if (!data)
			return;
		change(data);
		api.asc_changeComment(id, data);
		allPagesChanged();
	}
	engine["replyComment"] = function (id, text) {
		changeComment(id, function (data) { data.asc_addReply(newCommentData(CommentData, commentUser, text)); });
	};
	engine["resolveComment"] = function (id, solved) {
		changeComment(id, function (data) { data.asc_putSolved(solved); });
	};
	engine["deleteComment"] = function (id) {
		api.asc_removeComment(id);
		allPagesChanged();
	};
	// Moves to the comment: its text in documents, its slide in presentations
	engine["gotoComment"] = function (id) {
		if (isPresentation)
			api.asc_showComment(id);
		else
			api.asc_selectComment(id);
		allPagesChanged();
	};
	// Commented text is highlighted
	if (!isPresentation)
		api.asc_showComments(true);
	// The comments sdkjs shows (a tap into commented text): their ids, reported once
	state["shownComments"] = [];
	api.asc_registerCallback("asc_onShowComment", function (ids) {
		state["shownComments"] = (ids || []).map(String);
	});

	chartCommands(engine, api, {
		selectedDrawings: function () { return editor.selectedDrawings(); },
		insert: function (type) {
			engine["finishComposingText"]();
			// false: without the web editor's chart data editor
			api.asc_addChartDrawingObject(type, undefined, false);
		},
		action: function (change) {
			logicDocument.StartAction(isPresentation ? AscDFH.historydescription_Presentation_EditChart : AscDFH.historydescription_Document_EditChart);
			change();
			logicDocument.FinalizeAction();
		},
		previews: previewKinds
	});
	["setChartType", "setChartElements", "setChartData", "setChartTitles", "setChartStyle", "setChartLayout", "setChartAxis"].forEach(function (name) {
		engine[name] = drawingCommand(engine[name]);
	});
	engine["drawingColors"] = function () { return drawingColorsJson(editor.selectedDrawings()); };

	// Presentations: a slide after the current one, with the layout of the current one
	engine["addSlide"] = function () { api.AddSlide(); };
	engine["deleteSlide"] = function () { api.DeleteSlide(); };
	engine["getCurrentSlide"] = function () { return isPresentation ? logicDocument.CurPage : -1; };

	// Slides (the commands act on the current slide): [{hidden, layout, transition}]
	engine["getSlides"] = function () {
		var slides = [];
		for (var i = 0; i < logicDocument.GetSlidesCount(); i++) {
			var slide = logicDocument.Slides[i];
			var transition = slide.transition;
			var typeAndOption = transition && transition.getTypeAndOption ? transition.getTypeAndOption() : null;
			slides.push({
				"hidden": !slide.isVisible(),
				"layout": slide.Layout ? (slide.Layout.getName() || "") : "",
				"transition": transition ? {
					"type": (typeAndOption ? typeAndOption.Type : transition.get_TransitionType()) || 0,
					"option": (typeAndOption ? typeAndOption.Option : transition.get_TransitionOption()) || 0,
					"duration": transition.get_TransitionDuration() || 0,
					"onClick": transition.get_SlideAdvanceOnMouseClick() !== false,
					"after": !!transition.get_SlideAdvanceAfter(),
					"afterDuration": transition.get_SlideAdvanceDuration() || 0
				} : null,
				"notes": notesText(slide)
			});
		}
		return JSON.stringify(slides);
	};
	engine["gotoSlide"] = function (index) {
		engine["finishComposingText"]();
		api.WordControl.GoToPage(index);
	};
	// The selected objects, dragged off the current slide, go to [slide], whose top is
	// [offset] mm below the current slide's top in the app's layout: they keep their place
	// under the finger. As cut and paste, as sdkjs has no move between slides
	engine["moveToSlide"] = function (slide, offset) {
		var current = logicDocument.CurPage;
		if (slide === current || slide < 0 || slide >= logicDocument.GetSlidesCount())
			return;
		function selection() {
			var controller = logicDocument.GetCurrentController();
			return controller ? controller.getSelectedArray() : [];
		}
		function top(drawings) {
			return Math.min.apply(null, drawings.map(function (drawing) { return drawing.y; }));
		}
		function left(drawings) {
			return Math.min.apply(null, drawings.map(function (drawing) { return drawing.x; }));
		}
		var moved = selection();
		if (moved.length === 0)
			return;
		var x = left(moved), y = top(moved) - offset;
		var copied = JSON.parse(engine["copy"]())["internal"];
		if (!copied)
			return;
		api.asc_SelectionCut();
		engine["gotoSlide"](slide);
		api.asc_PasteData(AscCommon.c_oAscClipboardDataFormat.Internal, copied);
		// Pasted where they were on their slide: moved to where they were dropped
		var pasted = selection();
		if (pasted.length === 0)
			return;
		var dx = x - left(pasted), dy = y - top(pasted);
		logicDocument.StartAction(AscDFH.historydescription_CommonDrawings_EndTrack);
		pasted.forEach(function (drawing) {
			AscFormat.CheckSpPrXfrm(drawing);
			var xfrm = drawing.spPr.xfrm;
			xfrm.setOffX(xfrm.offX + dx);
			xfrm.setOffY(xfrm.offY + dy);
		});
		logicDocument.Recalculate();
		logicDocument.FinalizeAction();
		allPagesChanged();
	};
	engine["duplicateSlide"] = function () {
		var current = logicDocument.CurPage;
		logicDocument.shiftSlides(current + 1, [current], true);
		api.WordControl.GoToPage(current + 1);
		allPagesChanged();
	};
	// Moves the current slide to [position] (its index afterwards)
	engine["moveSlide"] = function (position) {
		var current = logicDocument.CurPage;
		if (position < 0 || position >= logicDocument.GetSlidesCount() || position === current)
			return;
		// shiftSlides takes the position before the move
		logicDocument.shiftSlides(position > current ? position + 1 : position, [current], false);
		api.WordControl.GoToPage(position);
		allPagesChanged();
	};
	engine["hideSlide"] = function (hide) {
		logicDocument.hideSlides(hide, [logicDocument.CurPage]);
		allPagesChanged();
	};

	// Layouts of the current slide's master: [{index, name}], index for addSlide and setLayout
	engine["getLayouts"] = function () {
		var all = logicDocument.GetAllLayouts();
		var master = logicDocument.getLayoutsMasterSlide ? logicDocument.getLayoutsMasterSlide() : null;
		var layouts = master ? master.sldLayoutLst : all;
		return JSON.stringify(layouts.map(function (layout) {
			return { "index": all.indexOf(layout), "name": layout.getName() || "" };
		}));
	};
	engine["addSlideWithLayout"] = function (layoutIndex) { api.AddSlide(layoutIndex); };
	// Pictures of the layouts (getLayouts), as the web editor shows them: background, the
	// master's shapes and the placeholders' frames
	previewKinds["layouts"] = function () {
		var all = logicDocument.GetAllLayouts();
		var master = logicDocument.getLayoutsMasterSlide ? logicDocument.getLayoutsMasterSlide() : null;
		var width = logicDocument.GetWidthMM(), height = logicDocument.GetHeightMM();
		return (master ? master.sldLayoutLst : all).map(function (layout) {
			return {
				id: all.indexOf(layout), name: layout.getName() || "", width: width, height: height,
				draw: function (g) {
					layout.drawNoPlaceholders(g);
					// The placeholders' frames, without the dates, footers and numbers
					var skipped = [AscFormat.phType_dt, AscFormat.phType_ftr, AscFormat.phType_hdr, AscFormat.phType_sldNum];
					layout.cSld.spTree.forEach(function (shape) {
						if (!shape.isPlaceholder || !shape.isPlaceholder() || AscCommon.IsHiddenObj(shape) ||
							skipped.indexOf(shape.getPlaceholderType()) >= 0 || !shape.transform)
							return;
						var m = shape.transform;
						var corners = [[0, 0], [shape.extX, 0], [shape.extX, shape.extY], [0, shape.extY]];
						g.p_width(2500);
						g.p_color(128, 128, 128, 255);
						g._s();
						corners.forEach(function (c, i) {
							var x = m.TransformPointX(c[0], c[1]), y = m.TransformPointY(c[0], c[1]);
							if (i === 0) g._m(x, y); else g._l(x, y);
						});
						g._z();
						g.ds();
						g._e();
					});
				}
			};
		});
	};
	// Designs (sdkjs' themes): the ones Document::PrepareThemes converted, themeN/theme.bin in
	// sdkjs' slide/themes, by their files' names ("05_green leaf"). sdkjs' theme loader loads them
	// over the web; here they are read from there.
	var themes = [];
	var THEME_NAMES = { "tort": "Turtle" };
	engine["setThemes"] = function (files) {
		var loader = api.ThemeLoader;
		var directory = window["native"]["GetFontsDirectory"]() + "/../slide/themes/";
		themes = files.map(function (file) {
			var name = file.replace(/^\d+_/, "");
			return THEME_NAMES[name] || name.charAt(0).toUpperCase() + name.slice(1);
		});
		loader.ThemesUrl = directory;
		loader.Themes.EditorThemes = themes.map(function (name, i) { return { Name: name, Index: i }; });
		loader.themes_info_editor = themes.map(function () { return null; });
		loader.ThemesCached = [];
		loader.LoadThemeJSAsync = function (src) {
			this._callback_theme_load(window["native"]["GetFileBinary"](src));
		};
	};
	// The design of all slides (index in previews("themes")), in one undo step
	engine["setTheme"] = function (index) {
		if (index < 0 || index >= themes.length)
			return;
		api.ChangeTheme(index, false);
		// Its pictures are drawn from the designs' directory (Document's TileImage)
		var info = api.ThemeLoader.themes_info_editor[index];
		var images = info && info.ImageMap ? info.ImageMap : {};
		Object.keys(images).forEach(function (key) {
			if (!api.ImageLoader.map_image_index[images[key]])
				preloadImage(api, images[key], 1, 1);
		});
		allPagesChanged();
	};
	// Pictures of the designs: their title slide's layout with its texts
	previewKinds["themes"] = function () {
		return themes.map(function (name, index) {
			var master = themeMaster(index);
			var layout = master && (master.sldLayoutLst[0] || null);
			var width = logicDocument.GetWidthMM(), height = logicDocument.GetHeightMM();
			return {
				id: index, name: name, width: width, height: height,
				draw: function (g) {
					if (!layout)
						return;
					// At the presentation's size
					g.transform(width / layout.Width, 0, 0, height / layout.Height, 0, 0);
					layout.draw(g);
				}
			};
		});
	};
	// A design's master, read from its file once (as sdkjs' theme loader reads it)
	var themeMasters = [];
	function themeMaster(index) {
		if (themeMasters[index] !== undefined)
			return themeMasters[index];
		var loader = api.ThemeLoader;
		var current = loader.CurrentLoadThemeIndex;
		var master = null;
		try {
			var binary = loader.ThemesCached[index] = loader.ThemesCached[index] ||
				window["native"]["GetFileBinary"](loader.ThemesUrl + "theme" + (index + 1) + "/theme.bin");
			var reader = new AscCommon.BinaryPPTYLoader();
			reader.Api = api;
			reader.IsThemeLoader = true;
			var presentation = {
				setSldSz: function (size) { this.sldSz = size; },
				GetWidthEMU: AscCommonSlide.CPresentation.prototype.GetWidthEMU,
				GetHeightEMU: AscCommonSlide.CPresentation.prototype.GetHeightEMU,
				GetWidthMM: AscCommonSlide.CPresentation.prototype.GetWidthMM,
				GetHeightMM: AscCommonSlide.CPresentation.prototype.GetHeightMM,
				slideMasters: [], DrawingDocument: api.WordControl.m_oDrawingDocument, CommentAuthors: {}
			};
			loader.CurrentLoadThemeIndex = index;
			AscCommon.History.MinorChanges = true;
			AscFormat.ExecuteNoHistory(function () { reader.Load(binary, presentation); }, this, []);
			master = presentation.slideMasters[0] || null;
			var images = loader.themes_info_editor[index] && loader.themes_info_editor[index].ImageMap || {};
			Object.keys(images).forEach(function (key) {
				if (!api.ImageLoader.map_image_index[images[key]])
					preloadImage(api, images[key], 1, 1);
			});
		} catch (e) {
			console.log("theme " + index + ": " + e);
		} finally {
			AscCommon.History.MinorChanges = false;
			loader.CurrentLoadThemeIndex = current;
		}
		themeMasters[index] = master;
		return master;
	}

	// The current slide's background: a color "RRGGBB"; getSlideBackground: its color, "" for
	// none, null for other fills (pictures, gradients, from the layout)
	engine["setSlideBackground"] = function (hex) {
		var properties = new Asc.CAscSlideProps();
		properties.put_background(shapeFill(hex).asc_getFill());
		api.SetSlideProps(properties);
		allPagesChanged();
	};
	engine["getSlideBackground"] = function () {
		var slide = logicDocument.Slides[logicDocument.CurPage];
		return JSON.stringify(slide && slide.backgroundFill ? uniFillHex(slide.backgroundFill) : null);
	};
	engine["setLayout"] = function (layoutIndex) {
		api.ChangeLayout(layoutIndex);
		allPagesChanged();
	};

	// Speaker notes as plain text
	function notesText(slide) {
		var shape = slide.notes && slide.notes.getBodyShape ? slide.notes.getBodyShape() : null;
		var content = shape && shape.getDocContent ? shape.getDocContent() : null;
		return content ? content.GetText({ "ParaSeparator": "\n" }).replace(/\n$/, "") : "";
	}
	engine["setNotes"] = function (text) {
		var slide = logicDocument.Slides[logicDocument.CurPage];
		if (!slide || !slide.notes)
			return;
		logicDocument.StartAction(AscDFH.historydescription_Presentation_AddNewParagraph);
		var shape = slide.notes.getBodyShape() || slide.notes.createBodyShape();
		var content = shape.getDocContent();
		content.ClearContent(true);
		text.split("\n").forEach(function (line, index) {
			var paragraph = index === 0 ? content.Content[0] : new AscWord.Paragraph(content, true);
			if (index > 0)
				content.Internal_Content_Add(content.Content.length, paragraph);
			var run = new AscWord.Run(paragraph, false);
			run.AddText(line);
			paragraph.AddToContent(0, run);
		});
		slide.recalculateNotesShape && slide.recalculateNotesShape();
		logicDocument.FinalizeAction();
	};

	// Transition of the current slide (or all): Asc.c_oAscSlideTransitionTypes, its option, duration in ms
	engine["setTransition"] = function (type, option, duration, all) {
		var transition = new Asc.CAscSlideTransition();
		transition.put_TransitionType(type);
		transition.put_TransitionOption(option);
		transition.put_TransitionDuration(duration);
		api.ApplySlideTransition(transition);
		if (all)
			api.SlideTransitionApplyToAll();
	};
	// How the current slide (or all) goes on to the next one in a slideshow: on a click (tap)
	// and after afterDuration ms if after
	engine["setSlideAdvance"] = function (onClick, after, afterDuration, all) {
		var transition = new Asc.CAscSlideTransition();
		transition.put_SlideAdvanceOnMouseClick(onClick);
		transition.put_SlideAdvanceAfter(after);
		transition.put_SlideAdvanceDuration(afterDuration);
		api.ApplySlideTransition(transition);
		if (all)
			api.SlideTransitionApplyToAll();
	};
	engine["redo"] = function () { api.Redo(); allPagesChanged(); };

	// Spell checking. sdkjs asks for words to be checked through SpellCheckApi; the requests are
	// queued here and answered by the app (Hunspell) with spellResults. Languages are sdkjs'
	// LCIDs; those without a dictionary are collected in "missing" for the app to download.
	var spelling = { languages: {}, missing: {}, queue: [], property: null };
	api.SpellCheckApi = {
		checkDictionary: function (lang) {
			if (spelling.languages[lang])
				return true;
			if (typeof lang === "number")
				spelling.missing[lang] = true;
			return false;
		},
		spellCheck: function (data) { spelling.queue.push(data); },
		disconnect: function () {},
		restart: function () { spelling.queue = []; },
		// The server's spell checker isn't used (co-editing)
		init: function () {},
		set_url: function () {}
	};
	api.isSpellCheckEnable = true;
	// Turned off when the editor started without a spell checker (a counter: on at exactly 1)
	var spellChecker = logicDocument.GetSpellCheckManager ? logicDocument.GetSpellCheckManager() : logicDocument.Spelling;
	while (spellChecker && spellChecker.Active < 1)
		spellChecker.TurnOn();

	// The languages with a dictionary; checking starts again with them
	engine["setSpellLanguages"] = function (langs) {
		spelling.languages = {};
		langs.forEach(function (lang) {
			spelling.languages[lang] = true;
			delete spelling.missing[lang];
		});
		spelling.queue = [];
		if (api.asc_restartCheckSpelling)
			api.asc_restartCheckSpelling();
		continueSpellCheck();
	};

	engine["setSpellCheck"] = function (on) {
		api.asc_setSpellCheck(on);
		allPagesChanged();
	};

	function continueSpellCheck() {
		if (logicDocument.ContinueSpellCheck)
			logicDocument.ContinueSpellCheck();
	}

	// The queued requests, as JSON: [{type, usrWords, usrLang, ...}]
	engine["takeSpellRequests"] = function () {
		var requests = spelling.queue;
		spelling.queue = [];
		return JSON.stringify(requests);
	};

	// Answers to takeSpellRequests (the requests with usrCorrect or usrSuggest); the marks are
	// drawn again and the next paragraphs are checked
	engine["spellResults"] = function (json) {
		var suggested = false;
		JSON.parse(json).forEach(function (result) {
			api.SpellCheck_CallBack(result);
			suggested = suggested || result["type"] === "suggest";
		});
		// Suggestions for the word at the cursor reach the state through the interface state
		if (suggested)
			logicDocument.Document_UpdateInterfaceState();
		allPagesChanged();
		continueSpellCheck();
	};

	// The misspelled word at the cursor: {word, variants} (variants null while they are looked up)
	function spellingState() {
		spelling.property = selectedElement(Asc.c_oAscTypeSelectElement.SpellCheck);
		var property = spelling.property;
		if (!property)
			return null;
		var variants = property.get_Variants ? property.get_Variants() : property.Variants;
		return { "word": property.get_Word ? property.get_Word() : property.Word, "variants": variants || null };
	}

	engine["replaceMisspelled"] = function (variant) {
		if (spelling.property)
			api.asc_replaceMisspelledWord(variant, spelling.property);
	};

	// The word is not marked any more: here, or everywhere in the document
	engine["ignoreMisspelled"] = function (all) {
		if (spelling.property)
			api.asc_ignoreMisspelledWord(spelling.property, all);
		allPagesChanged();
	};

	// Text of a page for screen readers: paragraphs of documents (also in tables), text of the
	// shapes of a slide; each with its area in mm, as JSON [{text, left, top, right, bottom}]
	engine["textBlocks"] = function (page) {
		var blocks = [];
		function add(text, left, top, right, bottom) {
			text = text.replace(/[\r\n\t]+$/, "").replace(/\r\n?/g, "\n");
			if (text.trim())
				blocks.push({ "text": text, "left": left, "top": top, "right": right, "bottom": bottom });
		}
		function paragraphs(elements) {
			elements.forEach(function (element) {
				if (element.IsParagraph && element.IsParagraph()) {
					for (var i = 0; i < element.Pages.length; i++) {
						if (element.GetAbsolutePage(i) !== page)
							continue;
						var bounds = element.Pages[i].Bounds;
						add(element.GetText({ "Numbering": true }), bounds.Left, bounds.Top, bounds.Right, bounds.Bottom);
					}
				} else if (element.IsTable && element.IsTable()) {
					element.Content.forEach(function (row) {
						row.Content.forEach(function (cell) { paragraphs(cell.Content.Content); });
					});
				} else if (element.Content && element.Content.Content) {
					// Block content controls
					paragraphs(element.Content.Content);
				}
			});
		}
		function shapes(drawings) {
			drawings.forEach(function (drawing) {
				if (drawing.spTree) {
					shapes(drawing.spTree);
					return;
				}
				var content = drawing.getDocContent && drawing.getDocContent();
				var bounds = drawing.bounds;
				if (content && bounds)
					add(content.GetText({ "ParaSeparator": "\n" }), bounds.l, bounds.t, bounds.r, bounds.b);
			});
		}
		if (isPresentation) {
			var slide = logicDocument.Slides[page];
			if (slide)
				shapes(slide.cSld.spTree);
		} else {
			paragraphs(logicDocument.Content);
		}
		return JSON.stringify(blocks);
	};

	// The text around the cursor for the system's text input (iOS' UITextInput: autocorrection,
	// predictions, the loupe and selection handles): the current paragraph's text, offsets in it
	// in UTF-16 units. Tabs are "\t", line breaks "\n", pictures and other objects U+FFFC, field
	// codes nothing.
	// ponytail: the current paragraph only; selections across paragraphs are clamped to it
	function currentParagraph() {
		if (editor.selectedDrawings().length > 0)
			return null;
		var paragraph = logicDocument.GetCurrentParagraph(false, false);
		return paragraph && paragraph.IsParagraph && paragraph.IsParagraph() ? paragraph : null;
	}

	function characterOf(item) {
		if (item.IsTab && item.IsTab())
			return "\t";
		if (item.IsBreak && item.IsBreak())
			return "\n";
		// An equation's alignment "&" (CMathAmp) is math text without a code point
		if (item.GetCodePoint && ((item.IsText && item.IsText()) || (item.IsSpace && item.IsSpace()) || (item.IsMathText && item.IsMathText())))
			return String.fromCodePoint(item.GetCodePoint());
		return item.IsFieldChar && (item.IsFieldChar() || item.IsInstrText()) ? "" : "￼";
	}

	// sdkjs' reviewtype_Remove
	var REVIEW_REMOVED = 1;

	// The paragraph's text and the content position before each of its characters (the last one
	// is the paragraph's end); spoken: with spaces for what was deleted with tracked changes
	function paragraphText(paragraph, spoken) {
		var text = "", offsets = [], positions = [];
		paragraph.CheckRunContent(function (run, start, end, runPosition) {
			var deleted = spoken && run.GetReviewType && run.GetReviewType() === REVIEW_REMOVED;
			run.Content.forEach(function (item, index) {
				var position = runPosition.Copy();
				position.Update(index, position.Depth);
				offsets.push(text.length);
				positions.push(position);
				if (!item.IsParaEnd())
					text += deleted ? characterOf(item).replace(/[^]/g, " ") : characterOf(item);
			});
		}, null, null, true);
		return { text: text, offsets: offsets, positions: positions };
	}

	function offsetOf(text, position) {
		for (var i = 0; i < text.positions.length; i++) {
			if (text.positions[i].Compare(position) >= 0)
				return text.offsets[i];
		}
		return text.text.length;
	}

	function positionAt(text, offset) {
		for (var i = 0; i < text.offsets.length; i++) {
			if (text.offsets[i] >= offset)
				return text.positions[i];
		}
		return text.positions[text.positions.length - 1];
	}

	// {id, text, start, end} of the current paragraph, the selection's start <= end; null without a text cursor
	engine["getTextContext"] = function () {
		var paragraph = currentParagraph();
		if (!paragraph)
			return "null";
		var text = paragraphText(paragraph);
		var start = text.text.length, end = 0;
		if (paragraph.IsSelectionUse()) {
			// A selection that starts or ends in another paragraph covers this one's start or end
			[paragraph.Get_ParaContentPos(true, true), paragraph.Get_ParaContentPos(true, false)].forEach(function (position) {
				var offset = offsetOf(text, position);
				start = Math.min(start, offset);
				end = Math.max(end, offset);
			});
		} else {
			start = end = offsetOf(text, paragraph.Get_ParaContentPos(false, false));
		}
		return JSON.stringify({ "id": paragraph.GetId(), "text": text.text, "start": start, "end": end });
	};

	function transform(matrix, x, y) {
		return matrix ? [matrix.TransformPointX(x, y), matrix.TransformPointY(x, y)] : [x, y];
	}

	// The cursor line ({page, x1, y1, x2, y2}, as the state's cursor) before the character at offset
	engine["getCaretRect"] = function (offset) {
		var paragraph = currentParagraph();
		if (!paragraph)
			return "null";
		var saved = paragraph.SaveSelectionState();
		paragraph.RemoveSelection();
		paragraph.Set_ParaContentPos(positionAt(paragraphText(paragraph), offset), false, -1, -1, true);
		var caret = paragraph.GetCalculatedCurPosXY();
		paragraph.LoadSelectionState(saved);
		var top = transform(caret.Transform, caret.X, caret.Y);
		var bottom = transform(caret.Transform, caret.X, caret.Y + caret.Height);
		return JSON.stringify({ "page": isPresentation ? logicDocument.CurPage : caret.PageNum,
			"x1": top[0], "y1": top[1], "x2": bottom[0], "y2": bottom[1] });
	};

	// The areas of the paragraph's text from start to end ([{page, points}], as the state's
	// selection); slide: its slide in presentations
	function areasOf(paragraph, start, end, slide) {
		var text = paragraphText(paragraph);
		var saved = paragraph.SaveSelectionState();
		var selection = state["selection"], textMatrix = drawingDocument.TextMatrix;
		state["selection"] = [];
		drawingDocument.TextMatrix = paragraph.Get_ParentTextTransform();
		selectionPage = isPresentation ? slide : null;
		try {
			paragraph.RemoveSelection();
			paragraph.Selection.Use = true;
			paragraph.Set_SelectionContentPos(positionAt(text, start), positionAt(text, end));
			for (var page = 0; page < paragraph.Pages.length; page++)
				paragraph.DrawSelectionOnPage(page);
			return JSON.stringify(state["selection"]);
		} finally {
			paragraph.LoadSelectionState(saved);
			state["selection"] = selection;
			drawingDocument.TextMatrix = textMatrix;
			selectionPage = null;
		}
	}
	engine["getSelectionRects"] = function (start, end) {
		var paragraph = currentParagraph();
		return paragraph && start < end ? areasOf(paragraph, start, end, logicDocument.CurPage) : "[]";
	};

	// The document as Markdown (see eoMarkdown) after a line break, for Document::ExportMarkdown
	if (!isPresentation)
		engine["toMarkdown"] = function () { return "\n" + eoMarkdown["of"](logicDocument); };

	// Reading aloud: the paragraphs that start on a page (0-based; on a slide), in order, with the
	// text boxes after the paragraph they belong to: [{id, label, text, top, bottom}]. The text as
	// in getTextContext, without what was deleted with tracked changes; label: the number of a
	// list; the place in mm on the page
	function eachSpoken(page, take) {
		function contents(elements) {
			elements.forEach(function (element) {
				if (element.IsParagraph && element.IsParagraph()) {
					if (isPresentation || element.GetAbsolutePage(0) === page)
						take(element);
					(element.GetAllDrawingObjects ? element.GetAllDrawingObjects() : []).forEach(function (drawing) {
						if (drawing.GraphicObj && !isPresentation)
							shape(drawing.GraphicObj);
					});
				} else if (element.IsTable && element.IsTable()) {
					element.Content.forEach(function (row) {
						row.Content.forEach(function (cell) { contents(cell.Content.Content); });
					});
				} else if (element.Content && element.Content.Content) {
					contents(element.Content.Content);
				}
			});
		}
		function shape(drawing) {
			if (drawing.spTree) {
				drawing.spTree.forEach(shape);
				return;
			}
			if (drawing.graphicObject && drawing.graphicObject.IsTable && drawing.graphicObject.IsTable()) {
				contents([drawing.graphicObject]);
				return;
			}
			var content = drawing.getDocContent && !(drawing.chart) ? drawing.getDocContent() : null;
			if (content)
				contents(content.Content);
		}
		if (isPresentation) {
			var slide = logicDocument.Slides[page];
			if (slide)
				slide.cSld.spTree.forEach(shape);
		} else {
			contents(logicDocument.Content);
		}
	}
	engine["speechBlocks"] = function (page) {
		var blocks = [];
		eachSpoken(page, function (paragraph) {
			var text = paragraphText(paragraph, true).text;
			var place = paragraph.Pages[0];
			if (!place || !/[^\s\uFFFC]/.test(text))
				return;
			var matrix = paragraph.Get_ParentTextTransform();
			var bounds = place.Bounds;
			blocks.push({
				"id": paragraph.GetId(),
				"label": paragraph.GetNumberingText ? paragraph.GetNumberingText(false) || "" : "",
				"text": text,
				"top": transform(matrix, bounds.Left, bounds.Top)[1],
				"bottom": transform(matrix, bounds.Left, bounds.Bottom)[1]
			});
		});
		return JSON.stringify(blocks);
	};
	// The areas of a part of the text of a block of a page
	engine["speechAreas"] = function (page, id, start, end) {
		var paragraph = AscCommon.g_oTableId.Get_ById(id);
		if (!paragraph || !paragraph.IsParagraph || !paragraph.IsParagraph() || !paragraph.IsUseInDocument() || start >= end)
			return "[]";
		return areasOf(paragraph, start, end, page);
	};
	// The page a block starts on now (documents laid out for another width have others); -1 if it is gone
	engine["speechPage"] = function (id) {
		var paragraph = AscCommon.g_oTableId.Get_ById(id);
		return String(!isPresentation && paragraph && paragraph.IsParagraph && paragraph.IsParagraph() && paragraph.IsUseInDocument() ?
			paragraph.GetAbsolutePage(0) : -1);
	};
	// Where to start: {page, id, offset} of the cursor or the selection's start; without one the
	// slide shown (id "")
	engine["speechStart"] = function () {
		var paragraph = currentParagraph();
		if (!paragraph)
			return JSON.stringify({ "page": isPresentation ? logicDocument.CurPage : 0, "id": "", "offset": 0 });
		// Of a selection over several, the first one
		paragraph = logicDocument.GetCurrentParagraph(false, false, { FirstInSelection: true }) || paragraph;
		var text = paragraphText(paragraph);
		var position = paragraph.IsSelectionUse() ? paragraph.Get_ParaContentPos(true, true) : paragraph.Get_ParaContentPos(false, false);
		if (paragraph.IsSelectionUse() && position.Compare(paragraph.Get_ParaContentPos(true, false)) > 0)
			position = paragraph.Get_ParaContentPos(true, false);
		return JSON.stringify({
			"page": isPresentation ? logicDocument.CurPage : paragraph.GetAbsolutePage(0),
			"id": paragraph.GetId(),
			"offset": offsetOf(text, position)
		});
	};

	// Places the cursor (start === end) or selects from start to end in the current paragraph
	engine["setTextSelection"] = function (start, end) {
		engine["finishComposingText"]();
		var paragraph = currentParagraph();
		if (!paragraph)
			return;
		var text = paragraphText(paragraph);
		paragraph.Parent.RemoveSelection();
		paragraph.RemoveSelection();
		if (start === end) {
			paragraph.Set_ParaContentPos(positionAt(text, start), false, -1, -1, true);
		} else {
			paragraph.Selection.Use = true;
			paragraph.Set_SelectionContentPos(positionAt(text, start), positionAt(text, end));
		}
		paragraph.Document_SetThisElementCurrent(true);
		logicDocument.Document_UpdateSelectionState();
		logicDocument.Document_UpdateInterfaceState();
	};

	// Replaces the text from start to end of the current paragraph, as typing over it does
	// (autocorrection, the keyboard's suggestions)
	engine["replaceText"] = function (start, end, text) {
		engine["setTextSelection"](start, end);
		if (text)
			api.asc_enterText(text);
		else if (start !== end)
			engine["keyDown"](8, false, false);
	};

	engine["spellState"] = function () {
		continueSpellCheck();
		return {
			"pending": spelling.queue.length > 0,
			"missing": Object.keys(spelling.missing).map(Number),
			"word": spellingState()
		};
	};
};
// PDFs start in pdf.js, which runs next (Document::OpenPdf)
if (!window["eoPdfFile"])
	window["eoStartEngine"]();

// Spreadsheets. The active sheet is one page: its used cells and some empty ones around them.
// Tiles are drawn by the print path (WorksheetView.drawForPrint) with a print page made of the
// cells under the tile. The app draws the headings and the selection from the sheet's geometry
// (column and row boundaries, in getState when they change) and edits cells in its own text
// field; values are committed like the web cell editor does (_saveCellValueAfterEdit).
// getState has the fields of the text editors' state, so the shared toolbar and saving work,
// plus "sheet".
function spreadsheetEngine(window, api) {
	var native = window["native"];
	var engine = window["eoEngine"] = {};
	engine["takeImage"] = takeImage;
	// Co-editors' changes add no history point: messages count for the sheet's extent instead
	var coMessages = 0;
	coEditingCommands(engine, api, function () { changed = true; ++coMessages; }, true);
	colorSchemeCommands(engine, api, function () { changed = true; });
	engine["tick"] = runTimers;
	// Texts sdkjs puts into documents (table of contents, headers, placeholders), by their English text
	engine["setTranslations"] = function (map) {
		AscCommon.translateManager.init(map);
	};
	var PX_TO_MM = 25.4 / 96;
	// Empty columns and rows shown after the used ones, to type into
	var EXTRA_COLS = 10, EXTRA_ROWS = 50, MIN_COLS = 26, MIN_ROWS = 100;

	api.asc_SetSilentMode(false);
	AscCommon.History.TurnOnChanges();
	// The sheet shown, as the web editor's page shows it (others learn the selection's sheet from it)
	if (api.wb.wsActive === -1)
		api.wb.wsActive = api.wbModel.getActive();
	// Calculates the view: column widths, row heights, charts and other drawings
	api.asc_nativeCalculateFile();
	AscCommon.g_specialPasteHelper.Init(api);

	var resources = {
		"isResourcesObject": true,
		"fontsDirectory": native["GetFontsDirectory"](),
		"imagesDirectory": native["GetImagesPath"]()
	};

	function view() {
		return api.wb.getWorksheet();
	}

	function model() {
		return view().model;
	}

	// Boundaries of the columns and rows shown, in mm from the sheet's top left corner
	var geometry = null;
	var geometryKey = "";
	var geometryChanged = true;
	var content = null, lastContentKey = "";

	function updateGeometry() {
		var ws = view();
		// The content's extent (cells, drawings, ...), not the formatted columns and rows: files
		// from LibreOffice format all of them, which would make a sheet meters wide. Measuring it
		// reads all cells, so only after changes.
		var history = AscCommon.History, point = history.Points[history.Index];
		var contentKey = api.asc_getActiveWorksheetIndex() + ":" + history.Index + ":" + history.Points.length + ":" +
			(point ? point.Items.length : 0) + ":" + coMessages;
		if (contentKey !== lastContentKey) {
			lastContentKey = contentKey;
			content = ws.getMaxRowColWithData(true);
		}
		var active = model().selectionRange.activeCell;
		var colCount = Math.max(Math.max(content.col, active.col) + 1 + EXTRA_COLS, MIN_COLS);
		var rowCount = Math.max(Math.max(content.row, active.row) + 1 + EXTRA_ROWS, MIN_ROWS);
		var left0 = ws._getColLeft(0), top0 = ws._getRowTop(0);
		var cols = [], rows = [];
		for (var c = 0; c <= colCount; ++c)
			cols.push(Math.round((ws._getColLeft(c) - left0) * PX_TO_MM * 100) / 100);
		for (var r = 0; r <= rowCount; ++r)
			rows.push(Math.round((ws._getRowTop(r) - top0) * PX_TO_MM * 100) / 100);
		var key = api.asc_getActiveWorksheetIndex() + ":" + cols.join(",") + ";" + rows.join(",");
		if (key !== geometryKey) {
			geometryKey = key;
			geometry = { "cols": cols, "rows": rows };
			geometryChanged = true;
		}
	}
	updateGeometry();

	engine["tile"] = null;
	engine["getPageCount"] = function () { return 1; };
	engine["getPageWidth"] = function (page) { return page < 0 ? previews.size(-1 - page)[0] : geometry.cols[geometry.cols.length - 1]; };
	engine["getPageHeight"] = function (page) { return page < 0 ? previews.size(-1 - page)[1] : geometry.rows[geometry.rows.length - 1]; };
	engine["beginTile"] = function () {
		engine["tile"] = new AscCommon.CNativeGraphics();
	};

	// First column or row whose end is after position (mm)
	function indexAt(bounds, position) {
		var low = 0, high = bounds.length - 2;
		while (low < high) {
			var middle = (low + high) >> 1;
			if (bounds[middle + 1] <= position)
				low = middle + 1;
			else
				high = middle;
		}
		return low;
	}

	var previewKinds = {};
	var previews = previewCommands(engine, resources, previewKinds);

	// Cell styles as the web editor lists them (the document's own first, hidden ones not), by
	// their names; a built-in one the document changed as it has it
	function cellStyles() {
		var styles = api.wbModel.CellStyles, result = [];
		styles.CustomStyles.forEach(function (style) {
			if (!style.Hidden && null === style.BuiltinId)
				result.push({ name: style.Name, style: style });
		});
		styles.DefaultStyles.forEach(function (style) {
			if (!style.Hidden)
				result.push({ name: style.Name, style: styles.getCustomStyleByBuiltinId(style.BuiltinId) || style });
		});
		return result;
	}
	engine["getCellStyles"] = function () {
		return JSON.stringify(cellStyles().map(function (item) { return item.name; }));
	};
	engine["setCellStyle"] = edit(function (name) { api.asc_setCellStyle(name); });
	// Pictures of them (ids their names), as sdkjs draws them for the web editor (drawStyle of
	// cell/utils/utils.js, not exported): the fill, the name in the style's font and color
	// (16 pt at most) and the borders; through a printer, as sheet tiles are drawn. The names in
	// the language setStyleLabels gave ({name: label}).
	var styleLabels = {};
	engine["setStyleLabels"] = function (json) { styleLabels = JSON.parse(json); };
	var CELL_STYLE_WIDTH = 112, CELL_STYLE_HEIGHT = 36; // pixels
	function drawCellStyle(g, style, label) {
		var width = CELL_STYLE_WIDTH, height = CELL_STYLE_HEIGHT;
		g.BeginPage = g.EndPage = function () {};
		var printer = new AscCommonExcel.CPdfPrinter(api.wb.fmgrGraphics[3], api.wb.m_oFont.clone());
		printer.DocumentRenderer = g;
		if (style.ApplyFill) {
			var fill = style.getFill();
			if (fill)
				AscCommonExcel.drawFillCell(printer, g, fill, new AscCommon.asc_CRect(0, 0, width, height));
		}
		var format = style.getFont().clone();
		format.setSize(Math.min(format.getSize(), 16));
		var fragment = new AscCommonExcel.Fragment();
		fragment.setFragmentText(label);
		fragment.format = format;
		var flags = new AscCommonExcel.CellFlags();
		flags.textAlign = style.xfs.align && style.xfs.align.hor;
		var render = api.wb.stringRender;
		var metrics = render.measureString([fragment], flags, width);
		var align = render.getEffectiveAlign();
		var x = align === AscCommon.align_Center ? Asc.round(0.5 * (width - metrics.width)) :
			align === AscCommon.align_Right ? Asc.round(width - metrics.width - 4) : 4;
		var drawingCtx = render.drawingCtx;
		render.drawingCtx = printer;
		try {
			render.render(printer, x, Asc.round(0.5 * (height - metrics.height)), metrics.width, style.getFontColor() || new AscCommon.CColor(0, 0, 0));
		} finally {
			render.drawingCtx = drawingCtx;
		}
		if (style.ApplyBorder) {
			var borders = style.getBorder();
			[[borders.l, 0, 0, 0, height], [borders.b, 0, height - 1, width, height - 1],
				[borders.r, width - 1, height, width - 1, 0], [borders.t, width, 0, 0, 0]].forEach(function (line) {
				var border = line[0];
				if (!border || !(border.w > 0))
					return;
				printer.setStrokeStyle(border.getColorOrDefault());
				printer.setLineWidth(border.w);
				printer.setLineDash(border.getDashSegments());
				printer.beginPath();
				if (line[2] === line[4])
					printer.lineHor(line[1], line[2], line[3]);
				else
					printer.lineVer(line[1], line[2], line[4]);
				printer.stroke();
			});
		}
	}
	previewKinds["cellStyles"] = function () {
		// The printer's millimeters per pixel
		var mmPerPixel = 25.4 / (96 * api.asc_getZoom()) / AscCommon.AscBrowser.retinaPixelRatio;
		return cellStyles().map(function (item) {
			return {
				id: item.name, name: item.name, width: CELL_STYLE_WIDTH * mmPerPixel, height: CELL_STYLE_HEIGHT * mmPerPixel,
				draw: function (g) { drawCellStyle(g, item.style, styleLabels[item.name] || item.name); }
			};
		});
	};

	engine["drawTile"] = function (page, pageWidth, pageHeight, x, y, width, height) {
		if (page < 0)
			return previews.draw(-1 - page, pageWidth, pageHeight, x, y, width, height);
		var widthMm = engine["getPageWidth"](), heightMm = engine["getPageHeight"]();
		var mmPerPixel = widthMm / pageWidth;
		var g = engine["tile"];
		g.width = width;
		g.height = height;
		g.create(resources, width, height, width * mmPerPixel, height * mmPerPixel);
		g.CoordTransformOffset(-x, -y);
		g.transform(1, 0, 0, 1, 0, 0);
		g.b_color1(255, 255, 255, 255);
		g._s(); g._m(0, 0); g._l(widthMm, 0); g._l(widthMm, heightMm); g._l(0, heightMm); g._z(); g.df();

		// The cells under the tile, as a print page starting at the tile's first cell
		var cols = geometry.cols, rows = geometry.rows;
		var c1 = indexAt(cols, x * mmPerPixel), r1 = indexAt(rows, y * mmPerPixel);
		var c2 = indexAt(cols, (x + width) * mmPerPixel), r2 = indexAt(rows, (y + height) * mmPerPixel);

		var pageData = new AscCommonExcel.CPagePrint();
		pageData.pageRange = new Asc.Range(c1, r1, c2, r2);
		pageData.pageWidth = cols[c2 + 1] - cols[c1];
		pageData.pageHeight = rows[r2 + 1] - rows[r1];
		pageData.pageClipRectWidth = pageData.pageWidth / PX_TO_MM;
		pageData.pageClipRectHeight = pageData.pageHeight / PX_TO_MM;
		pageData.pageGridLines = api.asc_getSheetViewSettings().asc_getShowGridLines();
		pageData.scale = 1;
		pageData.indexWorksheet = api.asc_getActiveWorksheetIndex();

		// Print pages start at the page's origin: move it to the first cell. Text at an angle sets
		// the printer's transform (and resets it after): the graphics get that move too, the
		// printer keeps sdkjs' transform, which sdkjs reads back. Drawings set the sheet's own
		// places on the graphics.
		var left = cols[c1], top = rows[r1];
		g.transform(1, 0, 0, 1, left, top);
		g.BeginPage = g.EndPage = function () {};
		var printer = new AscCommonExcel.CPdfPrinter(api.wb.fmgrGraphics[3], api.wb.m_oFont.clone());
		printer.DocumentRenderer = g;
		printer.setTransform = function (sx, shy, shx, sy, tx, ty) {
			var m = this.Transform;
			m.sx = sx; m.shy = shy; m.shx = shx; m.sy = sy; m.tx = tx; m.ty = ty;
			this.InvertTransform = m.CreateDublicate();
			this.InvertTransform.Invert();
			g.transform(sx, shy, shx, sy, tx + left, ty + top);
			return this;
		};
		// The sheet, not a printed page: without its header and footer. Text at an angle is
		// clipped to its row across the screen's canvas, which the engine hasn't: across the page.
		var sheetView = view();
		var drawingCtx = sheetView.drawingCtx;
		sheetView.drawHeaderFooter = function () {};
		drawingCtx.getWidth = function () { return pageData.pageClipRectWidth; };
		try {
			sheetView.drawForPrint(printer, pageData, 0, [pageData]);
		} finally {
			delete sheetView.drawHeaderFooter;
			delete drawingCtx.getWidth;
		}

		g.Native["Destroy"]();
		engine["tile"] = null;
	};

	// ---------------------------------------------------------------------------------
	// State and commands

	// The sheet is drawn again (also when co-editing starts the engine again)
	var changed = true;

	// The active sheet's gridlines, and its pages' orientation and size (mm, portrait) for printing
	engine["getSheetSetup"] = function () {
		var setup = api.asc_getPageOptions(api.asc_getActiveWorksheetIndex()).asc_getPageSetup();
		return JSON.stringify({
			"gridlines": api.asc_getSheetViewSettings().asc_getShowGridLines(),
			"landscape": setup.asc_getOrientation() === Asc.c_oAscPageOrientation.PageLandscape,
			"width": setup.asc_getWidth(), "height": setup.asc_getHeight()
		});
	};
	engine["setGridlines"] = function (show) {
		api.asc_setDisplayGridlines(show);
		changed = true;
	};
	engine["setSheetPage"] = function (setup) {
		var index = api.asc_getActiveWorksheetIndex();
		if (setup["landscape"] !== undefined)
			api.asc_changePageOrient(!setup["landscape"], index);
		if (setup["width"] !== undefined)
			api.asc_changeDocSize(Math.min(setup["width"], setup["height"]), Math.max(setup["width"], setup["height"]), index);
	};
	var lastError = null;

	function sheetState() {
		var ws = view();
		var selection = ws.model.selectionRange;
		var range = selection.getLast();
		var active = selection.activeCell;
		var cell = ws.model.getRange3(active.row, active.col, active.row, active.col);
		var sheets = [];
		for (var i = 0; i < api.asc_getWorksheetsCount(); ++i)
			sheets.push({ "name": api.asc_getWorksheetName(i), "hidden": api.asc_isWorksheetHidden(i) });
		return {
			"c1": range.c1, "r1": range.r1, "c2": range.c2, "r2": range.r2,
			"col": active.col, "row": active.row,
			"name": cell.getName(),
			"text": cell.getValueForEdit() || "",
			"sheets": sheets,
			"active": api.asc_getActiveWorksheetIndex()
		};
	}

	// Reading aloud: the rows from r1 to r2 with text in the columns from c1 to c2, as it is shown
	// ([{row, cells: [{col, text}]}]); hidden rows and columns aren't read
	engine["speechRows"] = function (r1, r2, c1, c2) {
		var model = view().model, rows = [];
		for (var row = r1; row <= Math.min(r2, model.getRowsCount() - 1); row++) {
			if (model.getRowHidden(row))
				continue;
			var cells = [];
			for (var col = c1; col <= Math.min(c2, model.getColsCount() - 1); col++) {
				if (model.getColHidden(col))
					continue;
				model._getCellNoEmpty(row, col, function (cell) {
					var text = cell && !cell.isNullText() ? cell.getValue() : "";
					if (text.trim())
						cells.push({ "col": col, "text": text.trim() });
				});
			}
			if (cells.length)
				rows.push({ "row": row, "cells": cells });
		}
		return JSON.stringify(rows);
	};
	// What to read: {c1, r1, c2, r2, row}: the cells selected if there are several, or the
	// sheet's, and the row to start at
	engine["speechRange"] = function () {
		var model = view().model, selection = model.selectionRange;
		var range = selection.getLast(), active = selection.activeCell;
		// Below the last cells with content there may be some with format only (not too many looked at)
		var lastRow = model.getRowsCount() - 1, lastCol = model.getColsCount() - 1;
		for (var tries = 0; tries < 2000 && lastRow > 0 && engine["speechRows"](lastRow, lastRow, 0, lastCol) === "[]"; tries++)
			lastRow--;
		var several = !range.isOneCell();
		return JSON.stringify({
			"c1": several ? range.c1 : 0, "r1": several ? range.r1 : 0,
			"c2": several ? Math.min(range.c2, lastCol) : lastCol, "r2": several ? Math.min(range.r2, lastRow) : lastRow,
			"row": several ? range.r1 : active.row <= lastRow ? active.row : 0
		});
	};

	engine["getState"] = function () {
		updateGeometry();
		var ws = view();
		var active = ws.model.selectionRange.activeCell;
		var cell = ws.model.getRange3(active.row, active.col, active.row, active.col);
		var font = cell.getFont();
		var sheet = sheetState();
		if (geometryChanged)
			sheet["geometry"] = geometry;
		sheet["objects"] = drawingObjects();
		var frozen = ws.topLeftFrozenCell;
		sheet["frozenCol"] = frozen ? frozen.getCol0() : 0;
		sheet["frozenRow"] = frozen ? frozen.getRow0() : 0;
		sheet["warning"] = lastWarning;
		sheet["filter"] = filterState();
		addCellsState(sheet);
		lastWarning = null;
		// A chart, picture or shape is selected: formatting goes to its text, not to the cells
		var textPr = view().isSelectOnShape ? drawingController().getParagraphTextPr() || null : null;
		sheet["cellFormat"] = cellFormat(textPr);
		var state = {
			"cursor": null, "selection": [], "drawings": drawingStates(selectedDrawings(), drawingController()),
			"dirtyPages": changed ? { "0": true } : {},
			"layoutChanged": geometryChanged,
			"layoutPending": false,
			"currentPage": -1,
			"modified": api.asc_isDocumentModified() || !!engine["passwordChanged"],
			"error": lastError,
			"interface": {
				"Bold": textPr ? !!textPr.Bold : !!font.getBold(),
				"Italic": textPr ? !!textPr.Italic : !!font.getItalic(),
				"Underline": textPr ? !!textPr.Underline : font.getUnderline() !== Asc.EUnderline.underlineNone,
				"PrAlign": cell.getAlign().getAlignHorizontal(),
				"CanUndo": api.asc_getCanUndo(),
				"CanRedo": api.asc_getCanRedo()
			},
			"sheet": sheet,
			"search": search,
			"link": cellLink(),
			"chart": engine["chartState"](),
			"openUrl": openUrl,
			"coEditing": engine["coEditingState"]()
		};
		textState(state);
		changed = false;
		geometryChanged = false;
		lastError = null;
		openUrl = null;
		return JSON.stringify(state);
	};

	chartCommands(engine, api, {
		selectedDrawings: selectedDrawings,
		sheet: {
			// The selected cells, as a chart's range
			selectedRange: function () {
				var sheet = view().model;
				return AscCommon.parserHelp.get3DRef(sheet.getName(), sheet.selectionRange.getLast().getAbsName());
			},
			deselect: function () {
				drawingController().resetSelection();
				view().setSelectionShape(false);
			},
			select: function (drawing) {
				var controller = drawingController();
				controller.resetSelection();
				controller.selectObject(drawing, 0);
				view().setSelectionShape(true);
			}
		},
		insert: function (type) {
			// From the selected cells; for one cell, the table of filled cells around it, as in Excel
			var selected = view().model.selectionRange.getLast();
			if (selected.isOneCell()) {
				var around = view().model.autoFilters._getAdjacentCellsAF(selected);
				if (around && !around.isOneCell())
					view().setSelection(around);
			}
			var settings = api.asc_getChartSettings(true);
			settings.putType(type);
			api.asc_addChartDrawingObject(settings);
		},
		// One undo step, once the chart is locked
		action: function (change) {
			drawingController().checkSelectedObjectsAndCallback(change, [], false, AscDFH.historydescription_Spreadsheet_EditChart);
		},
		previews: previewKinds
	});
	["insertChart", "setChartType", "setChartElements", "setChartTitles", "setChartRange", "switchChartRowCol", "startChartRange", "endChartRange",
		"setChartStyle", "setChartLayout", "setChartAxis"].forEach(function (name) {
		engine[name] = edit(engine[name]);
	});
	engine["drawingColors"] = function () { return drawingColorsJson(selectedDrawings()); };

	// Comments on cells: [{id, text, user, time, quote, solved, replies, sheet, col, row}]. While
	// co-editing they are locked on the server first (sdkjs changes them when it answers, and the
	// sheet is drawn again then); without a session sdkjs' lock would wait for one.
	function noLock() { return !(window["eoCoState"] && window["eoCoState"].socket); }
	var commentUser = { "id": "", "name": "" };
	engine["setCommentUser"] = function (id, name) { commentUser = { "id": id, "name": name }; };
	function sheetComment(id) {
		for (var i = 0; i < api.wb.model.getWorksheetCount(); i++) {
			var found = api.wb.model.getWorksheet(i).aComments.filter(function (comment) { return comment.asc_getId() === id; })[0];
			if (found)
				return { sheet: i, comment: found };
		}
		return null;
	}
	engine["getComments"] = function () {
		var result = [];
		for (var i = 0; i < api.wb.model.getWorksheetCount(); i++) {
			api.wb.model.getWorksheet(i).aComments.forEach(function (comment) {
				var place = { "sheet": i, "col": comment.asc_getCol(), "row": comment.asc_getRow() };
				var json = commentJson(comment.asc_getId(), comment, place);
				json["quote"] = new Asc.Range(place["col"], place["row"], place["col"], place["row"]).getName();
				result.push(json);
			});
		}
		return JSON.stringify(result);
	};
	// On the active cell (one per cell)
	engine["addComment"] = edit(function (text) {
		var ws = view();
		var data = newCommentData(Asc.asc_CCommentData, commentUser, text);
		// A cell's comment, not the workbook's (only those are placed and saved)
		data.asc_putDocumentFlag(false);
		var cell = ws.model.selectionRange.activeCell;
		data.asc_putCol(cell.col);
		data.asc_putRow(cell.row);
		ws.cellCommentator.addComment(data, noLock());
	});
	// The comment's sheet becomes the active one
	function changeComment(id, change) {
		var found = sheetComment(id);
		if (!found)
			return;
		if (found.sheet !== api.wb.model.getActive())
			api.asc_showWorksheet(found.sheet);
		var data = found.comment.clone();
		change(data);
		view().cellCommentator.changeComment(id, data, false, false, noLock());
	}
	engine["replyComment"] = edit(function (id, text) {
		changeComment(id, function (data) { data.asc_addReply(newCommentData(Asc.asc_CCommentData, commentUser, text)); });
	});
	engine["resolveComment"] = edit(function (id, solved) {
		changeComment(id, function (data) { data.asc_putSolved(solved); });
	});
	engine["deleteComment"] = edit(function (id) {
		var found = sheetComment(id);
		if (!found)
			return;
		if (found.sheet !== api.wb.model.getActive())
			api.asc_showWorksheet(found.sheet);
		view().cellCommentator.removeComment(id, false, noLock());
	});
	engine["gotoComment"] = function (id) {
		var found = sheetComment(id);
		if (!found)
			return;
		if (found.sheet !== api.wb.model.getActive())
			engine["setActiveSheet"](found.sheet);
		engine["selectCells"](found.comment.asc_getCol(), found.comment.asc_getRow(), found.comment.asc_getCol(), found.comment.asc_getRow());
	};

	// Search in all sheets: find selects the next or previous matching cell
	var search = null;
	api.asc_registerCallback("asc_onSetSearchCurrent", function (index, count) {
		if (search) {
			search["current"] = index;
			search["count"] = count;
		}
	});
	api.asc_registerCallback("asc_onRenameCellTextEnd", function (found, replaced) {
		if (search)
			search["replaced"] = replaced;
	});
	function findOptions(text, matchCase, wholeCell, forward) {
		var options = new Asc.asc_CFindOptions();
		options.asc_setFindWhat(text);
		options.asc_setIsMatchCase(matchCase);
		options.asc_setIsWholeCell(wholeCell);
		options.asc_setScanForward(forward);
		options.asc_setScanOnOnlySheet(Asc.c_oAscSearchBy.Workbook);
		return options;
	}
	engine["find"] = edit(function (text, matchCase, wholeCell, forward) {
		search = { "count": 0, "current": -1, "replaced": -1 };
		// The result is the active cell's position here (NATIVE_EDITOR_ENJINE); the count is in the search engine
		api.asc_findText(findOptions(text, matchCase, wholeCell, forward));
		search["count"] = api.wb.SearchEngine.Count;
		if (!search["count"])
			search["current"] = -1;
	});
	// Replaces the current match and goes to the next one, or replaces all
	engine["replace"] = edit(function (text, replacement, matchCase, wholeCell, all) {
		if (!search)
			engine["find"](text, matchCase, wholeCell, true);
		var options = findOptions(text, matchCase, wholeCell, true);
		options.asc_setReplaceWith(replacement);
		options.asc_setIsReplaceAll(all);
		search["replaced"] = -1;
		api.asc_replaceText(options);
		if (all) {
			search["count"] = 0;
			search["current"] = -1;
		} else {
			engine["find"](text, matchCase, wholeCell, true);
		}
	});
	engine["endFind"] = function () {
		// asc_endFindText calls a workbook method that doesn't exist (sdkjs)
		api.wb.SearchEngine.Clear();
		search = null;
	};

	// The hyperlink in the active cell ({url, anchor}: a web address or a cell range)
	function cellLink() {
		var link = api.asc_getCellInfo().asc_getHyperlink();
		if (!link)
			return null;
		var isRange = link.asc_getType() === Asc.c_oAscHyperlinkType.RangeLink;
		return { "url": isRange ? "" : (link.asc_getHyperlinkUrl() || ""), "anchor": isRange ? (link.asc_getLocation() || "") : "" };
	}
	var openUrl = null;
	engine["followLink"] = edit(function () {
		var link = api.asc_getCellInfo().asc_getHyperlink();
		if (!link)
			return;
		if (link.asc_getType() === Asc.c_oAscHyperlinkType.RangeLink)
			api.asc_setWorksheetRange(link);
		else
			openUrl = link.asc_getHyperlinkUrl();
	});

	// Links on cells, as in documents (getLinkTarget)
	engine["getLinkTarget"] = function () {
		var info = api.asc_getCellInfo(), link = info.asc_getHyperlink();
		if (view().isSelectOnShape && !(link || api.asc_canAddShapeHyperlink()))
			return JSON.stringify(null);
		var text = view().isSelectOnShape ? null : info.asc_getText ? info.asc_getText() : "";
		if (text === undefined)
			text = "";
		var isRange = link && link.asc_getType() === Asc.c_oAscHyperlinkType.RangeLink;
		return JSON.stringify({ "url": link && !isRange ? link.asc_getHyperlinkUrl() || "" : "", "anchor": isRange ? link.asc_getLocation() || "" : "", "text": text, "exists": !!link });
	};
	engine["setLink"] = edit(function (url, text) {
		var link = new Asc.asc_CHyperlink();
		link.asc_setType(Asc.c_oAscHyperlinkType.WebLink);
		link.asc_setHyperlinkUrl(url);
		// null leaves the cell's value (a number stays one)
		link.asc_setText(text);
		api.asc_insertHyperlink(link);
	});
	engine["removeLink"] = edit(function () { api.asc_removeHyperlink(); });

	// The format of the selected cells goes to other ones
	engine["copyFormat"] = function () { api.checkFormatPainterData(); };
	engine["pasteFormat"] = edit(function () {
		var data = api.getFormatPainterData(), onShape = !!view().isSelectOnShape;
		if (!data || data.isDrawingData() !== onShape)
			return;
		if (onShape) {
			drawingController().pasteFormattingWithPoint(data.getDocData());
			return;
		}
		// Only while the brush is on the copied sheet is known
		api.getFormatPainter().putState(AscCommon.c_oAscFormatPainterState.kMultiple);
		try {
			view().applyFormatPainter();
		} finally {
			api.getFormatPainter().putState(AscCommon.c_oAscFormatPainterState.kOff);
		}
	});
	engine["changeCase"] = edit(function (type) { api.asc_ChangeTextCase(type); });

	// ---------------------------------------------------------------------------------
	// Sorting, filters and sums

	// Sorts the rows of the table around the active cell (or the selected cells) by its column
	engine["sortRows"] = edit(function (descending) {
		var expand = api.asc_sortCellsRangeExpand() !== Asc.c_oAscSelectionSortExpand.notExpandAndNotShowMessage;
		api.asc_sortColFilter(descending ? Asc.c_oAscSortOptions.Descending : Asc.c_oAscSortOptions.Ascending, "", undefined, undefined, expand);
	});

	// The filter the active cell is in: {id (null: the sheet's, else a table's), ref, colId}, or null
	function filterAtCell() {
		var model = view().model, active = model.selectionRange.activeCell, tables = model.TableParts || [];
		function at(id, ref) {
			return ref && ref.contains(active.col, active.row) ? { id: id, ref: ref, colId: active.col - ref.c1 } : null;
		}
		for (var i = 0; i < tables.length; ++i) {
			var found = tables[i].AutoFilter && at(i, tables[i].Ref);
			if (found)
				return found;
		}
		return model.AutoFilter ? at(null, model.AutoFilter.Ref) : null;
	}
	function filterOptions(filter) {
		return view().model.autoFilters.getAutoFiltersOptions(view().model, { id: filter.id, colId: filter.colId }, null, false);
	}
	// {here: whether the active cell is in a filter, active: whether one hides rows, ranges: each
	// filter's headings (row r, columns c1 to c2) and which of them hide rows (filtered, from 0)}
	function filterState() {
		var model = view().model, ranges = [];
		function add(filter, ref) {
			if (!filter || !ref)
				return;
			var filtered = [];
			(filter.FilterColumns || []).forEach(function (column) {
				if (column.isApplyAutoFilter())
					filtered.push(column.ColId);
			});
			ranges.push({ "r": ref.r1, "c1": ref.c1, "c2": ref.c2, "filtered": filtered });
		}
		add(model.AutoFilter, model.AutoFilter && model.AutoFilter.Ref);
		(model.TableParts || []).forEach(function (table) { add(table.AutoFilter, table.Ref); });
		return { "here": !!filterAtCell(), "active": ranges.some(function (range) { return range["filtered"].length > 0; }), "ranges": ranges };
	}
	// On or off for the table around the active cell
	engine["toggleFilter"] = edit(function () {
		var filter = filterAtCell();
		if (filter && filter.id !== null)
			api.asc_changeAutoFilter(view().model.TableParts[filter.id].DisplayName, Asc.c_oAscChangeFilterOptions.filter, false);
		else if (view().model.AutoFilter)
			api.asc_changeAutoFilter(null, Asc.c_oAscChangeFilterOptions.filter, false);
		else
			api.asc_addAutoFilter();
	});
	// The active column's values: {name, values: [{text, shown}]} or null without a filter there
	engine["getFilter"] = function () {
		var filter = filterAtCell();
		if (!filter)
			return JSON.stringify(null);
		var options = filterOptions(filter);
		var heading = view().model.getRange3(filter.ref.r1, filter.ref.c1 + filter.colId, filter.ref.r1, filter.ref.c1 + filter.colId);
		return JSON.stringify({
			"name": heading.getValueWithFormat(),
			"values": options.asc_getValues().map(function (value) { return { "text": value.asc_getText() || "", "shown": !!value.asc_getVisible() }; })
		});
	};
	// shown: for each value of getFilter whether its rows show
	engine["setFilter"] = edit(function (shown) {
		var filter = filterAtCell();
		if (!filter)
			return;
		var options = filterOptions(filter);
		options.asc_getValues().forEach(function (value, i) { value.asc_setVisible(!!shown[i]); });
		options.asc_getFilterObj().asc_setType(Asc.c_oAscAutoFilterTypes.Filters);
		api.asc_applyAutoFilter(options);
	});
	engine["clearFilter"] = edit(function () {
		api.asc_clearFilter();
	});

	// Filters by condition, lists for cells, formats by value, sparklines, pivot tables (cells.js)
	var addCellsState = window["eoCells"](engine, api, {
		view: view, edit: edit, warn: function (id) { lastWarning = id; }, colorHex: colorHex, ascColor: ascColor,
		filterAtCell: filterAtCell, filterOptions: filterOptions
	});

	// A sum (or another function of a range, by its English name): in an empty cell of the numbers
	// above it, or left of it; for several cells below or beside them, as the web editor
	engine["insertSum"] = edit(function (name) {
		var ws = view(), model = ws.model, selection = model.selectionRange.getLast(), active = model.selectionRange.activeCell;
		if (!selection.isOneCell()) {
			ws.autoCompleteFormula(name);
			return;
		}
		function isNumber(row, col) {
			var cell = model.getRange3(row, col, row, col);
			return cell.getType() === AscCommon.CellValueType.Number && cell.getValue() !== "";
		}
		var row = active.row - 1, col = active.col - 1, range = null;
		if (row >= 0 && isNumber(row, active.col)) {
			while (row > 0 && isNumber(row - 1, active.col))
				--row;
			range = new Asc.Range(active.col, row, active.col, active.row - 1);
		} else if (col >= 0 && isNumber(active.row, col)) {
			while (col > 0 && isNumber(active.row, col - 1))
				--col;
			range = new Asc.Range(col, active.row, active.col - 1, active.row);
		}
		if (!range) {
			lastWarning = 1; // not one of sdkjs' (negative) ids
			return;
		}
		var locale = AscCommonExcel.cFormulaFunctionToLocale;
		engine["setCellText"]("=" + (locale && locale[name] || name) + "(" + range.getName() + ")");
	});

	// What the selected cells add up to: {count, numbers, sum, average, min, max}, the last four as
	// text in the active cell's format ("" without several cells with numbers). sdkjs' own count,
	// which is only for browsers, where it takes very many cells in slices
	engine["selectionStats"] = function () {
		var ws = view(), selection = ws.model.selectionRange, isNative = window["NATIVE_EDITOR_ENJINE"], info = null;
		window["NATIVE_EDITOR_ENJINE"] = false;
		selection.getSize = function () { return 0; };
		try {
			ws.getSelectionMathInfo(function (result) { info = result; });
		} finally {
			window["NATIVE_EDITOR_ENJINE"] = isNative;
			delete selection.getSize;
		}
		var formatted = !!info && typeof info.sum === "string";
		return JSON.stringify({
			"count": info ? info.count : 0, "numbers": formatted ? info.countNumbers : 0,
			"sum": formatted ? info.sum : "", "average": formatted ? info.average : "",
			"min": formatted ? info.min : "", "max": formatted ? info.max : ""
		});
	};

	// As in documents: the sheet's geometry again
	engine["showAgain"] = function () {
		engine["finishComposingText"]();
		geometryChanged = true;
	};

	engine["reportError"] = function (e) {
		lastError = String(e) + (e && e.stack ? "\n" + e.stack : "");
	};

	// "" for none or automatic
	function colorHex(color) {
		if (!color || !color.asc_getR || color.asc_getAuto())
			return "";
		return [color.asc_getR(), color.asc_getG(), color.asc_getB()].map(function (v) { return ("0" + v.toString(16)).slice(-2); }).join("").toUpperCase();
	}

	// Format of the active cell, for the cell format panel; the font of a selected drawing's text (textPr)
	function cellFormat(textPr) {
		var info = api.asc_getCellInfo();
		var xfs = info.asc_getXfs();
		var border = xfs.getBorder ? xfs.getBorder() : null;
		var hasBorder = !!(border && ((border.b && border.b.s) || (border.t && border.t.s) || (border.l && border.l.s) || (border.r && border.r.s)));
		return {
			"numFormat": xfs.asc_getNumFormat() || "General",
			"numFormatType": xfs.asc_getNumFormatInfo() ? xfs.asc_getNumFormatInfo().asc_getType() : 0,
			"style": info.asc_getStyleName() || "",
			"fill": colorHex(xfs.asc_getFillColor()),
			"wrap": !!xfs.asc_getWrapText(),
			"merged": info.asc_getMerge() === Asc.c_oAscMergeOptions.Merge || info.asc_getMerge() === Asc.c_oAscMergeOptions.MergeCenter,
			"verticalAlign": xfs.asc_getVertAlign(),
			"angle": xfs.asc_getAngle() || 0,
			"rtl": xfs.asc_getReadingOrder() === Asc.c_oReadingOrderTypes.RTL,
			"border": hasBorder,
			"fontName": textPr ? themeFontName(api.wbModel.theme, textPr.FontFamily ? textPr.FontFamily.Name : "") : xfs.asc_getFontName() || "",
			"fontSize": textPr ? textPr.FontSize || 0 : xfs.asc_getFontSize() || 0,
			"strikeout": textPr ? !!textPr.Strikeout : !!xfs.asc_getFontStrikeout(),
			"color": textPr ? textPrColor(textPr) : colorHex(xfs.asc_getFontColor())
		};
	}

	function textPrColor(textPr) {
		var fill = textPr.Unifill && textPr.Unifill.fill;
		var rgba = fill && fill.color && fill.color.RGBA;
		if (!rgba)
			return "";
		return [rgba.R, rgba.G, rgba.B].map(function (v) { return ("0" + v.toString(16)).slice(-2); }).join("").toUpperCase();
	}

	// Commands that change cells redraw the sheet
	function edit(action) {
		return function () {
			var result = action.apply(null, arguments);
			changed = true;
			return result;
		};
	}

	// Selects the cells from (c1, r1) to (c2, r2); the active cell is (c1, r1)
	engine["selectCells"] = function (c1, r1, c2, r2) {
		if (view().isSelectOnShape) {
			drawingController().resetSelection();
			view().setSelectionShape(false);
		}
		var range = new Asc.Range(Math.min(c1, c2), Math.min(r1, r2), Math.max(c1, c2), Math.max(r1, r2));
		view().setSelection(range);
		var selection = view().model.selectionRange;
		selection.activeCell.col = c1;
		selection.activeCell.row = r1;
	};

	// Ctrl with the arrows: from the active cell (extend: from the selection's other corner, the active
	// cell staying) to where the filled cells end in a direction (-1, 0, 1), or over empty ones to the
	// next filled cell or the sheet's edge. Hidden rows and columns are passed over.
	engine["jumpSelection"] = function (dCol, dRow, extend) {
		var model = view().model, selection = model.selectionRange, range = selection.getLast();
		var active = selection.activeCell;
		var col = active.col, row = active.row;
		if (extend) {
			col = active.col === range.c1 ? range.c2 : range.c1;
			row = active.row === range.r1 ? range.r2 : range.r1;
		}
		var lastCol = AscCommon.gc_nMaxCol0, lastRow = AscCommon.gc_nMaxRow0;
		// Past the cells with content (or format) there is nothing to find
		var dataCols = model.getColsCount(), dataRows = model.getRowsCount();
		function filled(at) {
			var result = false;
			model._getCellNoEmpty(at.row, at.col, function (cell) { result = !!cell && !cell.isNullText(); });
			return result;
		}
		function next(at) {
			var to = { col: at.col, row: at.row };
			do {
				to = { col: to.col + dCol, row: to.row + dRow };
				if (to.col < 0 || to.row < 0 || to.col > lastCol || to.row > lastRow)
					return null;
			} while (dCol ? model.getColHidden(to.col) : model.getRowHidden(to.row));
			return to;
		}
		function noMore(at) { return (dCol > 0 && at.col >= dataCols) || (dRow > 0 && at.row >= dataRows); }
		var at = { col: col, row: row }, step = next(at);
		if (step && filled(at) && filled(step)) {
			while (step && filled(step)) {
				at = step;
				step = next(at);
			}
		} else if (step) {
			while (step && !filled(step) && !noMore(step)) {
				at = step;
				step = next(at);
			}
			if (step && filled(step))
				at = step;
			else
				at = { col: dCol > 0 ? lastCol : at.col, row: dRow > 0 ? lastRow : at.row };
		}
		if (extend)
			engine["selectCells"](active.col, active.row, at.col, at.row);
		else
			engine["selectCells"](at.col, at.row, at.col, at.row);
	};
	// Ctrl+End: the last cell of those with content
	engine["selectLastCell"] = function (extend) {
		var model = view().model, active = model.selectionRange.activeCell;
		var col = Math.max(0, model.getColsCount() - 1), row = Math.max(0, model.getRowsCount() - 1);
		if (extend)
			engine["selectCells"](active.col, active.row, col, row);
		else
			engine["selectCells"](col, row, col, row);
	};

	// The active cell's new content (text, number or formula), as typed into a cell
	engine["setCellText"] = edit(function (text) {
		var ws = view();
		// As the web editor, which opens no protected cell to type into it
		if (ws.isProtectActiveCell()) {
			api.sendEvent("asc_onError", Asc.c_oAscError.ID.ChangeOnProtectedSheet, Asc.c_oAscError.Level.NoCritical);
			return;
		}
		var active = ws.model.selectionRange.activeCell;
		var range = ws.model.getRange3(active.row, active.col, active.row, active.col);
		var fragment = new AscCommonExcel.Fragment();
		fragment.setFragmentText(engine["localFormula"](text));
		fragment.format = range.getFont().clone();
		if (engine["takesText"]([fragment]))
			ws._saveCellValueAfterEdit(range, [fragment], undefined, false, false);
	});

	engine["clearCells"] = edit(function () {
		api.asc_emptyCells(Asc.c_oAscCleanOptions.Text);
	});

	engine["setActiveSheet"] = edit(function (index) {
		api.asc_showWorksheet(index);
	});

	engine["setBold"] = edit(function (value) { api.asc_setCellBold(value); });
	engine["setItalic"] = edit(function (value) { api.asc_setCellItalic(value); });
	engine["setUnderline"] = edit(function (value) { api.asc_setCellUnderline(value); });
	// The same values as paragraph alignment (AscCommon.align_*)
	engine["setAlign"] = edit(function (value) { api.asc_setCellAlign(value); });
	engine["undo"] = edit(function () { api.asc_Undo(); });
	engine["redo"] = edit(function () { api.asc_Redo(); });

	// Clipboard: as for documents (see the text editors' copy)
	var clipboardFormat = AscCommon.c_oAscClipboardDataFormat;
	engine["copy"] = function () { return eoHtml.copy(api); };
	engine["cut"] = edit(function () { api.asc_SelectionCut(); });
	engine["paste"] = edit(function (text, internal, html, pictures) {
		if (internal)
			eoHtml.pasteInternal(api, internal, pictures);
		else if (!html || !eoHtml.paste(api, html, text, false))
			api.asc_PasteData(clipboardFormat.Text, text);
	});

	// ---------------------------------------------------------------------------------
	// Pictures, shapes and charts on the sheet (in sheet millimeters, as the sheet's geometry)

	function drawingController() {
		var objectRender = view().objectRender;
		// Hit testing needs a working canvas path (see createHitContext)
		if (objectRender.drawingDocument && !objectRender.drawingDocument.eoHitContext) {
			objectRender.drawingDocument.CanvasHitContext = createHitContext();
			objectRender.drawingDocument.eoHitContext = true;
			keepTextCursor(objectRender.drawingDocument);
		}
		return objectRender.controller;
	}

	// The text of a shape being edited: its cursor and selection, which the drawing document
	// would draw into the web editor's page, are kept for the state (see textState)
	var textCursor = null;
	var textSelection = [];
	function keepTextCursor(drawingDocument) {
		drawingDocument.UpdateTargetTransform = function (matrix) { this.TextMatrix = matrix; };
		drawingDocument.UpdateTarget = function (x, y) {
			textCursor = { x: x, y: y, matrix: this.TextMatrix ? this.TextMatrix.CreateDublicate() : null };
		};
		drawingDocument.TargetShow = drawingDocument.CheckTargetShow = function () {};
		drawingDocument.TargetStart = function () {};
		drawingDocument.TargetEnd = function () { textCursor = null; };
		drawingDocument.SelectEnabled = drawingDocument.SelectClear = drawingDocument.SelectShow = function () {};
		drawingDocument.AddPageSelection = function (page, x, y, w, h) {
			var matrix = this.TextMatrix, points = [];
			[[x, y], [x + w, y], [x + w, y + h], [x, y + h]].forEach(function (corner) {
				points.push(matrix ? matrix.TransformPointX(corner[0], corner[1]) : corner[0],
					matrix ? matrix.TransformPointY(corner[0], corner[1]) : corner[1]);
			});
			textSelection.push({ "page": 0, "points": points });
		};
	}
	function editedText() {
		return view().isSelectOnShape ? drawingController().getTargetDocContent() : null;
	}
	// The state's cursor ({page, x1, y1, x2, y2}) and selection, in sheet millimeters
	function textState(state) {
		var content = editedText();
		if (!content)
			return;
		var controller = drawingController(), drawingDocument = controller.drawingObjects.getDrawingDocument();
		textCursor = null;
		textSelection = [];
		controller.updateSelectionState();
		if (content.IsSelectionUse() && !content.IsSelectionEmpty()) {
			controller.drawTextSelection(0);
			state["selection"] = textSelection;
		} else if (textCursor) {
			var m = textCursor.matrix, height = drawingDocument.m_dTargetSize;
			var point = function (x, y) { return m ? [m.TransformPointX(x, y), m.TransformPointY(x, y)] : [x, y]; };
			var top = point(textCursor.x, textCursor.y), bottom = point(textCursor.x, textCursor.y + height);
			state["cursor"] = { "page": 0, "x1": top[0], "y1": top[1], "x2": bottom[0], "y2": bottom[1] };
		}
		// The shape's frame while its text is edited
		state["drawings"] = drawingStates(controller.getSelectedArray().map(function (drawing) { return { drawing: drawing, page: 0 }; }), controller);
	}

	function selectedDrawings() {
		var controller = drawingController();
		if (!view().isSelectOnShape || controller.getTargetDocContent())
			return [];
		return controller.getSelectedArray().map(function (drawing) { return { drawing: drawing, page: 0 }; });
	}

	// Frames of all drawings on the sheet, so the app knows which taps are for them
	function drawingObjects() {
		return view().objectRender.getDrawingObjects().filter(function (object) {
			return object.graphicObject && object.graphicObject.transform;
		}).map(function (object) {
			var drawing = object.graphicObject;
			return drawingFrame(drawing.transform, drawing.extX, drawing.extY);
		});
	}

	// Touch on drawings: as the mouse in sdkjs (select, move, resize, rotate). type: 0 down, 1 move, 2 up
	engine["mouseDrawing"] = function (type, x, y, clickCount, addToSelection) {
		var controller = drawingController();
		var e = mouseEvent(type, clickCount, addToSelection);
		if (type === 0)
			controller.onMouseDown(e, x, y);
		else if (type === 1)
			controller.onMouseMove(e, x, y);
		else
			controller.onMouseUp(e, x, y);
		view().setSelectionShape(controller.getSelectedArray().length > 0);
		if (type === 2)
			changed = true;
	};

	// At the active cell, at most 12 cm wide or high. Its size is given: sdkjs would read it from
	// the picture loaded in a browser, and fits it into the cells shown, which here are none
	engine["insertImage"] = edit(function (name, width, height) {
		preloadImage(api, name, width, height);
		var scale = Math.min(1, 120 / AscCommon.g_dKoef_pix_to_mm / Math.max(width, height));
		var sheet = view(), lastCol = sheet.getLastVisibleCol, lastRow = sheet.getLastVisibleRow;
		sheet.getLastVisibleCol = function () { return sheet.getFirstVisibleCol(true) + 100; };
		sheet.getLastVisibleRow = function () { return sheet.getFirstVisibleRow(true) + 300; };
		try {
			sheet.objectRender.addImageDrawingObject([name], {
				cell: sheet.model.selectionRange.activeCell, width: width * scale, height: height * scale
			});
		} finally {
			sheet.getLastVisibleCol = lastCol;
			sheet.getLastVisibleRow = lastRow;
		}
		runTimers(200);
		view().setSelectionShape(drawingController().getSelectedArray().length > 0);
	});

	engine["insertShape"] = edit(function (preset) {
		engine["finishComposingText"]();
		api.asc_addShapeOnSheet(preset);
		view().setSelectionShape(drawingController().getSelectedArray().length > 0);
	});
	// A text box at the active cell, taking the typing
	engine["insertTextBox"] = function () {
		engine["insertShape"]("textRect");
		drawingController().CreateDocContent();
	};

	// Typing into the text of the selected shape (see editedText), as in the other editors
	engine["keyDown"] = edit(function (keyCode, shift, ctrl, alt) {
		engine["finishComposingText"]();
		var e = new AscCommon.CKeyboardEvent();
		e.KeyCode = keyCode;
		e.ShiftKey = shift;
		e.CtrlKey = ctrl;
		e.AltKey = !!alt;
		view().objectRender.graphicObjectKeyDown(e);
		// Escape leaves the text, its shape stays selected
		view().setSelectionShape(drawingController().getSelectedArray().length > 0);
	});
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
	engine["enterText"] = edit(function (text) { drawingController().enterText(codePoints(text)); });
	// Text the keyboard is still composing (suggestions); replaced until it's committed
	var composing = false;
	// (The sheet's drawings take it, as WorkbookView gives it them; the API's methods do nothing here)
	engine["setComposingText"] = edit(function (text) {
		if (!composing) {
			view().objectRender.Begin_CompositeInput();
			composing = true;
		}
		view().objectRender.Replace_CompositeText(codePoints(text));
	});
	engine["finishComposingText"] = function () {
		if (composing)
			view().objectRender.End_CompositeInput();
		composing = false;
	};
	engine["commitText"] = edit(function (text) {
		if (composing) {
			view().objectRender.Replace_CompositeText(codePoints(text));
			engine["finishComposingText"]();
		} else {
			drawingController().enterText(codePoints(text));
		}
	});

	// The sheet is page 0
	inkCommands(engine, api, {
		controller: drawingController,
		remove: function (drawings) {
			var controller = drawingController();
			controller.checkObjectsAndCallback(function () { controller.removeAllInks(drawings); }, [], false,
				AscDFH.historydescription_RemoveAllInks, drawings);
			view().setSelectionShape(drawingController().getSelectedArray().length > 0);
		},
		changed: function () { changed = true; }
	});

	function applyShapeProperties(shapeProperties) {
		var properties = new Asc.asc_CImgProperty();
		properties.ShapeProperties = shapeProperties;
		api.asc_setGraphicObjectProps(properties);
	}

	engine["setShapeFill"] = edit(function (hex) {
		chartParts(selectedDrawings());
		applyShapeProperties(shapeFill(hex));
	});
	engine["setShapeOutline"] = edit(function (hex, width, dash) {
		chartParts(selectedDrawings());
		applyShapeProperties(shapeOutline(hex, width, dash));
	});
	engine["setTextVert"] = edit(function (vert) { applyShapeProperties(shapeTextVert(vert)); });
	engine["setChartPart"] = function (part) { chartPart = part; };
	engine["setShapeOpacity"] = edit(function (percent) {
		chartParts(selectedDrawings());
		applyShapeProperties(shapeOpacity(percent));
	});
	engine["setShapeShadow"] = edit(function (preset) { applyShapeProperties(shapeShadow(preset)); });
	// Fills of the selected shapes (target "shape", see ascFill)
	engine["getFillResources"] = fillResourcesJson;
	engine["setFill"] = edit(function (target, fill) {
		chartParts(selectedDrawings());
		var properties = new Asc.asc_CShapeProperty();
		properties.asc_putFill(ascFill(api, fill));
		if (fill["type"] === "picture" && fill["picture"]) {
			// A picture of the images directory: sdkjs would upload its name as a URL first
			// (sendImgUrls, to a document server) and apply it with the server's answer
			var imageProperties = new Asc.asc_CImgProperty();
			imageProperties.ShapeProperties = properties;
			view().objectRender.setGraphicObjectProps(imageProperties);
		} else {
			applyShapeProperties(properties);
		}
	});
	engine["getFill"] = function () {
		var selected = selectedDrawings();
		var drawing = selected.length ? selected[0].drawing : null;
		return JSON.stringify(drawing ? fillJson(fillOf(drawing)) : null);
	};
	// 0 to front, 1 forward, 2 to back, 3 backward (c_oAscDrawingLayerType)
	engine["arrange"] = edit(function (level) { api.asc_setSelectedDrawingObjectLayer(level); });
	engine["group"] = edit(function (group) {
		if (group)
			api.asc_groupGraphicsObjects();
		else
			api.asc_unGroupGraphicsObjects();
	});

	// The part of a picture that shows (pages.js)
	window["eoPictures"](engine, api, {
		selected: function () { return drawingController().getSelectedArray(); },
		action: function (change) {
			drawingController().checkSelectedObjectsAndCallback(change, [], false, AscDFH.historydescription_Spreadsheet_SetGraphicObjectsProps);
		}
	});
	engine["setCrop"] = edit(engine["setCrop"]);
	engine["alignDrawings"] = edit(engine["alignDrawings"]);
	// The tools of the app's side panels (tools.js)
	previewKinds["wordArt"] = function () { return window["eoTools"].wordArtPreviews(api); };
	window["eoTools"].sheets(engine, api, { view: view, edit: edit });

	engine["getImagesDirectory"] = function () { return native["GetImagesPath"](); };
	engine["pdfCommands"] = function () { return pdfCommands(api); };

	// ---------------------------------------------------------------------------------
	// Cell formatting (the selection)

	// sdkjs refuses some changes with an error event (shifting cells of a table, ...): reported once with the state
	var lastWarning = null;
	api.asc_registerCallback("asc_onError", function (id, level) {
		lastWarning = id;
	});

	function cellColor(hex) {
		return hex ? ascColor(hex) : null;
	}

	engine["setFontName"] = edit(function (name) { api.asc_setCellFontName(name); runTimers(200); });
	engine["setFontSize"] = edit(function (size) { api.asc_setCellFontSize(size); });
	engine["setStrikeout"] = edit(function (value) { api.asc_setCellStrikeout(value); });
	engine["setTextColor"] = edit(function (hex) { api.asc_setCellTextColor(ascColor(hex || "000000")); });
	engine["setCellFill"] = edit(function (hex) { api.asc_setCellBackgroundColor(cellColor(hex)); });
	// A number format code ("General", "0.00", "0.00%", "#,##0.00 [$€-407]", "dd.mm.yyyy", "@")
	engine["setNumberFormat"] = edit(function (format) { api.asc_setCellFormat(format); runTimers(200); });
	// A number format by Asc.c_oAscNumFormatType (0 general, 1 number, 4 currency, 5 date,
	// 7 time, 8 percent, 10 text), as sdkjs builds it for the document's locale
	engine["setNumberFormatType"] = edit(function (type) {
		var info = new Asc.asc_CFormatCellsInfo();
		info.asc_setType(type);
		info.asc_setDecimalPlaces(type === 1 || type === 4 || type === 8 ? 2 : 0);
		info.asc_setSeparator(type === 1);
		if (type === 4)
			info.asc_setSymbol(api.asc_getLocale ? api.asc_getLocale() : 1033);
		var formats = api.asc_getFormatCells(info);
		api.asc_setCellFormat(formats && formats.length ? formats[0] : "General");
		runTimers(200);
	});
	engine["changeDecimals"] = edit(function (more) {
		if (more)
			api.asc_increaseCellDigitNumbers();
		else
			api.asc_decreaseCellDigitNumbers();
	});
	// Borders of the selected cells: all, outer, inner, left, top, right, bottom or none
	engine["setBorders"] = edit(function (kind) {
		var o = Asc.c_oAscBorderOptions;
		var line = new Asc.asc_CBorder(Asc.c_oAscBorderStyles.Thin, rgbColor("000000"));
		var borders = [];
		if (kind === "all" || kind === "outer") {
			borders[o.Top] = borders[o.Right] = borders[o.Bottom] = borders[o.Left] = line;
		}
		if (kind === "all" || kind === "inner") {
			borders[o.InnerV] = borders[o.InnerH] = line;
		}
		// One side
		var sides = { "left": o.Left, "top": o.Top, "right": o.Right, "bottom": o.Bottom };
		if (sides[kind] !== undefined) {
			borders[sides[kind]] = line;
		}
		api.asc_setCellBorders(borders);
	});
	engine["setWrap"] = edit(function (value) { api.asc_setCellTextWrap(value); });
	// The text's angle in degrees: 0 horizontal, 45 and -45 tilted up and down, 90 rotated up,
	// -90 rotated down, 255 vertical (stacked letters)
	engine["setTextAngle"] = edit(function (angle) { api.asc_setCellAngle(angle); });
	// The cells' direction: right to left (true) or left to right
	engine["setRtl"] = edit(function (rtl) {
		api.asc_setCellReadingOrder(rtl ? Asc.c_oReadingOrderTypes.RTL : Asc.c_oReadingOrderTypes.LTR);
	});
	engine["setMerge"] = edit(function (value) {
		api.asc_mergeCells(value ? Asc.c_oAscMergeOptions.Merge : Asc.c_oAscMergeOptions.None);
	});
	// Asc.c_oAscVAlign: 0 bottom, 1 center, 4 top
	engine["setVerticalAlign"] = edit(function (value) { api.asc_setCellVertAlign(value); });

	// ---------------------------------------------------------------------------------
	// Rows, columns, sheets

	// Whole rows and columns are not widened to the merged cells they cross (onlyCells), as in Excel
	engine["selectRows"] = function (r1, r2) {
		engine["selectCells"](0, r1, 0, r2);
		view().setSelection(new Asc.Range(0, Math.min(r1, r2), AscCommon.gc_nMaxCol0, Math.max(r1, r2)), true);
	};
	engine["selectColumns"] = function (c1, c2) {
		engine["selectCells"](c1, 0, c1, 0);
		view().setSelection(new Asc.Range(Math.min(c1, c2), 0, Math.max(c1, c2), AscCommon.gc_nMaxRow0), true);
	};
	// Asc.c_oAscInsertOptions: 1 shift right, 2 shift down, 3 columns, 4 rows
	engine["insertCells"] = edit(function (option) { api.asc_insertCells(option); });
	// Asc.c_oAscDeleteOptions: 1 shift left, 2 shift up, 3 columns, 4 rows
	engine["deleteCells"] = edit(function (option) { api.asc_deleteCells(option); });
	engine["hideRows"] = edit(function (hide) { if (hide) api.asc_hideRows(); else api.asc_showRows(); });
	engine["hideColumns"] = edit(function (hide) { if (hide) api.asc_hideColumns(); else api.asc_showColumns(); });
	engine["autoFitColumns"] = edit(function () { api.asc_autoFitColumnWidth(); });
	// Width of the selected columns in mm (converted to Excel's character widths)
	engine["setColumnWidth"] = edit(function (mm) {
		var ws = view();
		var px = mm / PX_TO_MM;
		var chars = ws.model.colWidthToCharCount ? ws.model.colWidthToCharCount(px) : px / ws.maxDigitWidth;
		api.asc_setColumnWidth(Math.max(0.5, Math.min(255, chars)));
	});
	// Height of the selected rows in mm (as points)
	engine["setRowHeight"] = edit(function (mm) { api.asc_setRowHeight(Math.max(1, Math.min(409.5, mm * 72 / 25.4))); });
	// Frozen panes at the cell (col, row): rows above and columns left of it stay; 0, 0 unfreezes
	engine["freezePanes"] = edit(function (col, row) { view().freezePane(null, col, row); });
	// Fills the selection from its filled part, as dragging the fill handle does
	engine["fillSelection"] = edit(function () { api.asc_fillHandleDone(view().model.selectionRange.getLast().clone()); });

	// The first row (down) or column (right) of the selection copied to the others; the cell above or
	// to the left, for a single one
	engine["fillCells"] = edit(function (down) {
		api.asc_FillCells(down ? Asc.c_oAscFillType.fillDown : Asc.c_oAscFillType.fillRight);
	});
	// Today's date or the time in the active cell, as the document's language writes it
	engine["insertDate"] = edit(function (time) {
		var now = new Asc.cDate();
		engine["setCellText"](time ? now.getTimeString(api) : now.getDateString(api, true));
	});

	engine["addSheet"] = edit(function (name) { api.asc_addWorksheet(name); });
	engine["renameSheet"] = edit(function (name) { api.asc_renameWorksheet(name); });
	engine["deleteSheet"] = edit(function () { api.asc_deleteWorksheet([api.asc_getActiveWorksheetIndex()]); });
	// Moves the active sheet to before the sheet at index
	engine["moveSheet"] = edit(function (index) { api.asc_moveWorksheet(index, [api.asc_getActiveWorksheetIndex()]); });
	engine["hideSheet"] = edit(function () { api.asc_hideWorksheet([api.asc_getActiveWorksheetIndex()]); });
	engine["showSheet"] = edit(function (index) { api.asc_showWorksheet(index); });

	// Function names for formula autocomplete, sorted
	engine["getFunctions"] = function () {
		var names = [];
		api.asc_getFormulasInfo().forEach(function (group) {
			group.asc_getFormulasArray().forEach(function (formula) {
				names.push(api.asc_getFormulaLocaleName(formula.asc_getName()) || formula.asc_getName());
			});
		});
		names.sort();
		return JSON.stringify(names);
	};

	engine["getFonts"] = function () {
		var names = (AscFonts.g_font_infos || []).map(function (info) { return info.Name; });
		names.sort(function (a, b) { return a.localeCompare(b); });
		return JSON.stringify(names);
	};
	// Fonts the cells use
	engine["getDocumentFonts"] = function () {
		return JSON.stringify(documentFonts(api.wbModel.generateFontMap()));
	};
	engine["getStyles"] = function () { return "[]"; };

	// Saving (Document::Save)
	engine["beforeSave"] = function () {};
	engine["afterSave"] = function (success) {
		// savesCopy: see the text editors'
		if (success && !engine["savesCopy"]) {
			AscCommon.History.Reset_SavedIndex();
			engine["passwordChanged"] = false;
		}
	};
}
