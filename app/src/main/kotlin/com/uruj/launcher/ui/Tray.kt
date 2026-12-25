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
    val change: (String?, (HomeState) -> HomeState) -> Unit, val undo: () -> Unit, val redo: () -> Unit, val shuffle: () -> Unit, /** Locks home or unlocks it. */ val lock: (Boolean) -> Unit, val save: () -> Unit, val go: (Page) -> Unit, val close: () -> Unit,
    val copy: (String) -> Unit, val send: () -> Unit, val scan: () -> Unit, val camera: () -> Unit, val photo: () -> Unit, val wallpaper: (Boolean) -> Unit, val choose: (String, String?) -> Unit, val allow: (String) -> Unit, val drop: (Look) -> Unit, val scenes: () -> Unit, val everyday: () -> Unit, val widget: () -> Unit, val page: (String) -> Unit, val setup: (Setup) -> Unit, /** Opens the list of apps to put into a place of home. */ val fill: (String) -> Unit, /** Moves widgets above and below a look about. */ val arrange: (Int) -> Unit, /** Leaves the tray for home at its full size, with one piece picked. */ val full: (String) -> Unit,
)
class TrayData(val s: HomeState, val q: Derived, val undo: Int, val redo: Int, val name: (String) -> String, val picks: Map<String, String>, val missing: Set<String>, val mini: @Composable (Look) -> State<ImageBitmap?>, val face: (String, Int) -> FontFamily, val qr: ImageBitmap?, val scene: String?, /** What a widget is called, and whether it is one of ours. */ val widget: (Int) -> Pair<String, Boolean>)

@Composable fun Tray(page: Page, d: TrayData, a: TrayActions) {
    val s = LocalSkin.current
    Column(Modifier.fillMaxWidth().flickAway('d', a.close).clip(s.sheetTop).background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.padding(bottom = 12.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) { Grip()
        // whatever is changed now belongs to the scene that is on, on every page of the tray
        if (page !is Page.Share && page !is Page.Scan) d.scene?.let { n -> Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text("You're changing the scene $n", Modifier.weight(1f), 15.sp, LocalSkin.current.dim); Pill("Everyday look", a.everyday) } }
        when (page) { is Page.Dials -> Dials(d, a); is Page.Edit -> Edit(d, a); is Page.Piece -> Piece(page.id, d, a); else -> SharePage(d, a) }
    }
}

@Composable private fun Dials(d: TrayData, a: TrayActions) {
    Head(d.q.name, small = true) { Round(Glyphs.UNDO, "Undo", a.undo, d.undo > 0); Round(Glyphs.REDO, "Redo", a.redo, d.redo > 0); Round(Glyphs.HEART, "Save this look", a.save); Round(Glyphs.DOWN, "Close", a.close) }
    listOf(Triple('d', "Minimal", "Geek"), Triple('e', "Calm", "Loud"), Triple('s', "Soft", "Sharp")).forEach { (k, lo, hi) -> var drag by remember { mutableIntStateOf(0) }; Dial(lo, hi, d.s.look.dial(k), { drag++ }) { v -> a.change("dial$k$drag") { it.copy(look = it.look.dial(k, v)) } } }
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Pill("Shuffle", a.shuffle, Modifier.weight(1.35f), Glyphs.MIX, main = true); Pill("Edit", { a.go(Page.Edit) }, Modifier.weight(.75f)); Pill("Scenes", a.scenes, Modifier.weight(1f)); Round(Glyphs.SHARE, "Share", { a.go(Page.Share) }) }
    Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Pill("Finished sets", { a.page("gallery") }, Modifier.weight(1f), glyph = Glyphs.LAYERS); Pill("Explore", { a.page("explore") }, Modifier.weight(1f), glyph = Glyphs.SEARCH); val shut = d.s.prefs.lockHome; Round(Glyphs.LOCK, if (shut) "Unlock home" else "Lock home", { a.lock(!shut) }, on = shut) }
    val all = remember(d.s.saved) { d.s.saved + ReadyLooks.ALL }; val code = remember(d.s.look) { ShareCode.encode(d.s.look) }
    LazyRow(Modifier.fillMaxWidth().height(112.dp), rememberLazyListState(), PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(all) { i, k -> val on = ShareCode.encode(k) == code; LookCard(k, d, on, (if (i < d.s.saved.size) "Saved look " else "Ready look ") + (if (i < d.s.saved.size) i + 1 else i - d.s.saved.size + 1)) { a.change(null) { it.dress(k) } } } }
    if (d.s.saved.any { ShareCode.encode(it) == code }) Row(Modifier.padding(16.dp, 6.dp, 16.dp, 0.dp)) { Pill("Forget this saved look", { a.drop(d.s.look) }, glyph = Glyphs.TRASH) }
}
@Composable fun LookCard(k: Look, d: TrayData, on: Boolean, label: String, m: Modifier = Modifier, pick: () -> Unit) { val s = LocalSkin.current; val img by d.mini(k); Box(m.size(52.dp, 110.dp).clip(s.small).background(s.soft).border(if (on) 3.dp else 1.dp, if (on) s.pop else s.soft2, s.small).clickable(onClick = pick).semantics { contentDescription = label }.testTag(label)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }

private val PIECES = listOf("layout" to "Layout", "palette" to "Colours", "font" to "Font", "clock" to "Clock", "icon" to "Icons", "wall" to "Wallpaper")
@Composable private fun Edit(d: TrayData, a: TrayActions) {
    val here = "${d.q.layout}/"; val shifted = d.s.nudges.keys.any { it.startsWith(here) } || d.s.stretch.keys.any { it.startsWith(here) }
    Head(if (d.s.prefs.lockHome) "Tap any piece to style it" else "Tap, drag or resize any piece", small = true) { Round(Glyphs.UNDO, "Undo", a.undo, d.undo > 0); Pill("Done", { a.go(Page.Dials) }, main = true) }
    PIECES.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { r.forEach { (k, n) -> Pill(if (k in d.s.look.pins) "$n •" else n, { a.go(Page.Piece(k)) }, Modifier.weight(1f), tag = n) } } }
    val off = d.s.trims.filterValues { it.off }.keys; val shut = d.s.prefs.lockHome
    Scroller(Modifier.padding(bottom = 8.dp)) { Pill(if (shut) "Home is locked" else "Lock home", { a.lock(!shut) }, glyph = Glyphs.LOCK, on = shut, tag = "Lock home"); Pill("Add a widget to home", a.widget, glyph = Glyphs.PLUS); if (off.isNotEmpty()) Pill("Show what you took away", { a.change(null) { h -> off.fold(h) { n, k -> n.trim(k) { it.copy(off = false) } } } }, glyph = Glyphs.EYE) }
    Note("Away from home"); Scroller(Modifier.padding(bottom = 8.dp)) { listOf("ring" to "Camera ring", "lights" to "Edge lights", "wear edge" to "Edge panel", "wear shade" to "Shade", "wear pages" to "Pages").forEach { (k, n) -> Pill(n, { a.page(k) }, glyph = Glyphs.NEXT, tag = "edit $n") } }
    if (shifted) Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pill("Put moved pieces back", { a.change(null) { h -> h.copy(nudges = h.nudges.filterKeys { !it.startsWith(here) }, stretch = h.stretch.filterKeys { !it.startsWith(here) }) } }) }
    Note(if (d.q.layout == Grid.LAYOUT) "Press a + to put an app there. What you change here stays when you turn a dial or shuffle." else "What you change here stays when you turn a dial or shuffle. A dot marks what you changed.")
}

/** The sizes of the tidy grid, what happens when an app leaves, and putting everything side by side again. */
@Composable private fun Places(d: TrayData, a: TrayActions, pin: (String, Int?) -> Unit) { val q = d.q; val s = d.s; val on = q.layout == Grid.LAYOUT
    if (on) { Scroller(Modifier.padding(top = 8.dp)) { Pill("Dock", { a.change(null) { it.copy(look = it.look.pin("dock", if (q.dock) null else 1)) } }, on = q.dock); Grid.SIZES.forEach { (c, r) -> Pill("$c × $r", { a.change(null) { it.copy(look = it.look.pin("cols", c).pin("rows", r)) } }, on = q.cols == c && q.rows == r, tag = "grid $c x $r") } }
        val wide = @Composable { Slide("${q.cols} wide", q.cols, Grid.COLS, 78.dp, "Columns") { pin("cols", it) } }; val high = @Composable { Slide("${q.rows} high", q.rows, Grid.ROWS, 78.dp, "Rows") { pin("rows", it) } }
        // beside each other, as long as the words have room
        if (LocalSkin.current.size > 1.15f) { wide(); high() } else Row { Box(Modifier.weight(1f)) { wide() }; Box(Modifier.weight(1f)) { high() } }; val out = s.unseated.count { !it.startsWith(HomeState.GAP) }
        if (out > 0) Note("$out ${if (out == 1) "piece doesn't" else "pieces don't"} fit this size. ${if (out == 1) "It comes" else "They come"} back on a finer grid.") else if (q.labels && !Grid.named(androidx.compose.ui.platform.LocalView.current.resources.configuration.screenWidthDp.toDouble(), q.cols)) Note("With this many columns only the larger tiles have room for a name.") }
    Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp, 16.dp, 2.dp), Arrangement.spacedBy(8.dp)) { if (!on) Pill("Use a tidy grid", { pin("layout", Grid.LAYOUT) }, glyph = Glyphs.GRID, main = true); Pill("Arrange", { a.change(null) { it.arranged() } }, glyph = Glyphs.LAYERS, tag = "Arrange"); val shut = s.prefs.lockHome; Pill(if (shut) "Locked" else "Lock", { a.lock(!shut) }, glyph = Glyphs.LOCK, on = shut, tag = "Lock home") }
    Note(if (s.prefs.lockHome) "Nothing on home moves, grows or goes until you unlock it. Dials, colours and shuffle still work." else "Arrange puts everything side by side. Lock keeps it all where it is.")
    Note("When an app leaves home", Modifier.padding(top = 6.dp)); OneOf(listOf(Prefs.BOX to "Add box", Prefs.EMPTY to "Empty", Prefs.CLOSE to "Close up"), s.prefs.gaps, Modifier.padding(horizontal = 16.dp)) { v -> a.change(null) { it.copy(prefs = it.prefs.copy(gaps = v)) } }
    Note(when (s.prefs.gaps) { Prefs.BOX -> "Press the box to pick another app."; Prefs.EMPTY -> "The next app you add goes there."; else -> "The apps after it move up." }) }

/** Fonts for one piece, each in its own letters. */
@Composable private fun Fonts(d: TrayData, cur: Int?, set: (Int?) -> Unit) = Scroller { Pill("As the look", { set(null) }, on = cur == null, tag = "font auto"); Engine.FACES.forEachIndexed { i, f -> Pill(f.name, { set(i) }, on = cur == i, face = d.face(f.name, f.small), tag = "font ${f.name}") } }
/** Width and height of one piece: in spots on the grid, and in hundredths of what the look gives it elsewhere. */
@Composable private fun Sizes(id: String, d: TrayData, a: TrayActions) { val s = d.s; val q = d.q; val full = @Composable { Row(Modifier.padding(16.dp, 4.dp)) { Pill("Resize it on home", { a.full(id) }, glyph = Glyphs.LAYERS) } }
    if (q.layout == Grid.LAYOUT) { val c = s.cells[id]; if (c == null) Note("There is no room for it on this grid.") else { Slide("Width", c.w, 1..q.cols) { v -> a.change("size$id") { h -> h.size(id, v, h.cells[id]?.h ?: 1) } }; Slide("Height", c.h, 1..q.rows) { v -> a.change("size$id") { h -> h.size(id, h.cells[id]?.w ?: 1, v) } }; Note("You can also drag its edges. What is in the way steps aside."); full() } }
    else { val z = s.stretch["${q.layout}/$id"] ?: Stretch(); val set = { f: (Stretch) -> Stretch -> a.change("size$id") { it.stretch(q.layout, id, f(it.stretch["${q.layout}/$id"] ?: Stretch())) } }; Slide("Width", z.w.coerceAtMost(250), 40..250) { v -> set { it.copy(w = v, push = true) } }; Slide("Height", z.h.coerceAtMost(250), 40..250) { v -> set { it.copy(h = v, push = true) } }; Note("You can also drag its edges. Its neighbours make room."); full() } }
@Composable private fun Letters(id: String, d: TrayData, a: TrayActions, note: String? = null) { val t = d.s.trims[id] ?: Trim(); Fonts(d, t.font) { v -> a.change(null) { it.trim(id) { x -> x.copy(font = v) } } }; Slide("Text size", t.text ?: d.s.look.pins["textSize"] ?: 32, Trim.TEXT) { v -> a.change("text$id") { it.trim(id) { x -> x.copy(text = v) } } }; note?.let { Note(it) } }

@Composable private fun Piece(id: String, d: TrayData, a: TrayActions) {
    val s = d.s; val look = s.look; val pin = { k: String, v: Int? -> a.change("pin$k") { it.copy(look = it.look.pin(k, v)) } }
    val kind = when { id in PIECES.map { it.first } -> id; id == Trim.NAMES -> id; id.contains('/') || id.startsWith(HomeState.FOLDER) -> "app"; id.startsWith(Grid.BOARD) -> "board"; else -> "widget" }
    val board = if (kind == "board") id.removePrefix(Grid.BOARD).toIntOrNull() ?: 0 else 0; val (called, ours) = if (kind == "board") d.widget(board) else "" to true
    val title = when (kind) { "app" -> d.name(id); "widget" -> if (id == "date") "Date" else "This widget"; "board" -> called; Trim.NAMES -> "App names"; else -> PIECES.first { it.first == kind }.second }
    val own = "${d.q.layout}/$id".let { it in s.nudges || it in s.stretch }; val plain = when (kind) { "app" -> id !in s.own && !own; "widget", "board", Trim.NAMES -> s.trims[id]?.copy(off = false).let { it == null || it.isPlain } && !own; "clock" -> kind !in look.pins && s.clockColor == null && id !in s.trims && !own && "seconds" !in look.pins && "date" !in look.pins; else -> kind !in look.pins }
    Head(title, { a.go(if (id == Trim.NAMES) Page.Piece("font") else Page.Edit) }) {
        if (!plain) Pill("Auto", { a.change(null) { h -> when (kind) { "app" -> h.copy(own = h.own - id).nudge(d.q.layout, id, null).stretch(d.q.layout, id, null); "widget", "board", Trim.NAMES -> h.copy(trims = h.trims - id).nudge(d.q.layout, id, null).stretch(d.q.layout, id, null)
            "clock" -> h.copy(look = h.look.pin("clock", null).pin("clockSize", null).pin("seconds", null).pin("date", null), clockColor = null, trims = h.trims - id).nudge(d.q.layout, id, null).stretch(d.q.layout, id, null); else -> h.copy(look = h.look.pin(kind, null)) } } })
        Round(Glyphs.UNDO, "Undo", a.undo, d.undo > 0)
    }
    if (own) Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pill("Put it back in its place", { a.change(null) { it.nudge(d.q.layout, id, null).stretch(d.q.layout, id, null) } }) }
    val q = d.q; var tab by remember(kind) { mutableIntStateOf(0) }; val grid = q.layout == Grid.LAYOUT
    @Composable fun tabs(vararg t: String) { OneOf(t.mapIndexed { i, n -> i to n }, tab.coerceAtMost(t.size - 1), Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { tab = it } }
    @Composable fun away(label: String, f: () -> Unit) = Pill(label, f, glyph = Glyphs.CLOSE, tag = "Take off home")
    when (kind) {
        "layout" -> { LazyRow(Modifier.fillMaxWidth().height(142.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(Engine.LAYOUTS.indices.sortedBy { if (it == Grid.LAYOUT) -1 else it }) { _, i -> val c = Engine.LAYOUTS[i]; Column(horizontalAlignment = Alignment.CenterHorizontally) { LookCard(look.pin("layout", i), d, q.layout == i, c.name) { pin("layout", i) }; Text(c.name, Modifier.padding(top = 4.dp), 13.sp) } } }; Places(d, a, pin) }
        "palette" -> { Scroller { Engine.PALETTES.forEachIndexed { i, p -> if (i % 2 == 0) Pill(p.name, { pin("palette", i) }, on = q.palette == i) { Swatch(p.bg, p.accent, p.second, p.ink) } } }; Spacer(Modifier.height(8.dp)); Scroller { Engine.PALETTES.forEachIndexed { i, p -> if (i % 2 == 1) Pill(p.name, { pin("palette", i) }, on = q.palette == i) { Swatch(p.bg, p.accent, p.second, p.ink) } } } }
        "font" -> { Scroller { Engine.FONTS.forEachIndexed { i, f -> Pill(f.name, { pin("font", i) }, on = q.font == i, face = d.face(f.name, f.weight)) } }; Slide("Text size", look.pins["textSize"] ?: 32, 24..44) { pin("textSize", it) }
            Row(Modifier.padding(16.dp, 4.dp)) { Pill("Another font for app names", { a.go(Page.Piece(Trim.NAMES)) }, glyph = Glyphs.NEXT, tag = "App names") }; Note("Any single app, widget or the clock can have its own as well. Tap it to choose.") }
        Trim.NAMES -> Letters(id, d, a, "For the names of all apps on home. One app can still have its own.")
        "clock" -> { tabs("Style", "Size", "Text")
            when (tab) { 0 -> { Scroller { Engine.CLOCKS.forEachIndexed { i, c -> Pill(c, { pin("clock", i) }, on = q.clock == i) } }; Scroller(Modifier.padding(top = 8.dp)) { Pill("Seconds", { pin("seconds", if (q.seconds) null else 1) }, on = q.seconds, glyph = Glyphs.CLOCKG); val inside = com.uruj.launcher.draw.Clock.dated(q); Pill("Date in the clock", { pin("date", if (inside) (if (grid) 0 else null) else if (grid) null else 1) }, on = inside); if (!grid) Pill("No date", { pin("date", if (q.dateAt == 0) null else 0) }, on = q.dateAt == 0) }; Colours(q, s.clockColor) { c -> a.change(null) { it.copy(clockColor = c) } }; if (q.seconds) Note("They stay on in every look, and tick only while home is on screen.") }
                1 -> { Slide("Digits", look.pins["clockSize"] ?: 32, 14..48) { pin("clockSize", it) }; Sizes(id, d, a) }
                else -> Letters(id, d, a, if (q.clock in 3..5) "This style draws its own numbers, so the font shows in the date." else null) }
            Row(Modifier.padding(16.dp, 6.dp)) { away("Take it off home") { a.change(null) { it.trim(id) { t -> t.copy(off = true) } }; a.go(Page.Edit) } } }
        "icon" -> { Scroller { Engine.ICONS.forEachIndexed { i, c -> Pill(if (i == 7) "Real icons" else c.name, { pin("icon", i) }, on = q.icon == i, tag = c.name) } }; Slide("Size", look.pins["iconSize"] ?: 32, 20..46) { pin("iconSize", it) }; Scroller { Pill("Names", { pin("labels", 1) }, on = q.labels); Pill("No names", { pin("labels", 0) }, on = !q.labels); Pill("Font of the names", { a.go(Page.Piece(Trim.NAMES)) }, glyph = Glyphs.NEXT) } }
        "wall" -> { Scroller { Engine.WALLS.forEachIndexed { i, c -> Pill(when (i) { 11 -> "Phone's own"; 12 -> "Your photo"; else -> c.name }, { if (i == 12) a.photo() else pin("wall", i) }, on = q.wall == i, tag = c.name) } }
            if (q.wall == 11) Slide("Shade", s.prefs.wallDim, 0..80, tag = "Shade behind the clock and dock") { v -> a.change("dim") { it.copy(prefs = it.prefs.copy(wallDim = v)) } }
            if (q.wall == 12) Slide("Dim photo", s.prefs.wallDim, 0..80) { v -> a.change("dim") { it.copy(prefs = it.prefs.copy(wallDim = v)) } }
            if (q.wall != 11) { Note("Drawn from your colours. You can also put it behind Android's own screens."); Scroller { Pill("Use on lock screen", { a.wallpaper(true) }); Pill("Use everywhere", { a.wallpaper(false) }) } } }
        "app" -> { val o = s.own[id] ?: Own(); val set = { tag: String?, f: (Own) -> Own -> a.change(tag) { it.own(id, f) } }; val lines = q.layout in intArrayOf(0, 3, 10); val shown = q.labels || lines
            tabs("Icon", "Size", "Name")
            when (tab) { 0 -> { if (!id.startsWith(HomeState.FOLDER)) Scroller { Engine.ICONS.forEachIndexed { i, c -> Pill(if (i == 7) "Real icon" else c.name, { set(null) { it.copy(icon = i) } }, on = (o.icon ?: q.icon) == i) } }; Colours(q, o.color) { c -> set(null) { it.copy(color = c) } }; if (!lines) Slide("Shape", o.shape ?: look.s, 0..127) { v -> set("shape$id") { it.copy(shape = v) } } }
                1 -> { if (lines) Note("This look sets its apps as lines of text, so their size is the size of the name.") else Slide("Icon", o.size ?: 32, if (q.layout == 7 || q.layout == 8 || s.cells[id].let { grid && it != null && it.w * it.h > 1 }) 20..46 else HomeView.ICON) { v -> set("size$id") { it.copy(size = v) } }; if (grid || q.layout == 7 || q.layout == 8) Sizes(id, d, a) else if (!lines) Note("You can also drag its corner.") }
                else -> { if (!shown) Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pill("Show names", { pin("labels", 1) }, main = true) }; Fonts(d, o.font ?: s.trims[Trim.NAMES]?.font) { v -> set(null) { it.copy(font = v) } }; Slide("Text size", o.text ?: s.trims[Trim.NAMES]?.text ?: 32, Trim.TEXT) { v -> set("text$id") { it.copy(text = v) } } } }
            Scroller(Modifier.padding(top = 6.dp)) { if (id in s.home) away("Take off home") { a.change(null) { h -> h.leave(id) }; a.go(Page.Edit) }; if (tab == 2) Pill("Font for all names", { a.go(Page.Piece(Trim.NAMES)) }, glyph = Glyphs.NEXT) else Pill("Style all icons", { a.go(Page.Piece("icon")) }, glyph = Glyphs.NEXT) } }
        "board" -> { val w = s.board.find { it.id == board }; if (w == null) Note("This widget is gone.") else { if (ours) tabs("Size", "Text"); if (tab == 0 || !ours) { if (grid && w.at != BoardItem.PAGE) Sizes(id, d, a) else Row(Modifier.padding(16.dp, 4.dp)) { Pill("Move or resize it", { a.arrange(board) }, glyph = Glyphs.GRIP) } } else { Letters(id, d, a); Colours(q, s.trims[id]?.color) { c -> a.change(null) { it.trim(id) { t -> t.copy(color = c) } } } }
            if (!ours) Note("Its own app draws it, so its font and colours are up to that app.") } }
        else -> { val type = Widgets.DEFAULTS.keys.sortedByDescending { it.length }.firstOrNull { id.startsWith(it) }; val t = if (type == null) listOf("Text", "Size") else listOf("Shows", "Text", "Size"); tabs(*t.toTypedArray())
            when (t[tab.coerceAtMost(t.size - 1)]) { "Shows" -> { val now = d.picks[id] ?: Widgets.DEFAULTS[type]; Scroller { Widgets.CHOICES.forEach { c -> Pill(c.replaceFirstChar { it.uppercase() }, { a.choose(id, c); if (c in d.missing) a.allow(c) }, on = now == c, tag = c) } } }
                "Text" -> { Letters(id, d, a); Colours(q, s.trims[id]?.color) { c -> a.change(null) { it.trim(id) { x -> x.copy(color = c) } } } }; else -> Sizes(id, d, a) }
            Scroller(Modifier.padding(top = 6.dp)) { away("Take it off home") { if (id == "date") pin("date", 0) else a.change(null) { it.trim(id) { x -> x.copy(off = true) } }; a.go(Page.Edit) }; if (id == "date") Pill("Put it in the clock", { pin("date", 1); a.go(Page.Piece("clock")) }, glyph = Glyphs.CLOCKG) } }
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
