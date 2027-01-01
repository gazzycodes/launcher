package com.urujlabs.unplain.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.draw.HomePainter
import com.urujlabs.unplain.draw.Item
import kotlin.math.*

/** Draws anything in the panels that should look exactly as it does on home. */
val LocalPainter = staticCompositionLocalOf<HomePainter> { error("no painter") }

/** One app in a list. [share] is how it compares with the first in a ranking, 0 to 1. */
class DrawerApp(val key: String, val name: String, val hidden: Boolean, val frozen: Boolean, val work: Boolean, val alerts: Boolean, val use: Double, val side: String = "", val share: Float? = null, /** As on home: null for nothing waiting, empty for a dot, else how much. */ val badge: String? = null, val left: Float? = null)
/** A command that was understood, with the words to show and what it does. */
/** Something the command bar offers to do. */
@Composable private fun Bid(o: Offer) { val s = LocalSkin.current; Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(s.card).background(s.soft).clickable(onClick = o.run).semantics(mergeDescendants = true) { role = Role.Button }.testTag("offer ${o.title}").padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(s.button).background(s.pop), Alignment.Center) { Glyph(Glyphs.NEXT, 22.dp, s.onPop) }; Column(Modifier.weight(1f)) { Text(o.title, size = 17.sp); if (o.sub.isNotEmpty()) Text(o.sub, size = 14.sp, color = s.dim) } } }
class Offer(val title: String, val sub: String, val run: () -> Unit)

class DrawerActions(val open: (String) -> Unit, val hold: (String) -> Unit, val close: () -> Unit, val offers: (Command, String) -> List<Offer>, val listFor: (Command) -> Pair<String, List<DrawerApp>>?, val web: (String) -> Unit, val style: () -> Unit, val finds: (String) -> List<Offer>, val settings: () -> Unit)

/** One app, drawn by the look's own rules in the place its list gives it. It gives a little when pressed. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun Cell(i: Item, n: Int, s: Slot, open: () -> Unit, hold: () -> Unit) {
    val q = LocalSkin.current.q; val p = LocalPainter.current; val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val z by animateFloatAsState(if (down) (if (s.band || s.plate == null) .97f else .9f) else 1f, spring(.6f, 900f), label = "press")
    // the name under an icon can be pressed too
    val m = s.name; val under = m != null && m.align == 'm' && !m.inside; val x0 = if (under) min(0.0, m!!.x - m.w / 2) else 0.0; val w = if (under) max(s.w, m!!.w) else s.w; val h = if (under) max(s.h, m!!.y + m.size * 1.3) else s.h
    Box(Modifier.offset((s.x + x0).dp, s.y.dp).size(w.dp, h.dp).combinedClickable(src, null, onClick = open, onLongClick = hold).semantics { role = Role.Button; contentDescription = i.name + Item.marks(i.badge, i.left) + (if (i.frozen) ", frozen" else "") }.testTag("app ${i.name}")
        .graphicsLayer { scaleX = z; scaleY = z }.drawBehind { onPhone { k -> k.save(); k.translate((-x0 * density).toFloat(), 0f); p.cell(k, density, q, i, n, s); k.restore() } })
}
/** Where a list goes on beyond its edge it fades out there instead of being cut off. */
@Composable private fun Modifier.softEdges(l: androidx.compose.foundation.lazy.LazyListState): Modifier { val flip by remember(l) { derivedStateOf { l.layoutInfo.reverseLayout } }; val up by remember(l) { derivedStateOf { if (flip) l.canScrollForward else l.canScrollBackward } }; val down by remember(l) { derivedStateOf { if (flip) l.canScrollBackward else l.canScrollForward } }
    val a by animateFloatAsState(if (up) 1f else 0f, androidx.compose.animation.core.tween(160), label = "top"); val b by animateFloatAsState(if (down) 1f else 0f, androidx.compose.animation.core.tween(160), label = "bottom")
    return graphicsLayer { compositingStrategy = if (a > 0f || b > 0f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }.drawWithContent { drawContent(); val h = 22 * density; fun cut(y: Float, k: Float, top: Boolean) { if (k <= 0f) return; val c = listOf(Color.Black.copy(alpha = 1 - k), Color.Black); drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(if (top) c else c.reversed(), y, y + h), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, h), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }; cut(0f, a, true); cut(size.height - h, b, false) } }
/** Apps laid out in the look's own way, as rows of a scrolling list. */
fun LazyListScope.appRows(rows: List<ListRow>, all: List<Item>, open: (String) -> Unit, hold: (String) -> Unit) = itemsIndexed(rows, key = { i, r -> r.apps.firstOrNull()?.let { all.getOrNull(it.first)?.key } ?: "end$i" }) { _, r ->
    val q = LocalSkin.current.q; val p = LocalPainter.current; Box(Modifier.fillMaxWidth().height(r.h.dp).drawBehind { if (r.letter != null || r.deco.isNotEmpty() || r.wave.isNotEmpty()) onPhone { p.behind(it, density, q, r) } }) { r.apps.forEach { (i, s) -> all.getOrNull(i)?.let { a -> key(a.key) { Cell(a, i, s, { open(a.key) }, { hold(a.key) }) } } } }
}

/** Every app, in the look's own layout, with one bar at the thumb that finds apps and runs commands. While [asleep] it is laid out but not shown, and its bar can't be given the focus: Android hands that out whenever this window is back in front, and the keyboard would follow. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun Drawer(asleep: Boolean, apps: List<DrawerApp>?, items: Map<String, Item>, start: String, keyboard: Boolean, soon: List<String>, icon: @Composable (String) -> State<ImageBitmap?>, a: DrawerActions) {
    val s = LocalSkin.current; var q by remember { mutableStateOf(start) }; val focus = remember { FocusRequester() }; val list = rememberLazyListState(); var typing by remember { mutableStateOf(false) }; var letter by remember { mutableStateOf<Char?>(null) }; var sliding by remember { mutableStateOf(false) }; val all = remember(apps) { letters(apps?.filter { !it.hidden }?.map { it.name } ?: emptyList()) }; val view = androidx.compose.ui.platform.LocalView.current
    val focused = androidx.compose.ui.platform.LocalFocusManager.current; LaunchedEffect(asleep) { if (asleep) { focused.clearFocus(true); q = start; letter = null; list.scrollToItem(0) } }
    LaunchedEffect(keyboard) { if (keyboard) runCatching { focus.requestFocus() } }
    val cmd = remember(q) { Commands.parse(q) }; val special = remember(cmd, apps) { cmd?.let { a.listFor(it) } }; val offers = remember(cmd, q, apps) { if (cmd == null) emptyList() else a.offers(cmd, q) }; val finds = remember(q, cmd, apps) { if (q.trim().length < 3 || (cmd != null && cmd !is com.urujlabs.unplain.core.Command.Lock)) emptyList() else a.finds(q) }; val finding = q.isNotBlank() || letter != null
    val shown = remember(q, apps, cmd, letter) { when { apps == null -> emptyList(); special != null -> special.second; letter != null && q.isBlank() -> apps.filter { !it.hidden && initial(it.name) == letter }; q.isBlank() -> apps.filter { !it.hidden }; else -> Search.rank(apps, q, { it.name }, { it.use }).filter { !it.hidden || it.name.equals(q.trim(), true) } } }
    LaunchedEffect(q, letter) { list.scrollToItem(0) }; androidx.activity.compose.BackHandler(letter != null && !asleep) { letter = null }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Head(if (s.q.layout == 10) "~/apps" else "Apps") { if (apps != null && cmd == null) Text(if (finding) "${shown.size} found" else if (shown.size == 1) "1 app" else "${shown.size} apps", Modifier.testTag("how many"), 15.sp, s.dim); Round(Glyphs.STYLE, "Style", a.style); Round(Glyphs.GEAR, "Settings", a.settings) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val w = maxWidth.value.toDouble(); val rows = remember(shown, w, s.q, items) { if (special != null) emptyList() else Lists.rows(s.q, w, shown.map { it.name }, shown.map { it.use }, finding) }; val cells = remember(shown, items) { shown.map { e -> items[e.key] ?: Item(e.key, e.name, null, null) } }
            // when the look changes, the rows do too. The app that was on top stays on top
            val was = remember { arrayOf<Any?>(null, null, null) }; val same = was[1] === shown && was[0] !== rows && was[2] != s.q.layout; val top = if (same) androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { @Suppress("UNCHECKED_CAST") (was[0] as List<ListRow>).getOrNull(list.firstVisibleItemIndex)?.apps?.firstOrNull()?.first ?: 0 } else -1; was[0] = rows; was[1] = shown; was[2] = s.q.layout
            LaunchedEffect(rows) { if (top > 0) rows.indexOfFirst { r -> r.apps.any { it.first >= top } }.takeIf { it >= 0 }?.let { list.scrollToItem(it) } }
            if (apps == null) Note("Reading your apps…")
            // while searching, the best answer sits right above the bar and the keyboard
            LazyColumn(Modifier.fillMaxSize().softEdges(list).testTag("app list"), list, contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp), reverseLayout = finding && special == null) {
                items(offers, key = { "o" + it.title }) { o -> Bid(o) }
                if (special != null) { if (special.first.isNotEmpty()) item(key = "note") { Note(special.first) }; items(shown, key = { it.key }) { e -> Line(e, icon, { a.open(e.key) }, { a.hold(e.key) }) } }
                else { appRows(rows, cells, a.open, a.hold); items(finds, key = { "f" + it.title }) { o -> Bid(o) } }
                if (apps != null && shown.isEmpty() && offers.isEmpty() && finds.isEmpty() && special == null) item(key = "none") { Column { Note("No app called \"${q.trim()}\"."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("Search the web", { a.web(q) }, glyph = Glyphs.SEARCH, main = true) } } }
            } }
        if (sliding || letter != null) Letters(all, letter, sliding) { letter = null }
        // what is usually opened around now, where the thumb already is
        val near = remember(soon, apps) { soon.mapNotNull { k -> apps?.firstOrNull { it.key == k && !it.hidden } }.take(5) }; AnimatedVisibility(near.size >= 3 && !finding && !typing && !sliding) { Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 0.dp).clip(s.card).background(s.soft).let { if (s.lined) it.border(s.stroke.dp, s.soft2, s.card) else it }.semantics { contentDescription = "Usually around now" }.testTag("soon").padding(6.dp, 6.dp), Arrangement.SpaceAround) { near.forEach { e -> val b by icon(e.key); Column(Modifier.weight(1f).clip(s.small).combinedClickable(onClick = { a.open(e.key) }, onLongClick = { a.hold(e.key) }).semantics(mergeDescendants = true) { role = Role.Button; contentDescription = e.name + Item.marks(e.badge, e.left) }.testTag("soon ${e.name}").padding(4.dp, 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Box(Modifier.size(42.dp)) { b?.let { Image(it, null, Modifier.fillMaxSize()) }; Count(e.badge, e.left) }; Text(e.name, Modifier.clearAndSetSemantics {}, size = 12.sp, color = s.dim, lines = 1) } } } }
        AnimatedVisibility(typing || q.isNotBlank()) { Scroller(Modifier.padding(top = 6.dp)) { if (q.isNotEmpty()) Pill("Clear", { q = "" }, glyph = Glyphs.CLOSE); Commands.EXAMPLES.forEach { e -> Pill(e, { q = e }, on = q == e) } } }
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(q, { q = it; letter = null }, "App or command", Modifier.weight(1f).focusProperties { canFocus = !asleep }.pointerInput(all) { if (all.size > 1) { var x = 0f; fun at() { val c = all[((x / size.width) * all.size).toInt().coerceIn(0, all.size - 1)]; if (c != letter) { letter = c; view.tick() } }; detectHorizontalDragGestures(onDragStart = { x = it.x; q = ""; sliding = true; at() }, onDragEnd = { sliding = false }, onDragCancel = { sliding = false }) { ch, _ -> ch.consume(); x = ch.position.x; at() } } }.onFocusChanged { typing = it.isFocused }, focus, onGo = { if (offers.isNotEmpty()) offers.first().run() else if (shown.isNotEmpty()) a.open(shown.first().key) else if (q.isNotBlank()) a.web(q) }); Round(Glyphs.DOWN, "Close", a.close, m = Modifier.height(54.dp)) }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun Line(e: DrawerApp, icon: @Composable (String) -> State<ImageBitmap?>, open: () -> Unit, hold: () -> Unit) { val s = LocalSkin.current; val img by icon(e.key)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(s.card).background(s.soft).drawBehind { e.share?.let { drawRect(s.pop.copy(alpha = .22f), size = size.copy(width = size.width * it.coerceIn(0f, 1f))) } }.combinedClickable(onClick = open, onLongClick = hold).semantics(mergeDescendants = true) { role = Role.Button; contentDescription = e.name + Item.marks(e.badge, e.left) }.testTag("app ${e.name}").padding(10.dp, 7.dp).alpha(if (e.frozen || e.hidden) .6f else 1f), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(44.dp)) { img?.let { Image(it, null, Modifier.fillMaxSize()) }; Count(e.badge, e.left) }; Text(e.name, Modifier.weight(1f), 17.sp, lines = 1); val side = listOf(e.side, if (e.work) "Work" else "", if (e.frozen) "Frozen" else "", if (e.hidden) "Hidden" else "").filter { it.isNotEmpty() }.joinToString(", "); if (side.isNotEmpty()) Text(side, Modifier.padding(end = 4.dp), size = 14.sp, color = s.dim, lines = 1)
    }
}

/** A sheet that rises from the bottom. Pull it down, press beside it, or go back to close it. */
@Composable fun Sheet(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) { val s = LocalSkin.current
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .38f)).clickable(remember { MutableInteractionSource() }, null, onClick = close), Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().widthIn(max = 640.dp).flickAway('d', close).clip(s.sheetTop).background(s.tray).clickable(remember { MutableInteractionSource() }, null) {}.navigationBarsPadding().imePadding().padding(bottom = 12.dp)) { Grip(); content() } } }

/** What opens when an app is held: what the phone knows about it first, then what can be done. */
class MenuItem(val label: String, val end: String = "", val glyph: String? = null, val icon: ImageBitmap? = null, val run: () -> Unit)
/** What an app has waiting, for a look without opening it. [ask] turns that on, and is null when it is on or there is nothing. */
class Waiting(val notes: List<com.urujlabs.unplain.data.Note>, val ask: (() -> Unit)?, val open: (com.urujlabs.unplain.data.Note) -> Unit, val act: (com.urujlabs.unplain.data.Note.Act, String?) -> Unit, val answer: String? = null)
/** One of the marks an icon wears right now, and what it says. [kind] is n for the number, o for the hollow ring, b for the bar, m for the moon, g for the arrow. [why] opens the page that goes into it. */
class Sign(val kind: Char, val text: String, val badge: String? = null, val strong: Float = 1f, val why: (() -> Unit)? = null)
@Composable private fun Signs(all: List<Sign>) { if (all.isEmpty()) return; val s = LocalSkin.current
    Card(Modifier.testTag("marks")) { all.forEach { g -> Row(Modifier.fillMaxWidth().heightIn(min = if (g.why != null) 52.dp else 38.dp).padding(16.dp, 2.dp).semantics(mergeDescendants = g.why == null) {}, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(34.dp, 26.dp), Alignment.Center) { when (g.kind) { 'n' -> Box(Modifier.size(23.dp)) { Count(g.badge) }; 'o' -> Box(Modifier.size(19.dp)) { Count(null, g.strong) }; 'b' -> Box(Modifier.size(26.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(s.soft2), Alignment.CenterStart) { Box(Modifier.size(15.dp, 4.dp).background(s.dim)) }; 'm' -> Glyph(Glyphs.MOON, 17.dp, s.dim); else -> Glyph(Glyphs.UPP, 17.dp, s.dim) } }
        Text(g.text, Modifier.weight(1f), 15.sp, lines = 4); g.why?.let { Pill("Why?", it, tag = "why") } } } } }
@Composable fun HoldMenu(app: Item?, title: String, facts: String, signs: List<Sign>, all: List<MenuItem>, waiting: Waiting, close: () -> Unit) = Sheet(close) { val s = LocalSkin.current; val p = LocalPainter.current; val (first, acts) = all.partition { it.glyph == null }
    Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { if (app != null) Box(Modifier.size(64.dp).drawBehind { onPhone { p.icon(it, density, s.q, app, 0, 64.0) } }); Column(Modifier.weight(1f)) { Text(title, size = 25.sp * s.headSize, lines = 2, face = s.display); if (facts.isNotEmpty()) Text(facts, size = 14.sp, color = s.dim) }; Round(Glyphs.DOWN, "Close", close) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Signs(signs)
        waiting.notes.sortedBy { it.key != waiting.answer }.take(4).forEach { n -> key(n.key) { NoteCard(n, app, title, { waiting.open(n) }, waiting.act, n.key == waiting.answer) } }
        waiting.ask?.let { Card { Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text("See what is waiting without opening it. It stays in memory only.", Modifier.weight(1f), 15.sp, s.dim); Pill("Peek", it, main = true) } } }
        if (first.isNotEmpty()) Card { first.forEach { i -> Row(Modifier.fillMaxWidth().clickable(onClick = i.run).semantics(mergeDescendants = true) { role = Role.Button }.testTag(i.label).heightIn(min = 50.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(26.dp)) { i.icon?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(i.label, Modifier.weight(1f), lines = 1) } } }
        acts.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) { r.forEach { i -> Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 84.dp).clip(s.card).background(s.soft).let { if (s.lined) it.border(s.stroke.dp, s.soft2, s.card) else it }.clickable(onClick = i.run).semantics(mergeDescendants = true) { role = Role.Button }.testTag(i.label).padding(8.dp, 12.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Glyph(i.glyph!!, 22.dp); Text(i.label, size = 13.5.sp, lines = 3, align = androidx.compose.ui.text.style.TextAlign.Center) } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } }
    }
}

class Person(val id: String, val name: String, val app: String, val face: ImageBitmap?)
/** The people an app offers to a home screen. Null while they are being asked for. */
@Composable fun PeoplePanel(all: List<Person>?, pick: (Person) -> Unit, close: () -> Unit) = Sheet(close) { val s = LocalSkin.current; Head("Who should it reach?") { Round(Glyphs.DOWN, "Close", close) }
    if (all == null) Note("Asking the app...") else if (all.isEmpty()) Note("This app hasn't offered anyone yet. Chat apps do that for the people you write to, so write to someone there first and try again.") else { Note("These are the conversations the app itself offers."); LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) { items(all, key = { it.app + it.id }) { p -> Row(Modifier.fillMaxWidth().clickable { pick(p) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag("person ${p.name}").padding(16.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(46.dp).clip(s.button).background(s.soft2)) { p.face?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(p.name, Modifier.weight(1f), 18.sp, lines = 1); Text(p.app, size = 14.sp, color = s.dim) } } } } }
@Composable fun FolderPanel(name: String, apps: List<Item>, rename: (String) -> Unit, open: (String) -> Unit, takeOut: (String) -> Unit, close: () -> Unit) = Sheet(close) { var edit by remember { mutableStateOf(false) }; val s = LocalSkin.current
    Head(name) { Pill(if (edit) "Done" else "Change", { edit = !edit }, on = edit); Round(Glyphs.DOWN, "Close", close) }
    if (edit) { Field(name, { rename(it.take(30)) }, "Folder name", Modifier.fillMaxWidth().padding(horizontal = 16.dp)); Note("Press an app to take it out of the folder.") }
    BoxWithConstraints(Modifier.fillMaxWidth()) { val w = maxWidth.value.toDouble(); val rows = remember(apps, w, s.q) { Lists.rows(s.q, w, apps.map { it.name }, apps.map { 0.0 }, true) }; LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), contentPadding = PaddingValues(top = 8.dp)) { appRows(rows, apps, { if (edit) takeOut(it) else open(it) }, takeOut) } }
}

/** The letters above the search bar while a thumb slides along it. The one under the thumb stands up. */
@Composable private fun Letters(all: List<Char>, now: Char?, live: Boolean, clear: () -> Unit) { val s = LocalSkin.current; val at = all.indexOf(now)
    if (!live) return Row(Modifier.padding(16.dp, 6.dp, 16.dp, 0.dp), Arrangement.spacedBy(8.dp)) { Pill("$now", clear, glyph = Glyphs.CLOSE, on = true, tag = "clear letter") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(74.dp).testTag("letters"), verticalAlignment = Alignment.Bottom) { all.forEachIndexed { i, c -> val far = kotlin.math.abs(i - at); val z by animateFloatAsState(when { at < 0 -> 1f; far == 0 -> 2.6f; far == 1 -> 1.7f; far == 2 -> 1.25f; else -> 1f }, spring(.7f, 900f), label = "letter"); Box(Modifier.weight(1f).height(26.dp).graphicsLayer { scaleX = z; scaleY = z; translationY = -(z - 1) * 13.dp.toPx(); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) }, Alignment.BottomCenter) { Text("$c", size = (if (all.size > 22) 11 else 13).sp, color = if (far == 0) s.say else s.dim, face = s.display) } } } }
