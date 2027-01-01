package com.urujlabs.unplain.ui

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.urujlabs.unplain.core.BoardItem
import com.urujlabs.unplain.core.Search
import com.urujlabs.unplain.core.Shelf
import com.urujlabs.unplain.draw.Now
import com.urujlabs.unplain.draw.Pen
import com.urujlabs.unplain.draw.Readings
import com.urujlabs.unplain.draw.Widgets
import kotlinx.coroutines.launch
import kotlin.math.*

/** Holds widgets that belong to other apps. */
class Host(val ctx: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(ctx); val host = AppWidgetHost(ctx, 0x4c55); private val d = ctx.resources.displayMetrics.density
    fun listen(on: Boolean) { runCatching { if (on) host.startListening() else host.stopListening() } }
    /** Widgets bring a margin of their own on some phones. Without it they all line up and take the look's corners. */
    private val made = HashMap<Int, AppWidgetHostView>()
    /** Builds widgets one at a time while nothing else happens, so their page opens without a hitch. */
    suspend fun prepare(ids: List<Int>) { made.keys.retainAll(ids.toSet()); for (i in ids) if (i !in made) { kotlinx.coroutines.delay(250); view(i) } }
    fun view(id: Int): AppWidgetHostView? = made[id] ?: make(id)?.also { made[id] = it }
    private fun make(id: Int): AppWidgetHostView? = runCatching { manager.getAppWidgetInfo(id)?.let { host.createView(ctx, id, it).apply { setPadding(0, 0, 0, 0) } } }.getOrNull()
    fun remove(id: Int) { made.remove(id); if (id >= 0) runCatching { host.deleteAppWidgetId(id) } }
    /** Whether the widget [w] of another app is really held here, and not by another app under the same number. */
    fun holds(w: BoardItem) = runCatching { w.id in host.appWidgetIds && manager.getAppWidgetInfo(w.id)?.provider?.flattenToString().let { it != null && (w.from == null || w.from == it) } }.getOrDefault(false)
    /** The widget that [from] names, if its app is here. */
    fun choice(from: String?): Choice? = if (from == null) null else runCatching { manager.installedProviders.firstOrNull { it.provider.flattenToString() == from }?.let { val (c, h) = first(it); Choice(it, "", "", c, h) } }.getOrNull()
    /** Lets go of widgets that nothing shows any more. Only when the launcher starts, so that undo can bring one back until then. */
    fun sweep(keep: Set<Int>) { runCatching { host.appWidgetIds.filter { it !in keep }.forEach { remove(it) } } }
    class Choice(val info: AppWidgetProviderInfo, val app: String, val name: String, val cols: Int, val height: Int)
    fun choices(): List<Choice> = runCatching { manager.installedProviders.map { i -> val (c, h) = first(i); Choice(i, runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(i.provider.packageName, 0)).toString() }.getOrDefault(i.provider.packageName), i.loadLabel(ctx.packageManager) ?: "", c, h) } }.getOrDefault(emptyList()).sortedWith(compareBy({ it.app.lowercase() }, { it.name.lowercase() }))
    /** The size a new widget starts at: what its maker asks for, and never the cramped smallest one when it can grow. */
    fun first(i: AppWidgetProviderInfo?): Pair<Int, Int> { if (i == null) return 4 to 182; val s = Build.VERSION.SDK_INT >= 31; return Shelf.size(if (s) i.targetCellWidth else 0, if (s) i.targetCellHeight else 0, (i.minWidth / d).roundToInt(), (i.minHeight / d).roundToInt(), i.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0) }
    fun picture(i: AppWidgetProviderInfo): android.graphics.Bitmap? = runCatching { val p = i.loadPreviewImage(ctx, 0) ?: i.loadIcon(ctx, 0) ?: return null; val w = p.intrinsicWidth.coerceIn(1, 4000); val h = p.intrinsicHeight.coerceIn(1, 4000); val k = min(1f, 420f / max(w, h)); android.graphics.Bitmap.createBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888).also { b -> p.setBounds(0, 0, b.width, b.height); p.draw(android.graphics.Canvas(b)) } }.getOrNull()
    fun size(v: AppWidgetHostView, w: Int, h: Int) { runCatching { if (Build.VERSION.SDK_INT >= 31) v.updateAppWidgetSize(Bundle(), listOf(SizeF(w.toFloat(), h.toFloat()))) else @Suppress("DEPRECATION") v.updateAppWidgetSize(Bundle(), w, h, w, h) } }
}

/** What the launcher's own widgets need to draw themselves. */
class Live(val pen: Pen, val now: Now, val data: Readings, val trims: Map<String, com.urujlabs.unplain.core.Trim> = emptyMap()) {
    fun q(q: com.urujlabs.unplain.core.Derived, id: Int) = com.urujlabs.unplain.core.Engine.trim(q, trims[com.urujlabs.unplain.core.Grid.board(id)])
}
/** The time for a clock with seconds, once a second while it is on screen. Null for everything else, which then never draws again by itself. */
@Composable private fun second(kind: String): Int? { val s = LocalSkin.current; if (!s.q.seconds || !kind.startsWith("clock")) return null; val owner = androidx.compose.ui.platform.LocalView.current
    val v by produceState<Int?>(null) { while (true) { val now = System.currentTimeMillis(); if (owner.isShown && owner.hasWindowFocus()) value = ((now / 1000) % 60).toInt(); kotlinx.coroutines.delay(1000 - now % 1000 + 4) } }; return v }
/** What the widgets of one place can do. [sel] is the one being arranged, or null while they are simply in use. */
class BoardActions(val change: ((List<BoardItem>) -> List<BoardItem>) -> Unit, val select: (Int?) -> Unit, val tap: (String) -> Unit, val tick: () -> Unit, /** Chooses the widget for a spot that waits for one. */ val spot: (Int) -> Unit = {})

private enum class Grab { NONE, MOVE, WIDE, TALL }
/**
 * Widgets fitted together on four columns. Hold one to arrange: then drag it to move it, or drag its right or lower edge to resize it.
 * [tallest] is how high all of them together may get.
 */
@Composable fun Board(all: List<BoardItem>, sel: Int?, host: Host, live: Live?, tallest: Int, a: BoardActions, m: Modifier = Modifier, scroll: ScrollState? = null) = BoxWithConstraints(m.fillMaxWidth()) {
    val s = LocalSkin.current; val gap = Shelf.GAP; val W = maxWidth.value; val col = (W - gap * (Shelf.COLS - 1)) / Shelf.COLS; var draft by remember(all) { mutableStateOf(all) }; val spots = remember(draft) { Shelf.place(draft) }; val tall = Shelf.height(spots); var lift by remember { mutableStateOf<Offset?>(null) }; val scope = rememberCoroutineScope()
    fun wide(c: Int) = c * col + (c - 1) * gap
    fun box(p: Shelf.Spot) = androidx.compose.ui.geometry.Rect(Offset(p.col * (col + gap), p.y.toFloat()), Size(wide(p.item.cols), p.item.height.toFloat()))
    val now by rememberUpdatedState(sel); val list by rememberUpdatedState(spots); val act by rememberUpdatedState(a); val limit by rememberUpdatedState(tallest)
    fun fit(l: List<BoardItem>) = Shelf.height(Shelf.place(l)) <= limit
    Box(Modifier.fillMaxWidth().height(tall.dp).pointerInput(col) { awaitEachGesture {
        val down = awaitFirstDown(false, PointerEventPass.Initial); val u = density; fun at(o: Offset) = Offset(o.x / u, o.y / u)
        val p0 = at(down.position); var what = Grab.NONE; var id = list.firstOrNull { box(it).contains(p0) }?.item?.id
        val cur = now; if (cur == null) { // in use: only a long press is ours
            if (id == null) return@awaitEachGesture
            val left = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val c = e.changes.first(); if (!c.pressed || e.changes.size > 1 || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break }; true }
            if (left != null) return@awaitEachGesture; act.tick(); act.select(id); what = Grab.MOVE
        } else { val e = list.firstOrNull { it.item.id == cur }?.let { box(it) }; down.consume(); val r = 26f
            if (e != null && abs(p0.x - e.right) < r && p0.y > e.top - r && p0.y < e.bottom - r) { what = Grab.WIDE; id = cur } else if (e != null && abs(p0.y - e.bottom) < r && p0.x > e.left - r && p0.x < e.right + r) { what = Grab.TALL; id = cur }
            else if (id == null) return@awaitEachGesture else { if (id != cur) act.select(id); what = Grab.MOVE } }
        val w0 = draft.first { it.id == id }; val b0 = box(list.first { it.item.id == id }); var moved = false
        while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break; c.consume(); if (!c.pressed) break; val p = at(c.position); val go = p - p0; if (!moved && go.getDistance() < 6) continue; moved = true
            when (what) {
                Grab.WIDE -> { val n = ((b0.width + go.x + gap) / (col + gap)).roundToInt().coerceIn(1, Shelf.COLS); val x = draft.map { if (it.id == id) it.copy(cols = n) else it }; if (draft.first { it.id == id }.cols != n && fit(x)) { draft = x; act.tick() } }
                Grab.TALL -> { val h = ((w0.height + go.y) / 4).roundToInt() * 4; val x = draft.map { if (it.id == id) it.copy(height = h.coerceIn(60, 700)) else it }; if (fit(x) || h < draft.first { it.id == id }.height) draft = x }
                else -> { lift = b0.topLeft + go; val mid = b0.center + go; val to = list.firstOrNull { it.item.id != id && box(it).contains(mid) }; if (to != null) { val i = draft.indexOfFirst { it.id == to.item.id }; val l = draft.toMutableList(); val me = l.removeAt(l.indexOfFirst { it.id == id }); l.add(i.coerceAtMost(l.size), me); if (fit(l) && Shelf.place(l).map { it.col to it.y } != list.map { it.col to it.y } || l.map { it.id } != draft.map { it.id }) { draft = l; act.tick() } }
                    scroll?.let { v -> val y = p.y * u - v.value; val edge = 110 * u; if (y > v.viewportSize - edge) scope.launch { v.scrollBy(14 * u) } else if (y < edge && v.value > 0) scope.launch { v.scrollBy(-14 * u) } } }
            } }
        lift = null; if (draft != all) { val d = draft; act.change { old -> val by = d.associateBy { it.id }; d.filter { x -> old.any { it.id == x.id } } + old.filter { it.id !in by } } }
    } }) {
        for (p in spots) key(p.item.id) { val w = p.item; val r = box(p); val mine = w.id == sel; val up = if (mine) lift else null; val still = up != null; val glide = if (still) snap<Float>() else spring(.85f, 500f)
            val x by animateFloatAsState(up?.x ?: r.left, glide, label = "x"); val y by animateFloatAsState(up?.y ?: r.top, glide, label = "y"); val z by animateFloatAsState(if (still) 1.04f else 1f, label = "z")
            Box(Modifier.zIndex(if (mine) 1f else 0f).offset { androidx.compose.ui.unit.IntOffset((x * density).roundToInt(), (y * density).roundToInt()) }.size(r.width.dp, r.height.dp).graphicsLayer { scaleX = z; scaleY = z; alpha = if (still) .9f else 1f }) {
                if (w.isSpot) Spot(r.width, r.height, if (sel == null) ({ act.spot(w.id) }) else null) else if (w.kind.isNotEmpty()) Mine(w, live, if (sel == null) ({ act.tap(w.kind) }) else null)
                else { val v = remember(w.id) { host.view(w.id) }; val set = all.firstOrNull { it.id == w.id }; LaunchedEffect(v, col, set?.cols, set?.height) { if (v != null && set != null) host.size(v, wide(set.cols).roundToInt(), set.height) }
                    Box(Modifier.fillMaxSize().clip(s.card)) { if (v == null) Box(Modifier.fillMaxSize().background(s.soft), Alignment.Center) { Text("This widget's app is gone or updating", Modifier.padding(8.dp), color = s.dim, size = 14.sp, align = androidx.compose.ui.text.style.TextAlign.Center) } else AndroidView({ (v.parent as? android.view.ViewGroup)?.removeView(v); v }, Modifier.fillMaxSize()) } }
                if (sel != null) Canvas(Modifier.fillMaxSize()) { val c = if (mine) s.pop else s.dim; val k = CornerRadius(10.dp.toPx()); drawRoundRect(c, cornerRadius = k, style = Stroke((if (mine) 2.5.dp else 1.2.dp).toPx(), pathEffect = if (mine) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
                    if (mine) { val l = min(44.dp.toPx(), size.height * .5f); val b = 7.dp.toPx(); fun grip(o: Offset, z: Size) { drawRoundRect(s.tray, o - Offset(2.dp.toPx(), 2.dp.toPx()), Size(z.width + 4.dp.toPx(), z.height + 4.dp.toPx()), CornerRadius(b)); drawRoundRect(s.pop, o, z, CornerRadius(b)) }
                        grip(Offset(size.width - b / 2, (size.height - l) / 2), Size(b, l)); grip(Offset((size.width - 44.dp.toPx()) / 2, size.height - b / 2), Size(44.dp.toPx(), b)) } }
            } }
    }
}
/** The kept place of another app's widget, after a move or a backup. It says what it waits for as far as there is room. */
@Composable private fun Spot(w: Float, h: Float, tap: (() -> Unit)?) { val s = LocalSkin.current
    Column(Modifier.fillMaxSize().clip(s.card).background(s.soft).border(1.5.dp, s.soft2, s.card).then(if (tap != null) Modifier.clickable { tap() } else Modifier).semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Add the widget that was here" }.testTag("widget spot").padding(8.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Glyph(Glyphs.PLUS, 26.dp, s.say); if (w > 130 && h > 84) Text("Add your widget again", size = 15.sp, lines = 2, align = androidx.compose.ui.text.style.TextAlign.Center); if (w > 220 && h > 140) Text("Its place and size are kept", size = 13.sp, color = s.dim, lines = 1) } }
/** One of our own widgets, drawn the way the look and its own font and colour say. */
@Composable private fun Mine(w: BoardItem, live: Live?, tap: (() -> Unit)?) { val s = LocalSkin.current; val sec = second(w.kind); Canvas(Modifier.fillMaxSize().then(if (tap != null) Modifier.clickable { tap() } else Modifier).semantics { role = Role.Button; contentDescription = name(w.kind) }.testTag("widget ${name(w.kind)}")) { live?.let { l -> onPhone { k -> l.pen.c = k; k.save(); k.scale(density, density); Widgets.own(l.pen, l.q(s.q, w.id), w.kind, size.width / density, size.height / density, if (w.kind.startsWith("clock")) l.now.at(sec) else l.now, l.data); k.restore() } } } }

/** Widgets on the tidy grid, each where home says. A press goes to the widget; holding one opens it for editing, as with every other piece. */
@Composable fun OnGrid(all: List<BoardItem>, boxes: Map<String, com.urujlabs.unplain.core.Box>, host: Host, live: Live?, editing: Boolean, glide: Boolean, a: BoardActions, /** What a swipe that starts on a widget does. It lies on the widgets alone: anything larger would take the touches from the apps beside them. */ swipes: Modifier = Modifier) { val s = LocalSkin.current; val hold by rememberUpdatedState(a.select); val tick by rememberUpdatedState(a.tick)
    for ((w, b) in all.mapNotNull { w -> boxes[com.urujlabs.unplain.core.Grid.board(w.id)]?.let { w to it } }) key(w.id) { val move = if (glide) spring<Float>(.85f, 500f) else snap(); val x by animateFloatAsState(b.x.toFloat(), move, label = "x"); val y by animateFloatAsState(b.y.toFloat(), move, label = "y")
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((x * density).roundToInt(), (y * density).roundToInt()) }.size(b.w.dp, b.h.dp).then(if (editing) Modifier else swipes.pointerInput(w.id) { awaitEachGesture { val down = awaitFirstDown(false, PointerEventPass.Initial); val left = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val c = e.changes.first(); if (!c.pressed || e.changes.size > 1 || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break }; true }
            if (left != null) return@awaitEachGesture; tick(); hold(w.id); while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes; c.forEach { it.consume() }; if (c.none { it.pressed }) break } } })) {
            if (w.isSpot) Spot(b.w.toFloat(), b.h.toFloat(), { a.spot(w.id) }) else if (w.kind.isNotEmpty()) Mine(w, live, { a.tap(w.kind) }) else { val v = remember(w.id) { host.view(w.id) }; LaunchedEffect(v, b.w, b.h) { if (v != null) { kotlinx.coroutines.delay(120); host.size(v, b.w.roundToInt(), b.h.roundToInt()) } }
                Box(Modifier.fillMaxSize().clip(s.card)) { if (v == null) Box(Modifier.fillMaxSize().background(s.soft), Alignment.Center) { Text("This widget's app is gone or updating", Modifier.padding(8.dp), color = s.dim, size = 14.sp, align = androidx.compose.ui.text.style.TextAlign.Center) } else AndroidView({ (v.parent as? android.view.ViewGroup)?.removeView(v); v }, Modifier.fillMaxSize()) } } } }
}
fun name(kind: String) = Widgets.MINE.find { it.kind == kind }?.name ?: "Widget"

/** The widgets page, one swipe from home. What can be done with a widget shows at the top, however long the page gets. */
@Composable fun BoardPage(all: List<BoardItem>, sel: Int?, host: Host, live: Live?, a: BoardActions, add: () -> Unit, home: (Int) -> Unit, remove: (Int) -> Unit, text: (Int) -> Unit, style: () -> Unit, close: () -> Unit) { val s = LocalSkin.current; val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (sel == null) { Head(if (s.q.layout == 10) "~/widgets" else "Widgets") { Round(Glyphs.STYLE, "Style", style); Round(Glyphs.CLOSE, "Close", close) }; if (all.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Pill("Arrange", { a.select(all.first().id) }); Pill("Add", add, glyph = Glyphs.PLUS, main = true) } }
        else Head("Edit", small = true) { Pill("To home", { home(sel) }, glyph = Glyphs.HOME, tag = "Put on home"); if (sel < 0) Round(Glyphs.EDIT, "Its font", { text(sel) }); Round(Glyphs.TRASH, "Remove", { remove(sel) }); Pill("Done", { a.select(null) }, main = true) }
        if (sel != null) Note("Drag a widget to move it. Drag its right or lower edge to resize it.")
        if (all.isEmpty()) Column(Modifier.fillMaxWidth().padding(16.dp, 24.dp), Arrangement.spacedBy(14.dp)) { Text("Nothing here yet", size = 21.sp, face = s.display); Text("Add widgets from your other apps, or the ones that wear your look. Any of them can also sit on home.", size = 16.sp, color = s.dim); Row { Pill("Add a widget", add, glyph = Glyphs.PLUS, main = true, tag = "Add") } }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp, 8.dp, 16.dp, 20.dp).navigationBarsPadding()) { Board(all, sel, host, live, 100_000, a, scroll = scroll) }
    }
}

/** Every widget there is to add: the launcher's own, drawn in the look, then those of other apps with the picture their maker gave them. */
@Composable fun WidgetPicker(all: List<Host.Choice>?, host: Host, live: Live?, pick: (Host.Choice) -> Unit, mine: (Widgets.Mine) -> Unit, back: () -> Unit) = FullPage("Add a widget", back) { var q by remember { mutableStateOf("") }; val s = LocalSkin.current
    Field(q, { q = it }, "Find a widget", Modifier.padding(horizontal = 16.dp)); val shown = remember(all, q) { all?.filter { q.isBlank() || Search.score(it.app, q) > 0 || Search.score(it.name, q) > 0 }?.groupBy { it.app } }; val own = remember(q) { Widgets.MINE.filter { q.isBlank() || Search.score(it.name, q) > 0 } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)) {
        if (own.isNotEmpty()) item(key = "own") { Column { Text("In your look", Modifier.padding(16.dp, 10.dp, 16.dp, 8.dp), 15.sp, s.dim); Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) { own.forEach { o -> Column(Modifier.clickable { mine(o) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag("own ${o.name}"), Arrangement.spacedBy(6.dp)) { val w = o.cols * 90f - 10; val h = o.height.toFloat(); val k = 112f / 182
            Box(Modifier.height((182 * k).dp).drawBehind { }, Alignment.CenterStart) { Canvas(Modifier.size((w * k).dp, (h * k).dp)) { live?.let { l -> onPhone { n -> l.pen.c = n; n.save(); n.scale(density * k, density * k); Widgets.own(l.pen, s.q, o.kind, w, h, l.now, l.data); n.restore() } } } }; Text(o.name, size = 14.sp, lines = 1) } } } } }
        if (shown == null) item(key = "wait") { Note("Looking for widgets…") } else if (shown.isEmpty() && own.isEmpty()) item(key = "none") { Note("No widget found.") }
        shown?.forEach { (app, l) -> item(key = "a$app") { Text(app, Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), 15.sp, s.dim) }
            items(l.chunked(2), key = { r -> r.first().info.provider.flattenToString() + r.first().info.profile.hashCode() }) { r -> Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) { r.forEach { c -> val img by produceState<ImageBitmap?>(null, c) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { host.picture(c.info) }?.asImageBitmap() }
                Column(Modifier.weight(1f).fillMaxHeight().clip(s.card).background(s.soft).clickable { pick(c) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag(c.name.ifEmpty { c.app }).padding(12.dp), Arrangement.spacedBy(8.dp)) { Box(Modifier.fillMaxWidth().height(96.dp), Alignment.Center) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }; Text(c.name.ifEmpty { c.app }, size = 15.sp, lines = 2); Text("${c.cols} wide, ${(c.height + 10) / 96} high", size = 13.sp, color = s.dim) } }; if (r.size == 1) Spacer(Modifier.weight(1f)) } } }
    }
}

/** For an app that is large enough: whether it shows its news, and what it asks for the first time. */
class NewsAsk(val on: Boolean, val first: Boolean, val set: (Boolean) -> Unit, val answer: (Boolean) -> Unit)
/** Asked once, when an app first gets large enough. It stands clear of that app. */
@Composable fun NewsCard(news: NewsAsk, modifier: Modifier = Modifier) { val s = LocalSkin.current
    Column(modifier.fillMaxWidth().padding(12.dp, 8.dp).clip(s.card).background(s.tray).border(s.stroke.coerceAtLeast(1f).dp, s.soft2, s.card).padding(16.dp).testTag("news ask"), Arrangement.spacedBy(10.dp)) { Text("Large enough to talk", size = 18.sp, face = s.display); Text("It can show its latest message, song or event right here. The words stay in memory only.", size = 15.sp, color = s.dim)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Pill("Show it", { news.answer(true) }, main = true); Pill("Just the icon", { news.answer(false) }) } } }
/** What someone can do with the piece they picked, in the room where the buttons of home usually are, so that nothing of home is covered. */
/** Someone wants to move something on a locked home. It says why nothing happened, and goes on with what they wanted. */
@Composable fun LockAsk(m: Modifier, unlock: () -> Unit, once: () -> Unit, close: () -> Unit) { val s = LocalSkin.current
    Column(m.fillMaxWidth().padding(16.dp).clip(s.card).background(s.tray).border(1.5.dp, s.pop, s.card).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.testTag("lock ask").padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(Glyphs.LOCK, 24.dp, s.say); Text("Home is locked", Modifier.weight(1f), 20.sp, face = s.display); Round(Glyphs.CLOSE, "Keep it locked", close) }
        Text("So nothing on it moves by accident.", size = 16.sp, color = s.dim); Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) { Pill("Unlock", unlock, main = true); Pill("Just this once", once) } } }
@Composable fun ArrangeBar(id: String?, can: Boolean, news: NewsAsk?, lock: () -> Unit, undo: () -> Unit, remove: () -> Unit, more: () -> Unit, widget: () -> Unit, done: () -> Unit) { val s = LocalSkin.current
    Column(Modifier.fillMaxWidth()) {
        var tip by remember { mutableStateOf(true) }; LaunchedEffect(Unit) { kotlinx.coroutines.delay(4000); tip = false }
        androidx.compose.animation.AnimatedVisibility(tip && id == null, Modifier.align(Alignment.CenterHorizontally)) { Text("Tap a piece and pull its edge, or drag it", Modifier.padding(8.dp).clip(s.button).background(s.tray).padding(14.dp, 7.dp), 14.sp, s.dim) }
        Row(Modifier.fillMaxWidth().background(s.tray, s.sheetTop).navigationBarsPadding().padding(16.dp, 6.dp).testTag("arrange bar"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Round(Glyphs.UNDO, "Undo", undo, can)
            if (id == null) Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Pill("Widget", widget, glyph = Glyphs.PLUS, tag = "Add a widget"); Round(Glyphs.LOCK, "Lock home", lock); Round(Glyphs.STYLE, "Style it", more) } else Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Pill("Remove", remove, glyph = Glyphs.CLOSE); if (news != null && !news.first) Pill("News", { news.set(!news.on) }, on = news.on, glyph = Glyphs.BELL, tag = "News on it"); Pill("Style", more, glyph = Glyphs.STYLE, tag = "Style it") }
            Pill("Done", done, main = true)
        }
    }
}
