// What pictures and the pages of text documents have beyond their text: the part of a picture that
// shows, the pages' color, borders and watermark, and places with a name for links. All of it is
// sdkjs' own; this file gives the app plain commands for it. It runs before engine.js, whose
// editors call these with what the commands share.

// Pictures, in all editors. shared:
//   selected(): the drawings selected, action(change): change with the drawings' lock, as one step
window["eoPictures"] = function (engine, api, shared) {
	// The one selected, if it is a picture and not a shape filled with one
	function selectedPicture() {
		var selected = shared.selected(), picture = selected.length === 1 ? selected[0] : null;
		var isPicture = picture && picture.getObjectType() === AscDFH.historyitem_type_ImageShape;
		return isPicture && picture.blipFill && picture.blipFill.RasterImageId ? picture : null;
	}
	// The part that shows, from 0 to 1 of the whole picture
	function shownPart(picture) {
		var rect = picture.blipFill.srcRect;
		function share(value, whole) { return value === null || value === undefined ? whole : value / 100; }
		return rect ? { "left": share(rect.l, 0), "top": share(rect.t, 0), "right": share(rect.r, 1), "bottom": share(rect.b, 1) }
			: { "left": 0, "top": 0, "right": 1, "bottom": 1 };
	}

	// how: "left", "center", "right", "top", "middle", "bottom", or "across" and "down" to leave the
	// same space between them. Several go by each other, one by the slide or the page's margins
	engine["alignDrawings"] = function (how) {
		var count = shared.selected().length, target = Asc.c_oAscObjectsAlignType;
		// sdkjs' c_oAscAlignShapeType
		var sides = { "left": 0, "right": 1, "top": 2, "bottom": 3, "center": 4, "middle": 5 };
		if (!count)
			return;
		if (api.asc_setSelectedDrawingObjectAlign) {
			// A sheet has no edges to go by
			if (how === "across" || how === "down") {
				if (count > 2)
					api[how === "across" ? "asc_DistributeSelectedDrawingObjectHor" : "asc_DistributeSelectedDrawingObjectVer"]();
			} else if (count > 1) {
				api.asc_setSelectedDrawingObjectAlign(sides[how]);
			}
			return;
		}
		var alone = shared.isPresentation ? target.Slide : target.Margin;
		if (how === "across")
			api.DistributeHorizontally(count > 2 ? target.Selected : alone);
		else if (how === "down")
			api.DistributeVertically(count > 2 ? target.Selected : alone);
		else
			api.put_ShapesAlign(sides[how], count > 1 ? target.Selected : alone);
		if (shared.changed)
			shared.changed();
	};

	// {image: its file in the images directory, left, top, right, bottom, width, height (mm, as shown)} or null
	engine["getCrop"] = function () {
		var picture = selectedPicture();
		return JSON.stringify(picture ? Object.assign({ "image": picture.blipFill.RasterImageId, "width": picture.extX, "height": picture.extY }, shownPart(picture)) : null);
	};
	// Shows another part of the picture, as large as it was: the picture gets smaller or larger, and
	// what still shows stays in its place
	engine["setCrop"] = function (left, top, right, bottom) {
		var picture = selectedPicture();
		if (!picture || right - left < 0.01 || bottom - top < 0.01)
			return;
		var before = shownPart(picture);
		shared.action(function () {
			AscFormat.CheckSpPrXfrm(picture);
			var frame = picture.spPr.xfrm;
			var wholeWidth = frame.extX / (before["right"] - before["left"]), wholeHeight = frame.extY / (before["bottom"] - before["top"]);
			var dx = (left - before["left"]) * wholeWidth, dy = (top - before["top"]) * wholeHeight;
			var rect = new AscFormat.CSrcRect();
			rect.setLTRB(left * 100, top * 100, right * 100, bottom * 100);
			picture.setSrcRect(rect);
			frame.setExtX((right - left) * wholeWidth);
			frame.setExtY((bottom - top) * wholeHeight);
			var parent = picture.parent;
			if (parent && parent.CheckWH) {
				if (!parent.IsInline())
					parent.Set_XY(parent.X + dx, parent.Y + dy, parent.Get_ParentParagraph(), picture.selectStartPage, true);
				parent.CheckWH();
			} else {
				frame.setOffX(frame.offX + dx);
				frame.setOffY(frame.offY + dy);
				if (picture.checkDrawingBaseCoords)
					picture.checkDrawingBaseCoords();
			}
		});
	};
};

// The pages of text documents. shared:
//   changed(): after what all pages show, ascColor("RRGGBB" or a theme's), link(): the one at the
//   cursor or in the selection, preloadImage(name, width, height): a picture's size in pixels for
//   sdkjs, headings(): the paragraphs of getOutline by their index
window["eoPages"] = function (engine, api, logicDocument, shared) {
	var SIDES = ["Left", "Top", "Right", "Bottom"], POINT = 25.4 / 72;

	function sections() {
		var info = logicDocument.SectionsInfo, result = [];
		for (var i = 0; i < info.GetCount(); i++)
			result.push(info.Get(i).SectPr);
		return result;
	}
	function hex(r, g, b) {
		return [r, g, b].map(function (value) { return ("0" + value.toString(16)).slice(-2); }).join("").toUpperCase();
	}
	// "" for none
	function ascHex(color) { return color && color.asc_getR ? hex(color.asc_getR(), color.asc_getG(), color.asc_getB()) : ""; }

	// {color ("" for none), border: {color, size (pt)} or null, watermark: {text, color,
	// opacity (0 to 1), diagonal, image: whether it is one} or null}
	engine["getPageLook"] = function () {
		var line = sections()[0].Get_Borders_Top(), mark = api.asc_GetWatermarkProps(), watermark = null;
		if (mark && mark.get_Type() !== Asc.c_oAscWatermarkType.None) {
			var textPr = mark.get_TextPr(), opacity = mark.get_Opacity();
			watermark = {
				"image": mark.get_Type() === Asc.c_oAscWatermarkType.Image, "text": mark.get_Text() || "", "diagonal": mark.get_IsDiagonal(),
				"color": textPr ? ascHex(textPr.get_Color()) : "", "opacity": typeof opacity === "number" ? opacity / 255 : 1
			};
		}
		return JSON.stringify({
			"color": ascHex(api.asc_getPageColor()),
			"border": line && line.Value !== AscWord.BorderType.none
				? { "color": hex(line.Color.r, line.Color.g, line.Color.b), "size": Math.round(line.Size / POINT * 4) / 4 } : null,
			"watermark": watermark
		});
	};
	// "RRGGBB", a theme's color or null
	engine["setPageColor"] = function (value) {
		api.asc_putPageColor(value ? shared.ascColor(value) : null);
		shared.changed();
	};
	// {color: "RRGGBB", size (pt)} around the pages of the whole document, or null for none
	engine["setPageBorder"] = function (border) {
		if (logicDocument.Document_Is_SelectionLocked(AscCommon.changestype_Document_SectPr))
			return;
		logicDocument.StartAction(AscDFH.historydescription_Document_SetSectionProps);
		sections().forEach(function (section) {
			SIDES.forEach(function (side) {
				var line = new AscWord.CBorder();
				if (border) {
					var rgb = parseInt(border["color"], 16);
					line.Color = new AscCommonWord.CDocumentColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
					line.Value = AscWord.BorderType.single;
					line.Size = border["size"] * POINT;
					line.Space = 24 * POINT;
				}
				section["Set_Borders_" + side](line);
			});
			// From the page's edges, as Word's
			section.SetBordersOffsetFrom(1);
			section.Set_Borders_Display(0);
		});
		logicDocument.Recalculate();
		logicDocument.UpdateInterface();
		logicDocument.FinalizeAction();
		shared.changed();
	};
	// {text, color, opacity (0 to 1), diagonal} or {image: the file's name, width, height (pixels),
	// opacity}, behind the text of all pages, or null for none
	engine["setWatermark"] = function (mark) {
		var props = new Asc.CAscWatermarkProperties();
		props.put_Api(api);
		if (mark && mark["image"]) {
			shared.preloadImage(mark["image"], mark["width"], mark["height"]);
			props.put_Type(Asc.c_oAscWatermarkType.Image);
			props.put_ImageUrl2(mark["image"]);
			// As wide as the text
			props.put_Scale(-1);
		} else if (mark) {
			var textPr = new Asc.CTextProp();
			textPr.put_FontFamily(new AscCommon.asc_CTextFontFamily({ Name: "Arial", Index: -1 }));
			// As large as fits
			textPr.put_FontSize(-1);
			textPr.put_Color(shared.ascColor(mark["color"]));
			textPr.put_Bold(false);
			textPr.put_Italic(false);
			textPr.put_Underline(false);
			textPr.put_Strikeout(false);
			props.put_Type(Asc.c_oAscWatermarkType.Text);
			props.put_Text(mark["text"]);
			props.put_TextPr(textPr);
			props.put_IsDiagonal(mark["diagonal"] !== false);
		}
		if (mark)
			props.put_Opacity(Math.round((mark["opacity"] === undefined ? 0.5 : mark["opacity"]) * 255));
		api.asc_SetWatermarkProps(props);
		shared.changed();
	};

	// ---------------------------------------------------------------------------------
	// Places in the document for links: bookmarks and headings

	function bookmarks() { return api.asc_GetBookmarksManager(); }
	engine["getBookmarks"] = function () {
		var all = bookmarks(), result = [];
		for (var i = 0; i < all.asc_GetCount(); i++) {
			var name = all.asc_GetName(i);
			// Not those programs make for themselves
			if (!all.asc_IsHiddenBookmark(name) && !all.asc_IsInternalUseBookmark(name))
				result.push(name);
		}
		return JSON.stringify(result);
	};
	// Whether a new one can have the name: letters, numbers and _, a letter first
	engine["canNameBookmark"] = function (name) { return !!bookmarks().asc_CheckNewBookmarkName(name) && !bookmarks().asc_HaveBookmark(name); };
	engine["addBookmark"] = function (name) {
		engine["finishComposingText"]();
		// sdkjs adds none for a selected picture or shape: it names the place it is at in the text
		var drawings = logicDocument.DrawingObjects, drawing = drawings.selectedObjects.length && !drawings.getTargetDocContent() && drawings.getMajorParaDrawing();
		if (drawing)
			drawing.GoToText(true);
		bookmarks().asc_AddBookmark(name);
	};
	engine["removeBookmark"] = function (name) { bookmarks().asc_RemoveBookmark(name); };
	engine["gotoBookmark"] = function (name) {
		bookmarks().asc_GoToBookmark(name);
		shared.changed();
	};
	// A link to a place: {bookmark: name}, {heading: its index in getOutline} or {} for the beginning.
	// text: what it shows; null keeps the selected one
	engine["setPlaceLink"] = function (place, text) {
		engine["finishComposingText"]();
		var link = shared.link();
		var isNew = !link, target = place["bookmark"] || "_top";
		if (isNew)
			link = new Asc.CHyperlinkProperty();
		link.put_Value(null);
		link.put_Text(!isNew && text === link.get_Text() ? null : text);
		if (place["heading"] !== undefined) {
			link.put_Bookmark(null);
			link.put_Heading(shared.headings()[place["heading"]]);
		} else {
			link.put_Heading(null);
			link.put_Bookmark(target);
		}
		if (isNew)
			api.add_Hyperlink(link);
		else
			api.change_Hyperlink(link);
		shared.changed();
	};
};
