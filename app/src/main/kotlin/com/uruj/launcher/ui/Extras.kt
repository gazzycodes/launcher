package com.uruj.launcher.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.uruj.launcher.EdgeTools
import com.uruj.launcher.core.Prefs
import com.uruj.launcher.core.Search
import com.uruj.launcher.draw.Ring
import kotlinx.coroutines.delay
import kotlin.math.*

/** What the ring on a preview is acting out. */
private enum class Act(val words: String) { REST("Resting"), NOTE("Notification"), RINGS("Ringing"), CALL("In a call"), POWER("Charging") }

/** The front camera with the ring round it, large enough to judge. It moves only while something is being shown. */
@Composable private fun RingStage(p: Prefs, act: Act, once: Int, m: Modifier, big: Float = 2.6f) { val s = LocalSkin.current; val t = remember { Animatable(0f) }
    LaunchedEffect(act, once, p.ringMove) { t.snapTo(0f); val calm = p.ringMove > 0; suspend fun run(ms: Int) { t.snapTo(0f); t.animateTo(1f, tween(ms, easing = LinearEasing)) }
        when (act) { Act.REST -> Unit; Act.NOTE -> { repeat(if (calm) 1 else 3) { run(if (calm) 1700 else 1000) }; t.snapTo(0f) }; Act.POWER -> { run(1200); t.snapTo(1f) }; Act.RINGS -> { repeat(6) { if (p.ringMove < 2) run(if (calm) 1900 else 1150); delay(250) }; t.snapTo(0f) }; Act.CALL -> { repeat(5) { if (p.ringMove < 2) run(if (calm) 2600 else 1700); t.snapTo(0f); delay(900) } } } }
    Canvas(m) { val art = Ring(density * big); val hole = 11.5f * density * big; val r = hole + (3 + p.ringSize * .12f) * density * big; art.look(s.q, p.ringKind, p.ringTint, p.ringColor, p.ringWide, r); val x = size.width / 2; val y = size.height / 2; val k = t.value
        onPhone { c -> val seen = if (p.ringRests && act == Act.REST) .16f else 1f; val lv = if (p.ringBattery) .64f else null
            when (act) { Act.NOTE -> art.draw(c, x, y, seen, lv, glow = sin(k * PI).toFloat().coerceAtLeast(0f)); Act.POWER -> art.draw(c, x, y, seen, lv, drawn = 1 - (1 - k) * (1 - k)); Act.RINGS -> art.draw(c, x, y, seen, lv, glow = if (k > 0) max(0f, 1 - k * 3) * .8f else 0f, ripple = if (k > 0) k else -1f); Act.CALL -> art.draw(c, x, y, seen, lv, lap = if (k > 0 && k < 1) k else -1f); else -> art.draw(c, x, y, seen, lv) } }
        drawCircle(Color.Black, hole, Offset(x, y)); drawCircle(Color(0xff1b2430), hole * .42f, Offset(x, y)); drawCircle(Color(0xff3d5570), hole * .13f, Offset(x - hole * .12f, y - hole * .12f)) } }

/** The ring's own editor. The ring stays in sight at the top and shows every change at once. */
@Composable fun RingPage(p: Prefs, set: ((Prefs) -> Prefs) -> Unit, real: (() -> Unit)?, card: () -> Unit, back: () -> Unit) = FullPage("Camera ring", back) { val s = LocalSkin.current; var act by remember { mutableStateOf(Act.REST) }; var once by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().padding(16.dp, 0.dp).clip(s.card).background(s.soft)) { RingStage(p, act, once, Modifier.fillMaxWidth().height(172.dp).semantics { contentDescription = "The ring, ${act.words.lowercase()}" }.testTag("ring stage"))
        Text("Press one to see it:", Modifier.padding(16.dp, 0.dp), 14.sp, s.dim); Scroller(Modifier.padding(vertical = 10.dp)) { Act.entries.drop(1).forEach { a -> Pill(a.words, { act = a; once++ }, on = act == a) } } }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        Sub("Style"); Scroller { listOf(Ring.AUTO to "Match the look", Ring.LINE to "Line", Ring.DOUBLE to "Double", Ring.GAPS to "Segments", Ring.DOTS to "Dots", Ring.FRAME to "Frame", Ring.HALO to "Halo").forEach { (k, n) -> Pick(n, p.ringKind == k, { set { it.copy(ringKind = k) } }) { Canvas(Modifier.size(44.dp)) { val g = Ring(density); g.look(s.q, k, p.ringTint, p.ringColor, 50, 13 * density); onPhone { c -> g.draw(c, size.width / 2, size.height / 2, 1f, null) } } } } }
        Sub("Colour"); Scroller { listOf("Accent" to 0, "Second" to 1, "White" to 2, "Both" to 3).forEach { (n, k) -> Pill(n, { set { it.copy(ringTint = k, ringColor = null) } }, on = p.ringColor == null && p.ringTint == k) }; Pill("My own", { set { it.copy(ringColor = it.ringColor ?: (s.q.accent and 0xffffff)) } }, on = p.ringColor != null) }
        p.ringColor?.let { c -> Hues(c) { v -> set { it.copy(ringColor = v) } } }
        Sub("Size and place"); Slide("Size", p.ringSize, 0..100) { v -> set { it.copy(ringSize = v) } }; Slide("Thickness", p.ringWide, 0..100) { v -> set { it.copy(ringWide = v) } }; Slide("Up or down", p.ringDown, 0..100) { v -> set { it.copy(ringDown = v) } }
        Sub("Movement"); Box(Modifier.padding(16.dp, 4.dp)) { OneOf(listOf(0 to "Lively", 1 to "Calm", 2 to "Hardly"), p.ringMove) { v -> set { it.copy(ringMove = v) } } }
        Card { Go("The card it opens", "Background, colours, blur, shape and size", onClick = card) }
        Sub("What it does"); Card { Switch("Show the battery", "The ring fills up as far as the battery is", p.ringBattery) { v -> set { it.copy(ringBattery = v) } }; Switch("Calls", "Ripples while the phone rings, and a light that runs round while you talk. It stops when the call ends", p.ringCalls) { v -> set { it.copy(ringCalls = v) } }; Switch("Notifications", "Lights up when one arrives", p.ringNotes) { v -> set { it.copy(ringNotes = v) } }; Switch("Charging", "Runs round once when the charger goes in", p.ringPower) { v -> set { it.copy(ringPower = v) } }; Switch("Hide while nothing happens", "The ring shows only for the things above", p.ringRests) { v -> set { it.copy(ringRests = v) } } }
        Note("Tap right under the camera for what is playing and what is next, pull there for notifications, and hold there to come back here. With the accessibility extras on, the ring itself takes all three. It notices calls in the phone app, WhatsApp, Meet and most others, but not who is calling.")
        Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { if (real != null) Pill("Play it on the real ring", real, main = true); Pill("Start again", { set { it.copy(ringKind = 0, ringTint = 0, ringColor = null, ringSize = 20, ringWide = 50, ringDown = 50, ringMove = 0, ringBattery = false, ringCalls = true, ringNotes = true, ringPower = true, ringRests = false) } }) }
    } }
@Composable private fun Sub(t: String) = Text(t, Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), 15.sp, LocalSkin.current.say)

/** A small picture to choose, with its name under it. */
@Composable fun Pick(name: String, on: Boolean, press: () -> Unit, picture: @Composable () -> Unit) { val s = LocalSkin.current; Column(Modifier.widthIn(min = 84.dp).clip(s.card).background(s.soft).border(if (on) 2.5.dp else 1.dp, if (on) s.pop else s.soft2.copy(alpha = .5f), s.card).clickable(onClick = press).semantics(mergeDescendants = true) { role = Role.Button; selected = on }.testTag(name).padding(10.dp, 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { picture(); Text(name, size = 13.sp, lines = 1) } }

/** Any colour: a bar of hues, and how light it is. */
@Composable fun Hues(c: Int, pick: (Int) -> Unit) { val hsv = FloatArray(3); android.graphics.Color.colorToHSV(c or (0xff shl 24), hsv); var h by remember { mutableFloatStateOf(hsv[0]) }; var l by remember { mutableFloatStateOf(if (hsv[1] < .98f) 1 - hsv[1] / 2 else hsv[2] / 2) }; val s = LocalSkin.current; val out by rememberUpdatedState(pick)
    // lower half: from black to the full colour. Upper half: from the full colour to white
    fun made() = android.graphics.Color.HSVToColor(floatArrayOf(h, if (l > .5f) (1 - l) * 2 else 1f, if (l > .5f) 1f else l * 2)) and 0xffffff
    @Composable fun bar(name: String, at: Float, brush: Brush, move: (Float) -> Unit) { val go by rememberUpdatedState(move); Canvas(Modifier.fillMaxWidth().padding(16.dp, 5.dp).height(40.dp).semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f); setProgress { go(it.coerceIn(0f, 1f)); true } }.testTag(name)
        .pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { go((it.x / size.width).coerceIn(0f, 1f)) }) { ch, _ -> ch.consume(); go((ch.position.x / size.width).coerceIn(0f, 1f)) } }.pointerInput(Unit) { detectTapGestures { go((it.x / size.width).coerceIn(0f, 1f)) } }) {
        val r = 13.dp.toPx(); val y = size.height / 2; drawRoundRect(brush, Offset(0f, y - 9.dp.toPx()), Size(size.width, 18.dp.toPx()), CornerRadius(9.dp.toPx())); val x = r + at * (size.width - 2 * r); drawCircle(Color.White, r, Offset(x, y)); drawCircle(Skin.c(made()), r - 3.dp.toPx(), Offset(x, y)); drawCircle(s.soft2, r, Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) } }
    bar("Hue", h / 360f, Brush.horizontalGradient(List(13) { Color.hsv((it * 30f).coerceAtMost(359.9f), .9f, 1f) })) { h = (it * 360).coerceAtMost(359.9f); out(made()) }
    bar("Dark to light", l, Brush.horizontalGradient(listOf(Color.Black, Color.hsv(h, 1f, 1f), Color.White))) { l = it.coerceIn(.08f, .97f); out(made()) } }

/** One thing in the edge panel, for its own page. */
class EdgeEntry(val key: String, val name: String, val glyph: String?)

/** The edge panel's page: where it sits and how it looks first, then what is in it. */
@Composable fun EdgePage(p: Prefs, list: List<EdgeEntry>, icon: @Composable (String) -> State<ImageBitmap?>, set: ((Prefs) -> Prefs) -> Unit, add: () -> Unit, wear: () -> Unit, back: () -> Unit) = FullPage("Edge panel", back, { Pill("Add", add, glyph = Glyphs.PLUS, main = true) }) { val s = LocalSkin.current; val now by rememberUpdatedState(list); var drag by remember { mutableIntStateOf(-1) }; var off by remember { mutableFloatStateOf(0f) }
    fun put(l: List<String>) = set { it.copy(edgeItems = l) }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        Card { Box(Modifier.padding(14.dp, 6.dp)) { OneOf(listOf(true to "Left side", false to "Right side"), p.edgeLeft) { v -> set { it.copy(edgeLeft = v) } } }; Slide("Height", p.edgeAt, 0..100) { v -> set { it.copy(edgeAt = v) } }; Slide("Line shows", p.edgeLine, 0..100) { v -> set { it.copy(edgeLine = v) } }; Go("How it looks", "Background, colours, blur, shape and size", onClick = wear) }
        Sub("In the panel, top to bottom"); Note(if (list.isEmpty()) "It's empty. Press Add." else "Drag the handle to move one. ${list.size} of ${Prefs.EDGE_MOST}.")
        list.forEachIndexed { i, e -> key(e.key) { val up = drag == i; Row(Modifier.fillMaxWidth().zIndex(if (up) 1f else 0f).offset { androidx.compose.ui.unit.IntOffset(0, if (up) off.roundToInt() else 0) }.padding(16.dp, 3.dp).height(58.dp).clip(s.card).background(if (up) s.soft2 else s.soft).testTag("edge ${e.name}").padding(horizontal = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).semantics { contentDescription = "Move ${e.name}" }.testTag("move ${e.name}").pointerInput(e.key) { val h = 64.dp.toPx(); detectDragGestures(onDragStart = { drag = now.indexOfFirst { it.key == e.key }; off = 0f }, onDragEnd = { drag = -1; off = 0f }, onDragCancel = { drag = -1; off = 0f }) { ch, m -> ch.consume(); off += m.y; val to = drag + (off / h).roundToInt(); if (drag >= 0 && to != drag && to in now.indices) { val l = now.map { it.key }.toMutableList(); l.add(to, l.removeAt(drag)); off -= (to - drag) * h; drag = to; put(l) } } }, Alignment.Center) { Glyph(Glyphs.GRIP, 22.dp, s.dim) }
            Box(Modifier.size(40.dp), Alignment.Center) { if (e.glyph != null) Glyph(e.glyph, 24.dp) else { val b by icon(e.key); b?.let { Image(it, null, Modifier.fillMaxSize()) } } }; Text(e.name, Modifier.weight(1f), 17.sp, lines = 1)
            Box(Modifier.size(44.dp).clip(s.button).clickable { put(now.map { it.key } - e.key) }.semantics { contentDescription = "Take out ${e.name}"; role = Role.Button }.testTag("out ${e.name}"), Alignment.Center) { Glyph(Glyphs.CLOSE, 18.dp, s.dim) } } } }
        if (p.edgeItems != null) Row(Modifier.padding(16.dp, 10.dp)) { Pill("Start again", { set { it.copy(edgeItems = null) } }) }
    } }

/** Everything that can go in the edge panel. What is in it already has a tick. */
@Composable fun EdgeAdd(inside: List<String>, extras: Boolean, apps: List<DrawerApp>, icon: @Composable (String) -> State<ImageBitmap?>, flip: (String) -> Unit, back: () -> Unit) = FullPage("Add to the panel", back, { Pill("Done", back, main = true) }) { var q by remember { mutableStateOf("") }; val s = LocalSkin.current
    Field(q, { q = it }, "Find an app or a tool", Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)); val full = inside.size >= Prefs.EDGE_MOST; if (full) Note("The panel is full. Press one with a tick to take it out."); val tools = EdgeTools.ALL.filter { q.isBlank() || it.name.contains(q.trim(), true) }; val shown = Search.rank(apps, q, { it.name })
    @Composable fun line(k: String, name: String, glyph: String?, sub: String?) { val on = k in inside; Row(Modifier.fillMaxWidth().padding(16.dp, 3.dp).clip(s.card).background(if (on) s.soft2.copy(alpha = .6f) else s.soft).clickable(enabled = on || !full) { flip(k) }.semantics(mergeDescendants = true) { role = Role.Checkbox; selected = on }.testTag("pick $name").padding(10.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(44.dp), Alignment.Center) { if (glyph != null) Glyph(glyph, 24.dp) else { val b by icon(k); b?.let { Image(it, null, Modifier.fillMaxSize()) } } }; Column(Modifier.weight(1f)) { Text(name, size = 17.sp, lines = 1); if (sub != null) Text(sub, size = 13.sp, color = s.dim, lines = 1) }; Glyph(if (on) Glyphs.CHECK else Glyphs.PLUS, 22.dp, if (on) s.say else s.dim) } }
    LazyColumn(contentPadding = PaddingValues(bottom = 60.dp)) { if (tools.isNotEmpty()) { item { Sub("Tools") }; items(tools, key = { it.key }) { line(it.key, it.name, it.glyph, if (!extras && it.key in EdgeTools.NEEDS) "Needs the accessibility extras" else null) } }; if (shown.isNotEmpty()) { item { Sub("Apps") }; items(shown, key = { it.key }) { line(it.key, it.name, null, null) } }; if (tools.isEmpty() && shown.isEmpty()) item { Note("Nothing found.") } } }

/** A feature says what it is, once, right where it is. */
@Composable fun Hint(title: String, text: String, m: Modifier, tryIt: (() -> Unit)?, change: () -> Unit, word: String = "Change it", done: () -> Unit) { val s = LocalSkin.current
    Column(m.fillMaxWidth().padding(16.dp).clip(s.card).background(s.tray).border(1.5.dp, s.pop, s.card).testTag("hint").padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f), 20.sp, face = s.display); Round(Glyphs.CLOSE, "Got it", done) }; Text(text, size = 16.sp, color = s.dim); if (tryIt != null || word.isNotEmpty()) Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) { if (tryIt != null) Pill("Try it", tryIt, main = true); if (word.isNotEmpty()) Pill(word, change, main = tryIt == null) } } }
