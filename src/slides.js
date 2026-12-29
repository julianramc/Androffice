// The animations of the objects on slides: the ones each slide has, and how they play. sdkjs has
// the effects and its own player, which draws on a web page's canvas; here the player runs on a
// clock of its own before the slide is shown, and what it says of each object at each moment goes
// to the app with the slide's pictures (layers), which the app moves. It runs before engine.js.
// shared: changed(): after what the slide shows, view(): lines sdkjs shows while dragging
window["eoSlides"] = function (engine, api, presentation, shared) {
	var KINDS = { "entrance": AscFormat.PRESET_CLASS_ENTR, "emphasis": AscFormat.PRESET_CLASS_EMPH,
		"exit": AscFormat.PRESET_CLASS_EXIT, "path": AscFormat.PRESET_CLASS_PATH };
	var STARTS = { "click": AscFormat.NODE_TYPE_CLICKEFFECT, "with": AscFormat.NODE_TYPE_WITHEFFECT, "after": AscFormat.NODE_TYPE_AFTEREFFECT };

	function nameOf(names, value) {
		return Object.keys(names).filter(function (name) { return names[name] === value; })[0] || "";
	}
	function current() { return presentation.Slides[presentation.CurPage]; }
	function effects() {
		var timing = current() && current().timing;
		return timing ? timing.getAllAnimEffects() : [];
	}
	function selectEffect(index) {
		var all = effects(), effect = all[index];
		if (!effect)
			return null;
		current().timing.resetSelection();
		effect.select();
		return effect;
	}
	function done() {
		var timing = current() && current().timing;
		if (timing)
			timing.resetSelection();
		shared.changed();
	}
	// What its text says, or the name it has
	function labelOf(id) {
		var drawing = AscCommon.g_oTableId.Get_ById(id);
		if (!drawing)
			return "";
		var content = drawing.getDocContent ? drawing.getDocContent() : null;
		var text = content && content.GetText ? String(content.GetText()).replace(/\s+/g, " ").trim() : "";
		if (text)
			return text.slice(0, 40);
		// Some files number their objects with nine digits: its place on the slide tells it apart better
		var name = drawing.getObjectName ? drawing.getObjectName() || "" : "", index = current().cSld.spTree.indexOf(drawing);
		return name.replace(/ \d{6,}$/, index < 0 ? "" : " " + (index + 1));
	}

	// The current slide's, in their order: [{label, kind (KINDS), preset, subtype, start (STARTS),
	// duration, delay (ms), selected: whether it is a selected object's}]
	engine["getAnimations"] = function () {
		var selected = current() ? current().graphicObjects.selectedObjects.map(function (drawing) { return drawing.Get_Id(); }) : [];
		return JSON.stringify(effects().map(function (effect) {
			var id = effect.getObjectId();
			return {
				"label": labelOf(id), "kind": nameOf(KINDS, effect.asc_getClass()), "preset": effect.asc_getType(), "subtype": effect.asc_getSubtype() || 0,
				"start": nameOf(STARTS, effect.asc_getStartType()), "duration": effect.asc_getDuration() || 0, "delay": effect.asc_getDelay() || 0,
				"selected": selected.indexOf(id) >= 0
			};
		}));
	};
	// For the selected objects, after the ones there are
	engine["addAnimation"] = function (kind, preset, subtype) {
		if (!current() || !current().graphicObjects.selectedObjects.length || KINDS[kind] === undefined)
			return;
		if (current().timing)
			current().timing.resetSelection();
		api.asc_AddAnimation(KINDS[kind], preset, subtype || 0, null, false, false);
		done();
	};
	// change: {start, duration, delay, subtype}, what changes of it
	engine["changeAnimation"] = function (index, change) {
		function put(name, value, set) {
			if (value === undefined || !selectEffect(index))
				return;
			var properties = current().timing.getAnimProperties();
			properties[set](value);
			api.asc_SetAnimationProperties(properties, false);
		}
		// Each by itself: with another start sdkjs leaves the rest out, and it can move the effect
		put("duration", change["duration"], "asc_putDuration");
		put("delay", change["delay"], "asc_putDelay");
		put("subtype", change["subtype"], "asc_putSubtype");
		put("start", change["start"] === undefined ? undefined : STARTS[change["start"]], "asc_putStartType");
		done();
	};
	engine["removeAnimation"] = function (index) {
		if (selectEffect(index))
			api.asc_RemoveSelectedAnimEffects();
		done();
	};
	engine["moveAnimation"] = function (index, earlier) {
		if (selectEffect(index))
			api[earlier ? "asc_moveAnimationEarlier" : "asc_moveAnimationLater"](1);
		done();
	};

	// ---------------------------------------------------------------------------------
	// Slides from an outline

	function write(shape, points) {
		var content = shape.getDocContent();
		if (!content)
			return;
		content.ClearContent(true);
		points.forEach(function (point, index) {
			var paragraph = index === 0 ? content.Content[0] : new AscWord.Paragraph(content, true);
			if (index > 0)
				content.Internal_Content_Add(content.Content.length, paragraph);
			if (point["level"])
				paragraph.Set_PresentationLevel(point["level"]);
			var run = new AscWord.Run(paragraph, false);
			run.AddText(point["text"]);
			paragraph.AddToContent(0, run);
		});
	}
	function placeholder(slide, types) {
		return slide.cSld.spTree.filter(function (shape) {
			return shape.isPlaceholder && shape.isPlaceholder() && types.indexOf(shape.getPlaceholderType()) >= 0 && shape.getDocContent;
		})[0];
	}
	var TITLES = [AscFormat.phType_title, AscFormat.phType_ctrTitle];
	// An object's place takes text too; those of old files have no type
	var BODIES = [AscFormat.phType_body, AscFormat.phType_obj, null, undefined];

	// outline: {title, slides: [{title, points: [{text, level}]}]}, after the current slide. A new
	// presentation's empty first slide gets the title
	engine["addOutline"] = function (outline) {
		var layouts = presentation.GetAllLayouts(), master = current() ? current().Layout.Master : null, index = -1;
		layouts.forEach(function (layout, i) {
			if (layout.type === AscFormat.nSldLtTObj && (index < 0 || layout.Master === master && layouts[index].Master !== master))
				index = i;
		});
		if (index < 0)
			layouts.forEach(function (layout, i) { if (index < 0 && placeholder(layout, TITLES) && placeholder(layout, BODIES)) index = i; });
		if (index < 0 || !outline["slides"].length || presentation.IsMasterMode())
			return;
		presentation.StartAction(AscDFH.historydescription_Presentation_AddNextSlide);
		var first = presentation.Slides.length === 1 ? placeholder(current(), TITLES) : null;
		if (first && !String(first.getDocContent().GetText()).trim())
			write(first, [{ "text": outline["title"], "level": 0 }]);
		// Each goes right after the current one, so the last goes first
		outline["slides"].slice().reverse().forEach(function (one) {
			presentation.addNextSlideAction(index);
			var slide = presentation.Slides[presentation.CurPage + 1], title = placeholder(slide, TITLES), body = placeholder(slide, BODIES);
			if (title)
				write(title, [{ "text": one["title"], "level": 0 }]);
			if (body && one["points"].length)
				write(body, one["points"]);
		});
		presentation.Recalculate();
		api.WordControl.GoToPage(presentation.CurPage + 1);
		presentation.Document_UpdateInterfaceState();
		presentation.FinalizeAction();
		shared.changed();
	};

	// ---------------------------------------------------------------------------------
	// Playing. A moment lasts STEP ms; what goes on after MOST (repeated until the next click) stops there

	var STEP = 40, MOST = 12000, MOST_CLICKS = 200;
	var MASKS = ["blindsRows", "blindsColumns", "boxIn", "boxOut", "checkerRows", "checkerColumns", "circleIn", "circleIn", "circleOut", "diamondIn", "diamondIn",
		"diamondOut", "dissolve", "fade", "slideTop", "slideBottom", "slideLeft", "slideRight", "plusIn", "plusOut", "bandColumnIn", "bandRowIn", "bandColumnOut",
		"bandRowOut", "barsRows", "barsColumns", "stripsDownLeft", "stripsUpLeft", "stripsDownRight", "stripsUpRight", "wedge", "wheel1", "wheel2", "wheel3",
		"wheel4", "wheel8", "wipeRight", "wipeLeft", "wipeBottom", "wipeTop"];
	var shown = null, layer = -1;

	// An object, or a part of its text that comes by itself
	function itemsOf(slide, drawer) {
		var items = [];
		slide.cSld.spTree.forEach(function (drawing) {
			if (AscCommon.IsHiddenObj(drawing))
				return;
			drawer.getAllAnimationDrawingObjects(drawing).forEach(function (item) {
				items.push({ owner: drawing, item: item, hasParts: !!drawer.getDrawingTextCache(drawing.Get_Id()) });
			});
		});
		return items;
	}
	function round(value) { return Math.round(value * 1000) / 1000; }
	// [visible, its place [a, b, c, d, e, f] (a point (x, y) of it, from its corner in mm, is at
	// (a x + c y + e, b x + d y + f)) or null where it always is, opacity, mask [name, time, whether it goes] or null]
	function look(entry, drawer) {
		var id = entry.item.GetId(), sandwich = drawer.getSandwich(entry.owner.Get_Id());
		if (!sandwich || !sandwich.animations[id])
			return [!!drawer.isDrawingVisible(id, sandwich || undefined), null, 1, null];
		if (!drawer.isDrawingVisible(id, sandwich) || !sandwich.isDrawingVisible(id))
			return [false, null, 1, null];
		var place = sandwich.getTransform(entry.item), opacity = sandwich.getOpacity(id), effect = sandwich.getAttributesMap(id)["effect"];
		var mask = effect && effect.filters ? effect.filters.filter(function (type) { return MASKS[type]; })[0] : undefined;
		return [
			true, place ? [place.sx, place.shy, place.shx, place.sy, place.tx, place.ty].map(round) : null,
			typeof opacity === "number" ? round(1 - opacity) : 1,
			mask === undefined ? null : [MASKS[mask], round(effect.data.time), effect.data.transition === AscFormat.TRANSITION_TYPE_OUT]
		];
	}

	// How a slide (from 0) is shown: {layers: [[x, y, width, height] (mm) of one that moves, or null for
	// what stays], steps: [[[time (ms), [[layer, ...look], ...] what changed], ...], ...]}: the first step
	// plays by itself, the others with a click each. drawTile draws the layer chosen with setLayer
	engine["slideShow"] = function (index) {
		var slide = presentation.Slides[index];
		shown = null;
		if (!slide)
			return "null";
		var player = new AscFormat.CAnimationPlayer(slide, null), timer = player.timer, drawer = player.animationDrawer;
		timer.startFrames = timer.stopFrames = timer.nextFrame = function () {};
		timer.onFrame = function () {
			if (this.isStarted())
				this.elapsed += STEP;
		};
		var items = itemsOf(slide, drawer), before = items.map(function () { return JSON.stringify([true, null, 1, null]); });
		var moves = items.map(function () { return false; }), steps = [];
		function moment(frames, time) {
			var changes = [];
			items.forEach(function (entry, i) {
				var now = look(entry, drawer), text = JSON.stringify(now);
				if (text === before[i])
					return;
				before[i] = text;
				moves[i] = true;
				changes.push([i].concat(now));
			});
			if (changes.length)
				frames.push([time, changes]);
		}
		function isPlaying() {
			var sequence = slide.timing && slide.timing.getMainSequence();
			return !!sequence && sequence.getChildrenTimeNodes().some(function (group) {
				return !group.isIdle() && group.getAllAnimEffects().some(function (effect) { return !effect.isAtEnd(); });
			});
		}
		function play() {
			var frames = [], time = 0;
			moment(frames, 0);
			do {
				player.onFrame();
				time += STEP;
				moment(frames, time);
			} while (isPlaying() && time < MOST);
			steps.push(frames);
		}
		if (slide.timing) {
			player.start();
			play();
			while (steps.length < MOST_CLICKS && player.onNextSlide())
				play();
			player.stop();
		} else {
			steps.push([]);
		}
		// What never changes, from one that moves to the next, is one layer
		var layers = [], areas = [], layerOf = [];
		items.forEach(function (entry, i) {
			if (!layers.length || moves[i] || areas[areas.length - 1]) {
				if (!layers.length && moves[i]) {
					layers.push([]);
					areas.push(null);
				}
				var bounds = moves[i] ? entry.item.getBoundsByDrawing() : null;
				layers.push([]);
				areas.push(bounds ? [bounds.x, bounds.y, bounds.w, bounds.h].map(round) : null);
			}
			layers[layers.length - 1].push(entry);
			layerOf.push(layers.length - 1);
		});
		if (!layers.length) {
			layers.push([]);
			areas.push(null);
		}
		steps.forEach(function (frames) {
			frames.forEach(function (frame) { frame[1].forEach(function (change) { change[0] = layerOf[change[0]]; }); });
		});
		shown = { slide: slide, layers: layers };
		return JSON.stringify({ "layers": areas, "steps": steps });
	};
	// The one drawTile draws, over nothing (the first with the slide's background); -1 for slides as they are edited
	engine["setLayer"] = function (index) { layer = index; };

	return {
		// Whether a layer is to be drawn
		hasLayer: function () { return layer >= 0 && !!shown && layer < shown.layers.length; },
		drawLayer: function (graphics) {
			graphics.IsNoDrawingEmptyPlaceholder = true;
			graphics.IsDemonstrationMode = true;
			if (layer === 0)
				shown.slide.drawBgMasterAndLayout(graphics, false, false);
			shown.layers[layer].forEach(function (entry) {
				var isPart = entry.item !== entry.owner, body = entry.owner.txBody;
				// Its text comes in parts
				if (!isPart && entry.hasParts)
					entry.owner.txBody = null;
				try {
					entry.item.draw(graphics);
				} finally {
					if (!isPart && entry.hasParts)
						entry.owner.txBody = body;
				}
			});
		}
	};
};
