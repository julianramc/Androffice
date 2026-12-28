// A text document as Markdown (CommonMark, with the tables and footnotes GitHub added): what the
// format has of a document, that is headings, lists, quotes, code, tables, links, equations and the
// looks of words. Core writes it from HTML, which x2t can't make on Android (see
// Document::ExportPdf); opening Markdown is core's. It runs before engine.js.
window["eoMarkdown"] = (function () {
	// sdkjs' reviewtype_Remove (deleted with tracked changes) and vmerge_Continue
	var REMOVED = 1, MERGED = 2;
	var CODE_FONT = /courier|consolas|mono|menlo|lucida console/i;

	// ---------------------------------------------------------------------------------
	// Blocks to text. Spans: {text, bold, italic, strike, code, script: "sup" or "sub", link}, or
	// {raw} for what is written as it is

	function escape(text, inTable) {
		text = text.replace(/[\\`*_\[\]<>~]/g, "\\$&");
		return inTable ? text.replace(/\|/g, "\\|") : text;
	}
	// A line that isn't what it would begin
	function escapeStart(line) {
		return line.replace(/^(\s*)([#+\-=])(?=\s|[#+\-=]|$)/, "$1\\$2").replace(/^(\s*\d{1,9})([.)])(?=\s|$)/, "$1\\$2");
	}
	function address(link) {
		return /[\s()<>]/.test(link) ? "<" + link.replace(/[<>]/g, encodeURIComponent).replace(/\s/g, "%20") + ">" : link;
	}
	var LOOKS = ["bold", "italic", "strike", "code", "script", "link"];
	function sameLooks(one, other, looks) {
		return (looks || LOOKS).every(function (look) { return (one[look] || "") === (other[look] || ""); });
	}
	// The marks touch the words: spaces at their ends stay outside
	function wrapped(text, before, after) {
		var parts = /^(\s*)([^]*?)(\s*)$/.exec(text);
		return parts[2] ? parts[1] + before + parts[2] + after + parts[3] : text;
	}
	function spanText(span, inTable) {
		if (span.raw !== undefined)
			return span.raw;
		if (span.code) {
			// Longer than the marks inside
			var fence = "`";
			while (span.text.indexOf(fence) >= 0)
				fence += "`";
			var edge = /^`|`$/.test(span.text) ? " " : "";
			return wrapped(span.text, fence + edge, edge + fence);
		}
		var text = escape(span.text, inTable);
		if (span.script)
			text = wrapped(text, "<" + span.script + ">", "</" + span.script + ">");
		if (span.strike)
			text = wrapped(text, "~~", "~~");
		if (span.italic)
			text = wrapped(text, "*", "*");
		return span.bold ? wrapped(text, "**", "**") : text;
	}
	function line(spans, inTable) {
		var joined = [];
		spans.forEach(function (span) {
			var last = joined[joined.length - 1];
			if (last && last.raw === undefined && span.raw === undefined && sameLooks(last, span))
				last.text += span.text;
			else
				joined.push(Object.assign({}, span));
		});
		var text = "";
		for (var i = 0; i < joined.length; i++) {
			var link = joined[i].link, words = "";
			if (!link) {
				text += spanText(joined[i], inTable);
				continue;
			}
			for (; i < joined.length && joined[i].link === link; i++)
				words += spanText(joined[i], inTable);
			i--;
			text += wrapped(words, "[", "](" + address(link) + ")");
		}
		// A line break the user made
		return text.replace(/[ \t]*\n[ \t]*/g, inTable ? "<br>" : "  \n").replace(/^\s+|\s+$/g, "");
	}
	function table(rows) {
		var width = Math.max.apply(null, rows.map(function (row) { return row.length; }));
		function written(row) {
			var cells = row.slice();
			while (cells.length < width)
				cells.push([]);
			return "| " + cells.map(function (paragraphs) {
				return paragraphs.map(function (spans) { return line(spans, true); }).filter(Boolean).join("<br>");
			}).join(" | ") + " |";
		}
		var lines = rows.map(written), rule = "|";
		for (var i = 0; i < width; i++)
			rule += " --- |";
		lines.splice(1, 0, rule);
		return lines.join("\n");
	}

	// blocks: {kind: "text", "heading" (level from 1), "item" (level from 0, list, ordered, start),
	// "quote", "code" (text), "table" (rows of cells of paragraphs of spans), "rule", "note" (name)}
	function write(blocks) {
		var out = [], levels = [], counted = {}, last = null;
		blocks.forEach(function (block) {
			var text = "", isItem = block.kind === "item", isNew = false, number = 1;
			if (!isItem)
				levels = [];
			switch (block.kind) {
				case "heading": text = "#".repeat(Math.min(block.level, 6)) + " " + line(block.spans).replace(/\s*\n/g, " "); break;
				case "quote": text = "> " + line(block.spans).replace(/\n/g, "\n> "); break;
				case "code":
					var fence = "```";
					while (block.text.indexOf(fence) >= 0)
						fence += "`";
					text = fence + "\n" + block.text + "\n" + fence;
					break;
				case "table": text = table(block.rows); break;
				case "rule": text = "---"; break;
				case "note": text = "[^" + block.name + "]: " + line(block.spans); break;
				case "item":
					// Inside of the items before with a lower level, whatever the levels between
					while (levels.length && levels[levels.length - 1].level > block.level)
						levels.pop();
					var level = levels[levels.length - 1];
					isNew = !level || level.level < block.level || level.list !== block.list;
					if (isNew) {
						if (level && level.level === block.level)
							levels.pop();
						levels.push({ level: block.level, list: block.list });
					}
					// A list goes on counting after other text, the ones inside of its items begin again
					var counts = counted[block.list] = (counted[block.list] || []).slice(0, block.level + 1);
					number = counts[block.level] = counts[block.level] === undefined ? (block.start === undefined ? 1 : block.start) : counts[block.level] + 1;
					var indent = "    ".repeat(levels.length - 1);
					text = indent + (block.ordered ? number + ". " : "- ") + escapeStart(line(block.spans)).replace(/\n/g, "\n" + indent + "    ");
					break;
				default: text = line(block.spans).split("\n").map(escapeStart).join("\n");
			}
			if (!text)
				return;
			// The items of a list and the lines of a quote go together. A list right after the text of
			// an item must begin with 1 to be one
			var together = last && isItem && last.kind === "item" && !(isNew && (levels.length === 1 || block.ordered && number !== 1));
			var joins = last && block.kind === "quote" && last.kind === "quote";
			out.push((last ? (together ? "\n" : joins ? "\n>\n" : "\n\n") : "") + text);
			last = block;
		});
		return out.length ? out.join("") + "\n" : "";
	}

	// ---------------------------------------------------------------------------------
	// The document to blocks

	function read(document) {
		var blocks = [], notes = [];
		var styles = document.GetStyles(), numbering = document.GetNumbering();
		var hasTitle = false;

		function styleName(paragraph) {
			var style = paragraph.Pr.PStyle ? styles.Get(paragraph.Pr.PStyle) : null;
			return style && style.Name ? style.Name.toLowerCase() : "";
		}
		function runSpans(run, spans, link, plain) {
			if (run.GetReviewType && run.GetReviewType() === REMOVED)
				return;
			var pr = run.Get_CompiledPr(false), looks = { "text": "" };
			if (link)
				looks.link = link;
			// The styles of titles and of a table's first row are bold themselves
			if (!plain && pr.Bold) looks.bold = true;
			if (!plain && pr.Italic) looks.italic = true;
			if (pr.Strikeout || pr.DStrikeout) looks.strike = true;
			if (pr.VertAlign === AscCommon.vertalign_SuperScript) looks.script = "sup";
			if (pr.VertAlign === AscCommon.vertalign_SubScript) looks.script = "sub";
			if (!plain && pr.FontFamily && CODE_FONT.test(pr.FontFamily.Name)) looks.code = true;
			function add(text) {
				var last = spans[spans.length - 1];
				if (last && last.raw === undefined && sameLooks(last, looks))
					last.text += text;
				else
					spans.push(Object.assign({}, looks, { text: text }));
			}
			run.Content.forEach(function (item) {
				if (item.IsParaEnd())
					return;
				if (item.IsText())
					add(AscCommon.encodeSurrogateChar(item.GetCodePoint()));
				else if (item.IsSpace())
					add(" ");
				else if (item.IsTab())
					add(" ");
				else if (item.IsBreak())
					add(item.IsLineBreak() ? "\n" : " ");
				else if (item.IsDrawing())
					drawing(item, spans);
				else if (item.GetFootnote && item.GetFootnote() && item.GetFootnote().Content) {
					notes.push(item.GetFootnote());
					spans.push({ raw: "[^" + notes.length + "]" });
				}
			});
		}
		// A picture can't go in a text file: its description, where it has one. The text of a text
		// box goes after its paragraph
		var boxes = [];
		function drawing(item, spans) {
			var object = item.GraphicObj, properties = object && object.getNvProps && object.getNvProps();
			// Word keeps it with the drawing's place in the text
			var description = (item.docPr && item.docPr.descr) || (properties && properties.descr);
			if (description)
				spans.push({ raw: "![" + escape(description.replace(/\s+/g, " ")) + "]()" });
			var content = object && object.getDocContent && !object.chart ? object.getDocContent() : null;
			if (content)
				boxes.push(content);
		}
		function inline(elements, spans, link, plain) {
			elements.forEach(function (element) {
				if (element.IsRun && element.IsRun())
					runSpans(element, spans, link, plain);
				else if (element.IsMath && element.IsMath())
					spans.push({ raw: "$" + element.GetText(true).trim() + "$" });
				// A link to a place of the document has no address outside of it
				else if (element.GetAnchor && element.GetValue)
					inline(element.Content, spans, element.GetValue() || link, plain);
				else if (element.Content && element.Content.forEach)
					inline(element.Content, spans, link, plain);
			});
			return spans;
		}
		function spansOf(paragraph, plain) { return inline(paragraph.Content, [], "", plain); }

		function paragraph(element) {
			var name = styleName(element), outline = element.GetOutlineLvl();
			var isTitle = name === "title";
			var isHeading = isTitle || outline !== undefined && outline !== null && outline >= 0 && outline < 9;
			var numPr = isHeading ? null : element.GetNumPr();
			var number = numPr && numPr.NumId ? numbering.GetNum(numPr.NumId) : null;
			var spans = spansOf(element, isHeading);
			var hasText = spans.some(function (span) { return span.raw !== undefined || /\S/.test(span.text); });
			var inside = boxes;
			boxes = [];
			if (!hasText) {
				var border = element.Get_CompiledPr2(false).ParaPr.Brd;
				if (border && border.Bottom && border.Bottom.Value && !(border.Top && border.Top.Value))
					blocks.push({ kind: "rule" });
			} else if (isHeading) {
				blocks.push({ kind: "heading", level: isTitle ? 1 : outline + (hasTitle ? 2 : 1), spans: spans });
			} else if (number) {
				var level = number.GetLvl(numPr.Lvl);
				blocks.push({
					kind: "item", level: numPr.Lvl, list: numPr.NumId, ordered: !level.IsBulleted(),
					start: typeof level.GetStart === "function" ? level.GetStart() : 1, spans: spans
				});
			} else if (spans.every(function (span) { return span.code || span.text !== undefined && !/\S/.test(span.text); })) {
				var code = spans.map(function (span) { return span.text; }).join(""), last = blocks[blocks.length - 1];
				if (last && last.kind === "code")
					last.text += "\n" + code;
				else
					blocks.push({ kind: "code", text: code });
			} else {
				blocks.push({ kind: name === "quote" || name === "intense quote" ? "quote" : "text", spans: spans });
			}
			inside.forEach(function (content) { contents(content.Content); });
		}
		function cellParagraphs(elements, plain, found) {
			elements.forEach(function (element) {
				if (element.IsParagraph())
					found.push(spansOf(element, plain));
				else if (element.IsTable())
					element.Content.forEach(function (row) {
						row.Content.forEach(function (cell) { cellParagraphs(cell.Content.Content, plain, found); });
					});
				else if (element.Content && element.Content.Content)
					cellParagraphs(element.Content.Content, plain, found);
			});
			return found;
		}
		function tableRows(element) {
			return element.Content.map(function (row, rowIndex) {
				var cells = [];
				row.Content.forEach(function (cell) {
					// The merged ones empty, so that the columns stay
					cells.push(cell.GetVMerge() === MERGED ? [] : cellParagraphs(cell.Content.Content, rowIndex === 0, []));
					for (var i = 1; i < cell.GetGridSpan(); i++)
						cells.push([]);
				});
				return cells;
			});
		}
		function contents(elements) {
			elements.forEach(function (element) {
				if (element.IsParagraph())
					paragraph(element);
				else if (element.IsTable())
					blocks.push({ kind: "table", rows: tableRows(element) });
				// A table of contents has page numbers, and Markdown no pages
				else if (element.Content && element.Content.Content && !(element.IsBuiltInTableOfContents && element.IsBuiltInTableOfContents()))
					contents(element.Content.Content);
			});
		}
		hasTitle = document.Content.some(function (element) { return element.IsParagraph() && styleName(element) === "title"; });
		contents(document.Content);
		for (var i = 0; i < notes.length; i++) {
			var spans = [];
			cellParagraphs(notes[i].Content, false, []).forEach(function (paragraph) { spans = spans.concat(spans.length ? [{ text: " " }] : [], paragraph); });
			blocks.push({ kind: "note", name: i + 1, spans: spans });
		}
		return blocks;
	}

	return { "write": write, "of": function (document) { return write(read(document)); } };
})();
