package com.uruj.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uruj.launcher.core.*
import com.uruj.launcher.draw.Widgets

/** Which page of the tray is open. A piece is named the way HomeView names what was tapped. */
sealed class Page { object Dials : Page(); object Edit : Page(); data class Piece(val id: String) : Page(); object Share : Page(); object Scan : Page() }

/** What the tray can do. The activity fills it in, so this file only draws. */
class TrayActions(
    val change: (String?, (HomeState) -> HomeState) -> Unit, val undo: () -> Unit, val redo: () -> Unit, val shuffle: () -> Unit, val save: () -> Unit, val go: (Page) -> Unit, val close: () -> Unit,
    val copy: (String) -> Unit, val send: () -> Unit, val scan: () -> Unit, val camera: () -> Unit, val photo: () -> Unit, val wallpaper: (Boolean) -> Unit, val choose: (String, String?) -> Unit, val allow: (String) -> Unit, val drop: (Look) -> Unit, val scenes: () -> Unit, val everyday: () -> Unit, val widget: () -> Unit, val page: (String) -> Unit, val setup: (Setup) -> Unit,
)
class TrayData(val s: HomeState, val q: Derived, val undo: Int, val redo: Int, val name: (String) -> String, val picks: Map<String, String>, val missing: Set<String>, val mini: @Composable (Look) -> State<ImageBitmap?>, val face: (String, Int) -> FontFamily, val qr: ImageBitmap?, val scene: String?)

@Composable fun Tray(page: Page, d: TrayData, a: TrayActions) {
    val s = LocalSkin.current
    Column(Modifier.fillMaxWidth().flickAway('d', a.close).clip(s.sheetTop).background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.padding(bottom = 12.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) { Grip()
        when (page) { is Page.Dials -> Dials(d, a); is Page.Edit -> Edit(d, a); is Page.Piece -> Piece(page.id, d, a); else -> SharePage(d, a) }
    }
}

@Composable private fun Dials(d: TrayData, a: TrayActions) {
    Head(d.q.name, small = true) { Round(Glyphs.UNDO, "Undo", a.undo, d.undo > 0); Round(Glyphs.REDO, "Redo", a.redo, d.redo > 0); Round(Glyphs.HEART, "Save this look", a.save); Round(Glyphs.DOWN, "Close", a.close) }
    d.scene?.let { n -> Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text("You're changing the scene $n", Modifier.weight(1f), 15.sp, LocalSkin.current.dim); Pill("Everyday look", a.everyday) } }
    listOf(Triple('d', "Minimal", "Geek"), Triple('e', "Calm", "Loud"), Triple('s', "Soft", "Sharp")).forEach { (k, lo, hi) -> var drag by remember { mutableIntStateOf(0) }; Dial(lo, hi, d.s.look.dial(k), { drag++ }) { v -> a.change("dial$k$drag") { it.copy(look = it.look.dial(k, v)) } } }
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Pill("Shuffle", a.shuffle, Modifier.weight(1.35f), Glyphs.MIX, main = true); Pill("Edit", { a.go(Page.Edit) }, Modifier.weight(.75f)); Pill("Scenes", a.scenes, Modifier.weight(1f)); Round(Glyphs.SHARE, "Share", { a.go(Page.Share) }) }
    Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Pill("Finished sets", { a.page("gallery") }, Modifier.weight(1f), glyph = Glyphs.LAYERS); Pill("Explore", { a.page("explore") }, Modifier.weight(1f), glyph = Glyphs.SEARCH) }
    val all = remember(d.s.saved) { d.s.saved + ReadyLooks.ALL }; val code = remember(d.s.look) { ShareCode.encode(d.s.look) }
    LazyRow(Modifier.fillMaxWidth().height(112.dp), rememberLazyListState(), PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(all) { i, k -> val on = ShareCode.encode(k) == code; LookCard(k, d, on, (if (i < d.s.saved.size) "Saved look " else "Ready look ") + (if (i < d.s.saved.size) i + 1 else i - d.s.saved.size + 1)) { a.change(null) { it.copy(look = k) } } } }
    if (d.s.saved.any { ShareCode.encode(it) == code }) Row(Modifier.padding(16.dp, 6.dp, 16.dp, 0.dp)) { Pill("Forget this saved look", { a.drop(d.s.look) }, glyph = Glyphs.TRASH) }
}
@Composable fun LookCard(k: Look, d: TrayData, on: Boolean, label: String, m: Modifier = Modifier, pick: () -> Unit) { val s = LocalSkin.current; val img by d.mini(k); Box(m.size(52.dp, 110.dp).clip(s.small).background(s.soft).border(if (on) 3.dp else 1.dp, if (on) s.pop else s.soft2, s.small).clickable(onClick = pick).semantics { contentDescription = label }.testTag(label)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }

private val PIECES = listOf("layout" to "Layout", "palette" to "Colours", "font" to "Font", "clock" to "Clock", "icon" to "Icons", "wall" to "Wallpaper")
@Composable private fun Edit(d: TrayData, a: TrayActions) {
    val here = "${d.q.layout}/"; val shifted = d.s.nudges.keys.any { it.startsWith(here) }
    Head("Tap or drag any piece", small = true) { Round(Glyphs.UNDO, "Undo", a.undo, d.undo > 0); Pill("Done", { a.go(Page.Dials) }, main = true) }
    PIECES.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { r.forEach { (k, n) -> Pill(if (k in d.s.look.pins) "$n •" else n, { a.go(Page.Piece(k)) }, Modifier.weight(1f), tag = n) } } }
    Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pill("Add a widget to home", a.widget, glyph = Glyphs.PLUS) }
    Note("Away from home"); Scroller(Modifier.padding(bottom = 8.dp)) { listOf("ring" to "Camera ring", "lights" to "Edge lights", "wear edge" to "Edge panel", "wear shade" to "Shade", "wear pages" to "Pages").forEach { (k, n) -> Pill(n, { a.page(k) }, glyph = Glyphs.NEXT, tag = "edit $n") } }
    if (shifted) Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pill("Put moved pieces back", { a.change(null) { h -> h.copy(nudges = h.nudges.filterKeys { !it.startsWith(here) }) } }) }
    Note("What you change here stays put when you turn a dial or shuffle. A dot marks what you changed.")
}

@Composable private fun Piece(id: String, d: TrayData, a: TrayActions) {
    val s = d.s; val look = s.look; val pin = { k: String, v: Int? -> a.change("pin$k") { it.copy(look = it.look.pin(k, v)) } }
    val kind = when { id in PIECES.map { it.first } -> id; id == "clock" || id == "wall" -> id; id.contains('/') || id.startsWith(HomeState.FOLDER) -> "app"; else -> "widget" }
    val title = when (kind) { "app" -> d.name(id); "widget" -> "This widget"; else -> PIECES.first { it.first == kind }.second }
    Head(title, { a.go(Page.Edit) }) {
        if (kind == "app") { if (id in s.own) Pill("Auto", { a.change(null) { it.copy(own = it.own - id) } }) } else if (kind in look.pins || (kind == "clock" && s.clockColor != null)) Pill("Auto", { a.change(null) { it.copy(look = it.look.pin(kind, null).let { l -> if (kind == "clock") l.pin("clockSize", null) else l }, clockColor = if (kind == "clock") null else it.clockColor) } })
        Round(Glyphs.UNDO, "Undo", a.undo, d.undo > 0)
    }
    val q = d.q; if ("${q.layout}/$id" in s.nudges) Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pill("Put it back in its place", { a.change(null) { it.nudge(q.layout, id, null) } }) }
    when (kind) {
        "layout" -> LazyRow(Modifier.fillMaxWidth().height(142.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(Engine.LAYOUTS) { i, c -> Column(horizontalAlignment = Alignment.CenterHorizontally) { LookCard(look.pin("layout", i), d, q.layout == i, c.name) { pin("layout", i) }; Text(c.name, Modifier.padding(top = 4.dp), 13.sp) } } }
        "palette" -> { Scroller { Engine.PALETTES.forEachIndexed { i, p -> if (i % 2 == 0) Pill(p.name, { pin("palette", i) }, on = q.palette == i) { Swatch(p.bg, p.accent, p.second, p.ink) } } }; Spacer(Modifier.height(8.dp)); Scroller { Engine.PALETTES.forEachIndexed { i, p -> if (i % 2 == 1) Pill(p.name, { pin("palette", i) }, on = q.palette == i) { Swatch(p.bg, p.accent, p.second, p.ink) } } } }
        "font" -> { Scroller { Engine.FONTS.forEachIndexed { i, f -> Pill(f.name, { pin("font", i) }, on = q.font == i, face = d.face(f.name, f.weight)) } }; Slide("Text size", look.pins["textSize"] ?: 32, 24..44) { pin("textSize", it) } }
        "clock" -> { Scroller { Engine.CLOCKS.forEachIndexed { i, c -> Pill(c, { pin("clock", i) }, on = q.clock == i) } }; Colours(q, s.clockColor) { c -> a.change(null) { it.copy(clockColor = c) } }; Slide("Size", look.pins["clockSize"] ?: 32, 14..48) { pin("clockSize", it) } }
        "icon" -> { Scroller { Engine.ICONS.forEachIndexed { i, c -> Pill(if (i == 7) "Real icons" else c.name, { pin("icon", i) }, on = q.icon == i, tag = c.name) } }; Slide("Size", look.pins["iconSize"] ?: 32, 20..46) { pin("iconSize", it) }; Scroller { Pill("Names", { pin("labels", 1) }, on = q.labels); Pill("No names", { pin("labels", 0) }, on = !q.labels) } }
        "wall" -> { Scroller { Engine.WALLS.forEachIndexed { i, c -> Pill(when (i) { 11 -> "Phone's own"; 12 -> "Your photo"; else -> c.name }, { if (i == 12) a.photo() else pin("wall", i) }, on = q.wall == i, tag = c.name) } }
            if (q.wall == 12) Slide("Dim photo", s.prefs.wallDim, 0..80) { v -> a.change("dim") { it.copy(prefs = it.prefs.copy(wallDim = v)) } }
            if (q.wall != 11) { Note("Drawn from your colours. You can also put it behind Android's own screens."); Scroller { Pill("Use on lock screen", { a.wallpaper(true) }); Pill("Use everywhere", { a.wallpaper(false) }) } } }
        "app" -> { val o = s.own[id] ?: Own(); fun set(tag: String?, f: (Own) -> Own) = a.change(tag) { it.own(id, f) }
            if (!id.startsWith(HomeState.FOLDER)) Scroller { Engine.ICONS.forEachIndexed { i, c -> Pill(if (i == 7) "Real icon" else c.name, { set(null) { it.copy(icon = i) } }, on = (o.icon ?: q.icon) == i) } }
            Colours(q, o.color) { c -> set(null) { it.copy(color = c) } }; Slide("Size", o.size ?: 32, 20..46) { v -> set("size$id") { it.copy(size = v) } }; Slide("Shape", o.shape ?: look.s, 0..127) { v -> set("shape$id") { it.copy(shape = v) } }
            Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill("Style all icons", { a.go(Page.Piece("icon")) }, Modifier.weight(1f)); Pill("Take off home", { a.change(null) { h -> h.copy(home = h.home - id) }; a.go(Page.Edit) }, Modifier.weight(1f)) } }
        else -> { val type = Widgets.DEFAULTS.keys.sortedByDescending { it.length }.firstOrNull { id.startsWith(it) }
            if (type != null) { val now = d.picks[id] ?: Widgets.DEFAULTS[type]; Note("What it shows"); Scroller { Widgets.CHOICES.forEach { c -> Pill(c.replaceFirstChar { it.uppercase() }, { a.choose(id, c); if (c in d.missing) a.allow(c) }, on = now == c, tag = c) } } }
            Note("Text"); Slide("Text size", look.pins["textSize"] ?: 32, 24..44) { pin("textSize", it) }; Scroller { Engine.FONTS.forEachIndexed { i, f -> Pill(f.name, { pin("font", i) }, on = q.font == i, face = d.face(f.name, f.weight)) } } }
    }
}
@Composable private fun Colours(q: Derived, cur: Int?, set: (Int?) -> Unit) = Scroller(Modifier.padding(top = 8.dp)) { Pill("Auto", { set(null) }, on = cur == null, tag = "colour auto"); q.spectrum.forEachIndexed { i, c -> Pill("", { set(i) }, Modifier.semantics { contentDescription = "Colour ${i + 1}" }, on = cur == i, tag = "colour $i") { Swatch(c) } } }

@Composable private fun SharePage(d: TrayData, a: TrayActions) { val s = LocalSkin.current
    val code = remember(d.s.look) { ShareCode.encode(d.s.look) }; var text by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }
    Head("This look as a code", { a.go(Page.Dials) })
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { d.qr?.let { Image(it, "QR code of this look", Modifier.size(112.dp).clip(s.small)) }; Text(code.split('-').chunked(3).joinToString("\n") { it.joinToString("-") }, Modifier.weight(1f).testTag("code"), 20.sp, face = d.face("JetBrains Mono", 500)) }
    Scroller(Modifier.padding(top = 12.dp)) { Pill("Copy", { a.copy(code) }); Pill("Send as a picture", a.send, glyph = Glyphs.SHARE); Pill("Scan with the camera", a.camera); Pill("Read one from a picture", a.scan) }
    Row(Modifier.padding(16.dp, 10.dp, 16.dp, 0.dp)) { Pill("Share the whole setup", { a.page("give") }, glyph = Glyphs.LAYERS) }
    Note("Load someone else's", Modifier.padding(top = 10.dp))
    Field(text, { t -> text = t; val whole = Setup.find(t); val k = ShareCode.find(t); if (whole != null) { text = ""; a.setup(whole) } else if (k != null) { a.change(null) { it.copy(look = k) }; text = ""; bad = false; a.go(Page.Dials) } else bad = t.length > 8 }, "Paste a code", Modifier.padding(horizontal = 16.dp))
    Note(if (bad) "That code doesn't match a look. Check for a missing letter." else "The code holds the whole look, but none of your apps. Nothing is uploaded.")
}
