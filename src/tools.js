// More of what sdkjs' editors can do, as named tools: the app's side panels list them by theme and
// run them with runTool(name, ...), instead of a command for each. What a tool found out, for the
// app to tell (how many rows it removed), is what takeToolResult() gives once; getToolStates() has
// the ones that are on or off. It runs before engine.js, whose editors call these with what the
// commands share.
window["eoTools"] = (function () {
	// Adds tools ({name: function}) to an engine; states() gives what is on, as {name: value}
	function publish(engine, tools, states, wrap) {
		var result = null;
		engine["runTool"] = function (name) {
			var tool = tools[name];
			if (!tool)
				throw new Error("There is no tool " + name);
			var given = tool.apply(null, Array.prototype.slice.call(arguments, 1));
			result = given === undefined ? null : given;
		};
		if (wrap)
			engine["runTool"] = wrap(engine["runTool"]);
		engine["takeToolResult"] = function () {
			var taken = result;
			result = null;
			return JSON.stringify(taken);
		};
		engine["getToolStates"] = function () { return JSON.stringify(states ? states() : {}); };
	}

	// The pictures of the WordArt styles ("Aa" in each): the previews of the kind "wordArt"
	function wordArtPreviews(api) {
		var manager = new AscCommon.TextArtPreviewManager();
		return manager.getStylesToApply().map(function (style, index) {
			return {
				id: String(index), name: String(index + 1), width: 30, height: 20,
				draw: function (g) {
					var shape = manager.getTAShape(), content = shape && shape.getDocContent();
					if (!content)
						return;
					var marks = api.ShowParaMarks;
					api.ShowParaMarks = false;
					content.SetApplyToAll(true);
					content.AddToParagraph(new AscCommonWord.ParaTextPr(style));
					content.SetApplyToAll(false);
					shape.recalculate();
					shape.recalcText();
					if (shape.bWordShape)
						shape.recalculateText();
					else
						shape.recalculate();
					// In the middle, as large as the tile
					var scale = Math.min(30 / shape.extX, 20 / shape.extY);
					g.SaveGrState();
					var transform = shape.transform, transformText = shape.transformText;
					var place = new AscCommon.CMatrix();
					place.Scale(scale, scale);
					place.Translate((30 - shape.extX * scale) / 2, (20 - shape.extY * scale) / 2);
					try {
						shape.transform = transform.CreateDublicate();
						AscCommon.global_MatrixTransformer.MultiplyAppend(shape.transform, place);
						if (transformText) {
							shape.transformText = transformText.CreateDublicate();
							AscCommon.global_MatrixTransformer.MultiplyAppend(shape.transformText, place);
						}
						shape.draw(g);
					} finally {
						shape.transform = transform;
						shape.transformText = transformText;
						api.ShowParaMarks = marks;
						g.RestoreGrState();
					}
				}
			};
		});
	}

	// What shapes are joined with (AscCommon.PathBoolean), which the web editor loads as a script of
	// its own: read once some are
	function loadPaths() {
		if (AscCommon["PathBoolean"])
			return;
		var bytes = window["native"]["GetFileBinary"](window["native"]["GetFontsDirectory"]() + "/Drawings/path-boolean-min.js");
		var text = "";
		for (var i = 0; bytes && i < bytes.length; i += 8192)
			text += String.fromCharCode.apply(null, bytes.subarray(i, i + 8192));
		new Function(text)();
	}

	// Another shape for the selected ones, their union and difference, and where their text goes:
	// the same in all editors but for how their api calls it
	function drawingTools(tools, api, commands) {
		// A WordArt text with a style of the previews "wordArt"
		tools["wordArt"] = function (style) { commands.wordArt(style); };
		// preset: as insertShape's
		tools["changeShape"] = function (preset) { commands.changeShape(preset); };
		// how: unite, intersect, subtract, exclude, divide. The first one selected gives its format
		tools["mergeShapes"] = function (how) {
			loadPaths();
			if (!api.asc_canMergeSelectedShapes(how))
				return false;
			api.asc_mergeSelectedShapesAction(how);
			return true;
		};
		// The text's place in the shape: top, middle, bottom
		tools["shapeTextPlace"] = function (place) {
			var places = { "top": Asc.c_oAscVAlign.Top, "middle": Asc.c_oAscVAlign.Center, "bottom": Asc.c_oAscVAlign.Bottom };
			commands.textPlace(places[place]);
		};
	}

	// Title, author and the rest of what a file tells about itself
	var PROPERTIES = ["Title", "Subject", "Creator", "Keywords", "Category", "Description"];
	function propertyTools(engine, tools, api) {
		// {title, subject, creator, keywords, category, description}
		engine["getProperties"] = function () {
			var core = api.getInternalCoreProps ? api.getInternalCoreProps() : null, properties = {};
			PROPERTIES.forEach(function (name) {
				properties[name.toLowerCase()] = core && core["asc_get" + name]() || "";
			});
			return JSON.stringify(properties);
		};
		tools["setProperties"] = function (properties) {
			var core = api.getInternalCoreProps();
			if (!core)
				return;
			var changed = core.copy();
			PROPERTIES.forEach(function (name) {
				var value = properties[name.toLowerCase()];
				if (value !== undefined)
					changed["asc_put" + name](value);
			});
			api.asc_setCoreProps(changed);
		};
	}

	// ---------------------------------------------------------------------------------
	// Text documents. shared:
	//   changed(): draw all pages again, table(change): changes the table's properties,
	//   drawing(action): an action on the selected drawings, headings(): the headings' paragraphs
	function documents(engine, api, logicDocument, shared) {
		var tools = {};
		// Tools that can change the text anywhere: all pages are drawn again
		function tool(name, action) {
			tools[name] = function () {
				var result = action.apply(null, arguments);
				shared.changed();
				return result;
			};
		}

		// A large first letter in the text ("text") or in the margin ("margin"), or none ("")
		tool("dropCap", function (where) {
			var frame = dropCapFrame();
			if (frame)
				api.removeDropcap(true);
			if (where)
				api.asc_addDropCap(where === "text");
		});
		function dropCapFrame() {
			// The letter is a paragraph of its own before the one it starts
			function frameOf(paragraph) {
				var frame = paragraph && paragraph.IsParagraph && paragraph.IsParagraph() ? paragraph.GetFramePr() : null;
				return frame && frame.DropCap ? frame : null;
			}
			var paragraph = logicDocument.GetCurrentParagraph();
			return paragraph ? frameOf(paragraph) || frameOf(paragraph.Get_DocumentPrev()) : null;
		}

		// "text" or "margin" drop caps want a paragraph with text; the space between the letters in
		// mm (0 as usual) and two lines through the text
		tool("letterSpacing", function (mm) { api.put_TextPrSpacing(mm); });
		tool("doubleStrikeout", function (on) { api.put_TextPrDStrikeout(on); });

		// Lines around the paragraphs: sides of "left", "top", "right", "bottom", "between"; the
		// others go. size in points
		tool("paragraphBorders", function (sides, hex, size) {
			var borders = {};
			["Left", "Top", "Right", "Bottom", "Between"].forEach(function (side) {
				var on = sides.indexOf(side.toLowerCase()) >= 0, border = new Asc.asc_CTextBorder();
				if (on) {
					border.asc_putColor(shared.ascColor(hex || "000000"));
					border.asc_putSize((size || 0.5) * AscCommonWord.g_dKoef_pt_to_mm);
					border.asc_putSpace(side === "Left" || side === "Right" ? 4 * AscCommonWord.g_dKoef_pt_to_mm : AscCommonWord.g_dKoef_pt_to_mm);
				} else {
					border.asc_putValue(AscWord.BorderType.none);
				}
				borders[side] = border;
			});
			api.put_Borders(borders);
		});

		tool("blankPage", function () { api.asc_AddBlankPage(); });
		tool("pageCount", function () { api.asc_AddPageCount(); });
		// Lines numbered along the margin, of the whole document
		tool("lineNumbers", function (on) {
			api.asc_SetLineNumbersProps(Asc.c_oAscSectionApplyType.All, on ? new Asc.CSectionLnNumType(1) : null);
		});
		tool("hyphenation", function (on) { api.asc_setAutoHyphenation(on); });
		// The marks of paragraphs, tabs and spaces
		tool("marks", function (on) { api.put_ShowParaMarks(on); });

		// Boxes to tick, lists to choose from, dates and places to write in, as in Word's forms
		tool("checkBox", function () { api.asc_AddContentControlCheckBox(); });
		tool("dropDown", function (choices) {
			var properties = new AscWord.CSdtComboBoxPr();
			choices.forEach(function (choice) { properties.AddItem(choice, choice); });
			api.asc_AddContentControlList(false, properties);
		});
		tool("datePicker", function () { api.asc_AddContentControlDatePicker(); });
		tool("textField", function () { api.asc_AddContentControl(Asc.c_oAscSdtLevelType.Inline); });

		// The selected paragraphs as a table's rows, their cells apart by "tab", "comma" or "semicolon"
		// (whichever they have, without one); false when nothing is selected
		tool("textToTable", function (separator) {
			if (!logicDocument.IsTextSelectionUse() || logicDocument.GetSelectedText(false).trim() === "")
				return false;
			var properties = api.asc_PreConvertTextToTable();
			if (separator) {
				var code = { "comma": 0x2C, "semicolon": 0x3B }[separator];
				properties.put_SeparatorType(code ? Asc.c_oAscTextToTableSeparator.Symbol : Asc.c_oAscTextToTableSeparator.Tab);
				if (code)
					properties.put_Separator(code);
				properties = api.asc_PreConvertTextToTable(properties);
			}
			properties.put_AutoFitType(Asc.c_oAscTextToTableAutoFitType.Window);
			api.asc_ConvertTextToTable(properties);
			return true;
		});
		// The table as text: its cells apart by "tab", "paragraph" or a character
		tool("tableToText", function (separator) {
			var types = Asc.c_oAscTextToTableSeparator;
			if (separator === "tab" || separator === "paragraph")
				api.asc_ConvertTableToText(separator === "tab" ? types.Tab : types.Paragraph, undefined, true);
			else
				api.asc_ConvertTableToText(types.Symbol, separator.charCodeAt(0), true);
		});
		// A formula for the table's cell, as "=SUM(ABOVE)"
		tool("tableFormula", function (formula) { api.asc_AddTableFormula(formula); });
		// Where the cells' text goes ("top", "middle", "bottom"), the table's place between the
		// margins (0 left, 1 center, 2 right) and its text's direction (0, 90 or -90 degrees)
		tool("cellPlace", function (place) {
			shared.table(function (properties) { properties.put_CellsVAlign({ "top": 0, "middle": 1, "bottom": 2 }[place]); });
		});
		tool("tablePlace", function (place) {
			shared.table(function (properties) { properties.put_TableAlignment(place); });
		});
		tool("cellTextTurn", function (degrees) {
			var directions = Asc.c_oAscCellTextDirection;
			var direction = degrees === 90 ? directions.BTLR : degrees === -90 ? directions.TBRL : directions.LRTB;
			shared.table(function (properties) { properties.put_CellsTextDirection(direction); });
		});

		// A list of the figures, tables or equations with a caption that starts with label
		tool("captionList", function (label) {
			var properties = new Asc.CTableOfContentsPr();
			properties.put_Caption(label);
			properties.put_StylesType(Asc.c_oAscTOFStylesType.Current);
			api.asc_AddTableOfFigures(properties);
		});
		// The headings, for the text of one or the page it is on, kept up to date by updateFields
		engine["getHeadings"] = function () {
			return JSON.stringify(shared.headings().map(function (paragraph) { return paragraph.GetText().trim(); }));
		};
		tool("crossReference", function (heading, what) {
			var paragraph = shared.headings()[heading];
			if (!paragraph)
				return;
			var types = Asc.c_oAscDocumentRefenceToType;
			api.asc_AddCrossRefToParagraph(paragraph, what === "page" ? types.PageNum : types.Text, true, false);
		});
		tool("updateFields", function () { api.asc_UpdateFields(false); });

		// The same letter for a list of people. What changes in each is a field of the text, by the name
		// of the list's column; the names used, in their order
		tool("listField", function (name) { logicDocument.Add_MailMergeField(name); });
		function listFields() {
			var fields = logicDocument.FieldsManager.m_oMailMergeFields;
			return Object.keys(fields).filter(function (name) {
				return fields[name].some(function (field) { return field.IsUseInDocument(); });
			});
		}
		engine["getListFields"] = function () { return JSON.stringify(listFields()); };

		// The document once for each row ({name: text}), each from a new page. Only to write a copy of
		// it: leaveLetters goes back to the letter. False when nothing would change in them
		tool("lettersFor", function (rows) {
			if (!rows.length || !listFields().length || logicDocument.IsSelectionLocked(AscCommon.changestype_Document_Content))
				return false;
			var manager = logicDocument.FieldsManager, letter = logicDocument.Content.slice();
			function sectionOf(element) { return element.Get_SectionPr ? element.Get_SectionPr() : null; }
			function copyOf(section, type) {
				var copy = new AscWord.SectPr(logicDocument);
				// Its header and footer are the ones of the section before
				copy.Copy(section, false);
				if (type !== undefined)
					copy.Set_Type(type);
				return copy;
			}
			// A paragraph can begin a page; a table can't, and pages of several kinds end with theirs
			var hasSections = !letter[0].IsParagraph() || letter.some(sectionOf);
			logicDocument.RemoveSelection();
			logicDocument.StartAction(AscDFH.historydescription_Document_AddMailMergeField);
			// Also for paragraphs that aren't in the document yet
			logicDocument.ForceCopySectPr = true;
			for (var index = 1; index < rows.length; index++) {
				// The fields of these copies, not those of the letter
				logicDocument.FieldsManager = new manager.constructor();
				var copies = letter.map(function (element) {
					var copy = element.Copy(logicDocument, logicDocument.DrawingDocument), section = sectionOf(element);
					if (section)
						copy.Set_SectionPr(copyOf(section), false);
					return copy;
				});
				if (hasSections) {
					var last = new AscWord.Paragraph();
					last.Set_SectionPr(copyOf(logicDocument.SectPr, Asc.c_oAscSectionBreakType.NextPage), false);
					copies.unshift(last);
				} else {
					copies[0].Set_PageBreakBefore(true);
				}
				copies.forEach(function (copy) { logicDocument.AddToContent(logicDocument.Content.length, copy, false); });
				logicDocument.FieldsManager.Replace_MailMergeFields(rows[index]);
			}
			logicDocument.ForceCopySectPr = false;
			logicDocument.FieldsManager = manager;
			manager.Replace_MailMergeFields(rows[0]);
			logicDocument.MoveCursorToStartPos(false);
			logicDocument.Recalculate();
			logicDocument.FinalizeAction();
			return true;
		});
		engine["leaveLetters"] = function () {
			engine["undo"]();
			AscCommon.History.ClearRedo();
		};

		// Citations and references: fields and sources as Word has them, so that it can go on with
		// them. The sources are kept as their XML, which the app reads and writes.
		// sdkjs' CustomXmlContent writes text without escaping &, < and > and unescapes &amp; in getText:
		// wrapped so both the saved .docx and getSources() stay valid XML.
		if (AscWord.CustomXmlCreateContent && !AscWord.CustomXmlCreateContent.eoWrapped) {
			var createXmlContent = AscWord.CustomXmlCreateContent;
			var wrappedCreateXml = function (strXml, xml) {
				var safeInput = typeof strXml === "string"
					? strXml.replace(/&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)/g, "&amp;")
					: strXml;
				var root = createXmlContent(safeInput, xml);
				var rawBuffer = root.getBuffer;
				root.getBuffer = function (isOnlyInner) {
					var saved = [];
					(function escapeNodes(node) {
						if (node.text) {
							saved.push([node, node.text]);
							node.text = String(node.text).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
						}
						for (var i = 0; node.childNodes && i < node.childNodes.length; ++i)
							escapeNodes(node.childNodes[i]);
					})(this);
					try {
						return rawBuffer.call(this, isOnlyInner);
					} finally {
						for (var j = 0; j < saved.length; ++j)
							saved[j][0].text = saved[j][1];
					}
				};
				root.getStringFromBuffer = function (isOnlyInner) {
					var bytes = this.getBuffer(isOnlyInner).GetData();
					var out = "", idx = 0, len = bytes.length;
					while (idx < len) {
						var u0 = bytes[idx++];
						if (!(u0 & 128)) { out += String.fromCharCode(u0); continue; }
						var u1 = bytes[idx++] & 63;
						if ((u0 & 224) === 192) { out += String.fromCharCode((u0 & 31) << 6 | u1); continue; }
						var u2 = bytes[idx++] & 63;
						u0 = (u0 & 240) === 224 ? ((u0 & 15) << 12 | u1 << 6 | u2) : ((u0 & 7) << 18 | u1 << 12 | u2 << 6 | bytes[idx++] & 63);
						if (u0 < 65536) out += String.fromCharCode(u0);
						else { var ch = u0 - 65536; out += String.fromCharCode(55296 | ch >> 10, 56320 | ch & 1023); }
					}
					return out.replace(/&quot;/g, "\"");
				};
				return root;
			};
			wrappedCreateXml.eoWrapped = true;
			AscWord.CustomXmlCreateContent = wrappedCreateXml;
		}
		var SOURCES = "http://schemas.openxmlformats.org/officeDocument/2006/bibliography";
		function sources() { return logicDocument.getCustomXmlManager().getXmlByNamespace(SOURCES)[0]; }
		function fieldsOf(kind) {
			return logicDocument.GetAllFields(false).filter(function (field) {
				return field instanceof AscWord.CComplexField && field.HaveValuePart() && kind.test(field.GetInstructionLine());
			});
		}
		var CITATION = /^\s*CITATION\s+(\S+)/i;
		engine["getSources"] = function () {
			var part = sources();
			return part ? part.getText() : "";
		};
		tool("keepSources", function (xml) {
			logicDocument.StartAction(AscDFH.historydescription_Document_AddAddinField);
			keepSources(xml);
			logicDocument.FinalizeAction();
		});
		function keepSources(xml) {
			var manager = logicDocument.getCustomXmlManager(), before = sources();
			if (before && before.getText() === xml)
				return;
			if (before)
				manager.deleteExactXml(before.itemId, null);
			manager.createCustomXml(xml, [SOURCES]);
		}
		// Which sources are cited, in their order: [{tag, pages}]
		engine["getCitations"] = function () {
			return JSON.stringify(fieldsOf(CITATION).map(function (field) {
				var line = field.GetInstructionLine(), pages = /\\p\s+("([^"]*)"|\S+)/.exec(line);
				return { "tag": CITATION.exec(line)[1], "pages": pages ? (pages[2] !== undefined ? pages[2] : pages[1]) : "" };
			}));
		};
		// Cites the source of the tag at the cursor with the text, from the pages; xml: the sources with it
		tool("cite", function (tag, text, pages, xml) {
			if (logicDocument.IsSelectionLocked(AscCommon.changestype_Paragraph_Content))
				return;
			logicDocument.StartAction(AscDFH.historydescription_Document_AddAddinField);
			logicDocument.RemoveSelection();
			keepSources(xml);
			var field = logicDocument.AddFieldWithInstruction(" CITATION " + tag + (pages ? " \\p \"" + pages.replace(/"/g, "") + "\"" : "") + " ", logicDocument.GetDirectTextPr());
			if (field)
				write(field, text);
			logicDocument.Recalculate();
			logicDocument.FinalizeAction();
		});
		function write(field, text) {
			field.SelectFieldValue();
			logicDocument.AddText(text);
			// What is typed next isn't of the citation
			field.MoveCursorOutsideElement(false);
		}
		// The citations as they are now, in their order, and the list of references ([[{text, italic}]])
		// where it is; without one, a new one after the title given, at the cursor
		tool("renewReferences", function (texts, references, title) {
			if (logicDocument.IsSelectionLocked(AscCommon.changestype_Document_Content))
				return;
			logicDocument.StartAction(AscDFH.historydescription_Document_AddAddinField);
			var place = logicDocument.SaveDocumentState();
			fieldsOf(CITATION).forEach(function (field, index) {
				if (texts[index] !== undefined && field.GetFieldValueText() !== texts[index]) {
					field.SelectFieldValue();
					logicDocument.Remove(1, false, false, true);
					write(field, texts[index]);
				}
			});
			logicDocument.LoadDocumentState(place);
			var list = fieldsOf(/^\s*BIBLIOGRAPHY\b/i)[0];
			if (!list && title) {
				logicDocument.RemoveSelection();
				if (!logicDocument.GetCurrentParagraph().IsEmpty())
					logicDocument.AddNewParagraph();
				logicDocument.AddText(title);
				logicDocument.SetParagraphStyle("Heading 1");
				logicDocument.AddNewParagraph();
				logicDocument.SetParagraphStyle("Normal");
				list = logicDocument.AddFieldWithInstruction(" BIBLIOGRAPHY ");
			}
			if (list && references.length)
				writeReferences(list, references);
			logicDocument.Recalculate();
			logicDocument.FinalizeAction();
		});
		// As sdkjs fills a table of contents
		function writeReferences(list, references) {
			var content = new AscCommonWord.CSelectedContent();
			references.forEach(function (pieces) {
				var paragraph = new AscWord.Paragraph();
				paragraph.Set_Ind({ Left: 12.7, FirstLine: -12.7 }, false);
				pieces.forEach(function (piece, index) {
					var run = new AscWord.Run(paragraph, false);
					run.AddText(piece["text"]);
					if (piece["italic"])
						run.SetItalic(true);
					paragraph.AddToContent(index, run);
				});
				content.Add(new AscCommonWord.CSelectedElement(paragraph, true));
			});
			list.SelectFieldValue();
			logicDocument.ConcatParagraphsOnRemove = true;
			logicDocument.Remove(1, false, false, true);
			logicDocument.ConcatParagraphsOnRemove = false;
			var target = list.GetBeginChar().GetRun().GetParagraph();
			var anchor = { Paragraph: target, ContentPos: target.Get_ParaContentPos(false, false) };
			target.Check_NearestPos(anchor);
			content.Insert(anchor);
			logicDocument.RemoveSelection();
		}

		tool("removeComments", function () { api.asc_RemoveAllComments(false, false); });
		tool("resolveComments", function () { api.asc_ResolveAllComments(false, false); });

		drawingTools(tools, api, {
			wordArt: function (style) { api.AddTextArt(style); shared.changed(); },
			changeShape: function (preset) { shared.drawing(function () { api.ChangeShapeType(preset); }); },
			textPlace: function (place) {
				var properties = new Asc.asc_CImgProperty();
				properties.put_VerticalTextAlign(place);
				shared.drawing(function () { api.ImgApply(properties); });
			}
		});
		propertyTools(engine, tools, api);

		publish(engine, tools, function () {
			var textProperties = logicDocument.GetCalculatedTextPr();
			var frame = dropCapFrame();
			var table = shared.selectedTable();
			return {
				"dropCap": frame ? (frame.DropCap === Asc.c_oAscDropCap.Margin ? "margin" : "text") : "",
				"letterSpacing": textProperties && textProperties.Spacing || 0,
				"doubleStrikeout": !!(textProperties && textProperties.DStrikeout),
				"lineNumbers": !!api.asc_GetLineNumbersProps(),
				"hyphenation": api.asc_isAutoHyphenation(),
				"marks": !!api.ShowParaMarks,
				"cellPlace": table ? (["top", "middle", "bottom"][table.get_CellsVAlign()] || "") : "",
				"tablePlace": table ? table.get_TableAlignment() : null,
				"repeatsHeader": table ? table.get_RowsInHeader() === true : false
			};
		});
	}

	// ---------------------------------------------------------------------------------
	// Presentations. shared: as documents'
	function presentations(engine, api, logicDocument, shared) {
		var tools = {};
		function tool(name, action) {
			tools[name] = function () {
				var result = action.apply(null, arguments);
				shared.changed();
				return result;
			};
		}

		function footerOf(properties) { return properties && properties.get_Slide ? properties.get_Slide() : null; }
		// {number, date, footer (text, "" for none), onTitle: on title slides too}
		engine["getSlideFooter"] = function () {
			var slide = footerOf(api.asc_getHeaderFooterProperties());
			return JSON.stringify({
				"number": !!(slide && slide.get_ShowSlideNum()), "date": !!(slide && slide.get_ShowDateTime()),
				"footer": slide && slide.get_ShowFooter() ? (slide.get_Footer() || "").replace(/\s+$/, "") : "",
				"onTitle": !(slide && slide.get_ShowOnTitleSlide() === false)
			});
		};
		// The slide's number, today's date (kept up to date) and a text at the foot of the slide, or of all
		tool("slideFooter", function (footer, all) {
			var properties = new AscCommonSlide.CAscHF(), slide = new AscCommonSlide.CAscHFProps();
			slide.put_ShowSlideNum(footer["number"]);
			slide.put_ShowFooter(footer["footer"] !== "");
			slide.put_Footer(footer["footer"]);
			slide.put_ShowDateTime(footer["date"]);
			if (footer["date"]) {
				var date = new AscCommonSlide.CAscDateTime();
				date.put_DateTime("datetime1");
				date.put_Lang(logicDocument.GetDefaultLanguage ? logicDocument.GetDefaultLanguage() : null);
				slide.put_DateTime(date);
			}
			slide.put_ShowOnTitleSlide(footer["onTitle"] !== false);
			properties.put_Slide(slide);
			api.asc_setHeaderFooterProperties(properties, all);
		});
		// The slide's texts and pictures where and as its layout has them
		tool("resetSlide", function () { api.ResetSlide(); });
		tool("slideToStart", function () { api.asc_moveSelectedSlidesToStart(); });
		tool("slideToEnd", function () { api.asc_moveSelectedSlidesToEnd(); });
		tool("fitPictures", function () { api.asc_FitImagesToSlide(); });
		tool("removeInk", function () { api.asc_EraseAllInksOnSlide(); });
		tool("removeComments", function () { api.asc_RemoveAllComments(false, false); });
		tool("resolveComments", function () { api.asc_ResolveAllComments(false, false); });
		// Where the text of a table's cells goes
		tool("cellPlace", function (place) {
			shared.table(function (properties) { properties.put_CellsVAlign({ "top": 0, "middle": 1, "bottom": 2 }[place]); });
		});

		drawingTools(tools, api, {
			wordArt: function (style) { api.AddTextArt(style); shared.changed(); },
			changeShape: function (preset) { shared.drawing(function () { api.ChangeShapeType(preset); }); },
			textPlace: function (place) { shared.drawing(function () { api.setVerticalAlign(place); }); }
		});
		propertyTools(engine, tools, api);
		publish(engine, tools, function () { return { "marks": !!api.ShowParaMarks }; });
	}

	// ---------------------------------------------------------------------------------
	// Spreadsheets. shared:
	//   view(): the sheet's view, edit(fn): fn as a command that draws the sheet again
	function sheets(engine, api, shared) {
		var tools = {}, view = shared.view;
		function model() { return view().model; }
		function selection() { return model().selectionRange.getLast(); }

		// Without the rows whose cells in all columns are as another's; the number removed, -1 when
		// there was nothing to look through
		tools["removeDuplicates"] = function () {
			var properties = api.asc_getRemoveDuplicates(true);
			if (!properties)
				return -1;
			properties.asc_getColumnList().forEach(function (column) { column.asc_setVisible(true); });
			api.asc_setRemoveDuplicates(properties);
			return properties.asc_getDuplicateValues() || 0;
		};
		// The column's texts in several columns, apart by "comma", "semicolon", "space" or "tab"
		tools["textToColumns"] = function (separator) {
			var range = selection();
			if (range.c1 !== range.c2)
				return false;
			var delimiters = AscCommon.c_oAscCsvDelimiter;
			var delimiter = { "comma": delimiters.Comma, "semicolon": delimiters.Semicolon, "space": delimiters.Space, "tab": delimiters.Tab }[separator];
			var options = new Asc.asc_CTextOptions(AscCommon.c_oAscCodePageUtf8, delimiter === undefined ? delimiters.None : delimiter,
				delimiter === undefined ? separator : null);
			var parsed = AscCommon.parseText(view().getRangeText(range), options, true);
			api.asc_TextToColumns(options, parsed);
			return true;
		};

		// Rows (or columns) together, to fold them away
		tools["group"] = function (rows) { api.asc_group(rows); };
		tools["ungroup"] = function (rows) { api.asc_ungroup(rows); };
		// Folds away the groups at the selection, the inner ones first, or shows them again, the outer
		// ones first; where it has none, all of the sheet. False when there are none to change
		tools["foldGroups"] = function (fold) {
			var ws = view(), at = selection(), all = [];
			var marks = model().sheetPr, below = !marks || marks.SummaryBelow !== false, after = !marks || marks.SummaryRight !== false;
			function add(data, columns) {
				((data && data.groupArr) || []).forEach(function (groups, level) {
					(groups || []).forEach(function (group) {
						if (!group)
							return;
						var button = (columns ? after : below) ? group.end + 1 : group.start - 1;
						var first = columns ? at.c1 : at.r1, last = columns ? at.c2 : at.r2;
						all.push({
							group: group, level: level, columns: columns, changes: !!ws._getGroupCollapsed(button, columns) !== fold,
							here: Math.min(group.start, button) <= last && Math.max(group.end, button) >= first
						});
					});
				});
			}
			add(ws.arrRowGroups, false);
			add(ws.arrColGroups, true);
			var isHere = all.some(function (one) { return one.here; });
			all = all.filter(function (one) { return one.changes && (one.here || !isHere); });
			if (isHere) {
				// One level at a time
				var level = Math[fold ? "max" : "min"].apply(null, all.map(function (one) { return one.level; }));
				all = all.filter(function (one) { return one.level === level; });
			}
			AscCommon.History.Create_NewPoint();
			AscCommon.History.StartTransaction();
			all.forEach(function (one) { ws._tryChangeGroup(one.group, !fold, one.level, one.columns); });
			AscCommon.History.EndTransaction();
			return all.length > 0;
		};
		tools["clearGroups"] = function () { api.asc_clearOutline(); };

		// The cells as a table with a style's name, rows of a color and filters; for one cell, the ones
		// with content around it. Its first row is its headings when it looks like them
		tools["formatAsTable"] = function (style) {
			api.asc_addAutoFilter(style || "TableStyleMedium2", api.asc_getAddFormatTableOptions());
		};
		function table() {
			var info = api.asc_getCellInfo().asc_getFormatTableInfo();
			return info && info.asc_getTableName() ? info : null;
		}
		// part: "total", "header", "rows", "columns", "first", "last", "filter"
		tools["tablePart"] = function (part, on) {
			var parts = Asc.c_oAscChangeTableStyleInfo, info = table();
			var option = {
				"total": parts.rowTotal, "header": parts.rowHeader, "rows": parts.rowBanded, "columns": parts.columnBanded,
				"first": parts.columnFirst, "last": parts.columnLast, "filter": parts.filterButton
			}[part];
			if (info)
				api.asc_changeFormatTableInfo(info.asc_getTableName(), option, on);
		};
		tools["tableToCells"] = function () {
			var info = table();
			if (info)
				api.asc_convertTableToRange(info.asc_getTableName());
		};

		// What is printed: "set" the selection, "add" it, "clear" for all of the sheet
		tools["printArea"] = function (how) {
			var types = Asc.c_oAscChangePrintAreaType;
			api.asc_ChangePrintArea(types[how]);
		};
		// The selected rows (or the first one) on top of each page, or none
		tools["printTitles"] = function (how) {
			var range = selection();
			var rows = how === "first" ? "$1:$1" : how === "selection" ? "$" + (range.r1 + 1) + ":$" + (range.r2 + 1) : null;
			api.asc_changePrintTitles(null, rows);
		};
		// Pages wide and high the sheet is made to fit (0: as many as needed); 0, 0: at scale percent
		tools["printFit"] = function (width, height, scale) { api.asc_SetPrintScale(width, height, scale || 100); };
		// "narrow", "normal" or "wide", as Excel's
		tools["printMargins"] = function (kind) {
			var sizes = { "narrow": [6.4, 19.1], "normal": [17.8, 19.1], "wide": [25.4, 25.4] }[kind];
			var margins = new Asc.asc_CPageMargins(model());
			margins.asc_setLeft(sizes[0]);
			margins.asc_setRight(sizes[0]);
			margins.asc_setTop(sizes[1]);
			margins.asc_setBottom(sizes[1]);
			api.asc_changePageMargins(margins, null, null, null, null, api.asc_getActiveWorksheetIndex());
		};
		tools["printCentered"] = function (on) {
			api.asc_changePageMargins(null, on, null, null, null, api.asc_getActiveWorksheetIndex());
		};
		tools["pageBreak"] = function (how) {
			if (how === "clear")
				api.asc_ResetAllPageBreaks();
			else if (how === "remove")
				api.asc_RemovePageBreak();
			else
				api.asc_InsertPageBreak();
		};
		tools["printGridlines"] = function (on) { api.asc_SetPrintGridlines(on, api.asc_getActiveWorksheetIndex()); };
		tools["printHeadings"] = function (on) { api.asc_SetPrintHeadings(on, api.asc_getActiveWorksheetIndex()); };

		// What the sheet shows: formulas instead of their results, zeros, its columns from the right
		tools["showFormulas"] = function (on) { api.asc_setShowFormulas(on); };
		tools["showZeros"] = function (on) { api.asc_setShowZeros(on); };
		tools["sheetRtl"] = function (on) { api.asc_setRightToLeft(on); };
		// The first row, the first column, or neither, always in sight
		tools["freeze"] = function (what) {
			view().freezePane(what === "row" ? 1 : what === "column" ? 2 : null, 0, 0);
		};

		// The value of the changing cell with which the formula's cell gives target:
		// {found, value, result}. Cells as "B3"
		tools["goalSeek"] = function (formulaCell, target, changingCell) {
			api.asc_StartGoalSeek(formulaCell, String(target), changingCell);
			var seek = api.wbModel.getGoalSeek();
			if (!seek)
				return null;
			var interval = window["clearInterval"] || (typeof clearInterval === "function" ? clearInterval : null);
			if (interval)
				interval(seek.getIntervalId());
			for (var tries = 0; tries < 2000 && !seek.calculate(); tries++) { /* until it finds one */ }
			function number(reference) {
				var value = null;
				var range = model().getRange2(reference).bbox;
				model()._getCellNoEmpty(range.r1, range.c1, function (cell) { value = cell ? cell.getNumberValue() : null; });
				return value;
			}
			var result = number(formulaCell), value = number(changingCell);
			var found = result !== null && Math.abs(result - Number(target)) <= Math.max(0.001, Math.abs(target) * 0.00001);
			api.asc_CloseGoalClose(found);
			return { "found": found, "value": value, "result": result };
		};

		// Pastes what was copied from a sheet (as paste's internal): "values", "formulas", "format",
		// "transpose" or "widths"
		tools["pasteSpecial"] = function (internal, how) {
			var kinds = Asc.c_oSpecialPasteProps, helper = AscCommon.g_specialPasteHelper;
			var kind = { "values": kinds.pasteOnlyValues, "formulas": kinds.pasteOnlyFormula, "format": kinds.pasteOnlyFormating,
				"transpose": kinds.transpose, "widths": kinds.formulaColumnWidth }[how];
			var properties = new Asc.SpecialPasteProps();
			properties.asc_setProps(kind);
			helper.specialPasteStart = true;
			helper.specialPasteProps = properties;
			try {
				api.asc_PasteData(AscCommon.c_oAscClipboardDataFormat.Internal, internal);
			} finally {
				helper.specialPasteStart = false;
				helper.specialPasteProps = null;
			}
		};
		// What of the cells goes: "all", "format", "comments" or "links"
		tools["clear"] = function (what) {
			var kinds = Asc.c_oAscCleanOptions;
			api.asc_emptyCells({ "all": kinds.All, "format": kinds.Format, "comments": kinds.Comments, "links": kinds.Hyperlinks }[what]);
		};
		tools["fill"] = function (where) {
			var kinds = Asc.c_oAscFillType;
			api.asc_FillCells({ "down": kinds.fillDown, "up": kinds.fillUp, "right": kinds.fillRight, "left": kinds.fillLeft }[where]);
		};
		// Boxes to tick in the cells, true or false for formulas
		tools["checkBox"] = function () { api.asc_insertCheckbox(); };
		tools["cellIndent"] = function (by) {
			var now = api.asc_getCellInfo().asc_getXfs().asc_getIndent() || 0;
			api.asc_setCellIndent(Math.max(0, now + by));
		};
		// 0 baseline, 1 subscript, 2 superscript
		tools["cellBaseline"] = function (value) {
			if (value === 2)
				api.asc_setCellSuperscript(true);
			else
				api.asc_setCellSubscript(value === 1);
		};
		// Excel's code of the format, as "0.00%"
		tools["numberFormat"] = function (code) { api.asc_setCellFormat(code); };

		// Protects the sheet without a password, or not: false when it has one, which stays with who
		// put it. And which cells can still be written in
		tools["protectSheet"] = function (on) {
			var properties = api.asc_getProtectedSheet();
			if (!!properties.getSheet() === on)
				return true;
			if (!on && (properties.hashValue || properties.isPasswordXL()))
				return false;
			properties.asc_setSheet(undefined, function (changed) { api.asc_setProtectedSheet(changed); });
			return true;
		};
		tools["lockCells"] = function (on) { api.asc_setCellLocked(on); };

		// Names for cells: [{name, range}]; a name for the selection, false when it can't be one
		engine["getNames"] = function () {
			var names = api.asc_getDefinedNames(Asc.c_oAscGetDefinedNamesList.WorksheetWorkbook, true) || [];
			return JSON.stringify(names.filter(function (name) { return !name.asc_getIsHidden() && !name.asc_getIsXlnm(); }).map(function (name) {
				return { "name": name.asc_getName(), "range": name.asc_getRef() };
			}));
		};
		tools["nameCells"] = function (name) {
			if (!api.asc_checkDefinedName(name, null).asc_getStatus())
				return false;
			var range = selection(), sheet = model().getName();
			api.asc_setDefinedNames(new Asc.asc_CDefName(name, AscCommon.parserHelp.get3DRef(sheet, range.getAbsName()), null));
			return true;
		};
		tools["removeName"] = function (name) {
			var all = api.asc_getDefinedNames(Asc.c_oAscGetDefinedNamesList.WorksheetWorkbook, true) || [];
			all.filter(function (each) { return each.asc_getName() === name; }).forEach(function (each) { api.asc_delDefinedNames(each); });
		};
		// Goes to a cell, a range or a name; false when there is none
		tools["goTo"] = function (reference) {
			var found = view().findCell(reference);
			if (!found || !found.length)
				return false;
			api.asc_findCell(reference);
			return true;
		};

		// Sorts by several columns: [{column (0-based, from the first of the cells), descending}]
		engine["getSortColumns"] = function () {
			var before = selection().clone(), active = model().selectionRange.activeCell.clone();
			var properties = api.asc_getSortProps(true);
			if (!properties)
				return JSON.stringify(null);
			properties.asc_updateSortList(false);
			var names = properties.asc_getSortList();
			api.asc_setSortProps(properties, true);
			view().setSelection(before);
			model().selectionRange.activeCell.col = active.col;
			model().selectionRange.activeCell.row = active.row;
			return JSON.stringify({ "headers": !!properties.asc_getHasHeaders(), "columns": names });
		};
		tools["sortBy"] = function (levels) {
			var properties = api.asc_getSortProps(true);
			if (!properties)
				return false;
			properties.asc_setLevels(levels.map(function (level) {
				var each = new Asc.CSortPropertiesLevel();
				each.asc_setIndex(level["column"]);
				each.asc_setSortBy(Asc.c_oAscSortOptions.ByValue);
				each.asc_setDescending(level["descending"] ? Asc.c_oAscSortOptions.Descending : Asc.c_oAscSortOptions.Ascending);
				return each;
			}));
			api.asc_setSortProps(properties);
			return true;
		};

		tools["recalculate"] = function () { api.asc_calculate(Asc.c_oAscCalculateType.All); };
		tools["removeComments"] = function () { api.asc_RemoveAllComments(false, false); };
		tools["resolveComments"] = function () { api.asc_ResolveAllComments(false, false); };

		drawingTools(tools, api, {
			wordArt: function (style) { api.asc_addTextArt(style); },
			changeShape: function (preset) { api.asc_changeShapeType(preset); },
			textPlace: function (place) {
				var properties = new Asc.asc_CImgProperty();
				properties.put_VerticalTextAlign(place);
				api.asc_setGraphicObjectProps(properties);
			}
		});
		propertyTools(engine, tools, api);

		publish(engine, tools, function () {
			var settings = api.asc_getSheetViewSettings(), options = api.asc_getPageOptions(api.asc_getActiveWorksheetIndex());
			var cell = api.asc_getCellInfo(), info = table(), protection = api.asc_getProtectedSheet(), setup = options.asc_getPageSetup();
			return {
				"showFormulas": !!api.asc_getShowFormulas(),
				"showZeros": settings.showZeros !== false, "sheetRtl": !!settings.rightToLeft,
				"printGridlines": !!options.asc_getGridLines(), "printHeadings": !!options.asc_getHeadings(),
				"printCentered": !!options.asc_getHorizontalCentered(),
				"fitWidth": setup.asc_getFitToWidth() || 0, "fitHeight": setup.asc_getFitToHeight() || 0,
				"checkBox": !!cell.asc_getCheckbox(),
				"protected": !!(protection && protection.getSheet()),
				"locked": cell.asc_getXfs().asc_getLocked() !== false,
				"table": info ? {
					"name": info.asc_getTableName(), "style": info.asc_getTableStyleName(), "total": !!info.asc_getLastRow(), "header": !!info.asc_getFirstRow(),
					"rows": !!info.asc_getBandHor(), "columns": !!info.asc_getBandVer(), "first": !!info.asc_getFirstCol(),
					"last": !!info.asc_getLastCol(), "filter": !!info.asc_getFilterButton()
				} : null
			};
		}, shared.edit);
	}

	return { documents: documents, presentations: presentations, sheets: sheets, wordArtPreviews: wordArtPreviews };
})();
