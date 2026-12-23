package com.uruj.launcher.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uruj.launcher.core.Prefs
import com.uruj.launcher.core.Theme
import kotlin.math.*

/** One thing the launcher can do. [on] is null when it isn't something to switch. */
class Feature(val id: String, val title: String, val text: String, val open: String, val word: String, val on: Boolean? = null)
fun features(p: Prefs) = listOf(
    Feature("dials", "Three dials change everything", "Minimal to geek, calm to loud, soft to sharp. Layout, colours, font, icons and wallpaper move together.", "style", "Turn them"),
    Feature("shuffle", "Shuffle", "A new look in one press. It learns what you keep.", "gallery", "See finished sets"),
    Feature("hold", "Hold anything to change it", "An icon, the clock, a widget, the ring, the edge panel. Only that piece changes, and undo brings it back.", "style", "Try it on home"),
    Feature("swipe", "Pages follow your finger", "Up for apps, left for widgets, down for notifications. Any way out leads home, and every swipe can do something else.", "gestures", "Choose the swipes"),
    Feature("double", "Two taps lock the phone", "On any empty spot of home. It needs one permission, or Shizuku.", "gestures", "Choose what it does"),
    Feature("ring", "Camera ring", "Lights up for notifications and moves during calls. It opens a card with what is playing and what is next.", "ring", "Change it", p.ring),
    Feature("lights", "Edge lights", "Light runs along the edges of the screen for notifications, calls and charging, in your look's colours.", "lights", "Change them", p.lights),
    Feature("edge", "Edge panel", "Pull the thin line at the edge, slide to an app and let go. Up to 24 apps and tools, over every app.", "edge", "Choose what's in it", p.edge),
    Feature("shade", "Your own notification shade", "Notifications and switches in your look, on home and over other apps.", "over", "Set it up", p.shade),
    Feature("command", "Type instead of looking", "Find an app, set a timer, do a sum, or type \"more minimal\".", "command", "Type something"),
    Feature("letters", "Slide to a letter", "Slide a thumb along the search bar. The apps with that letter gather right above it.", "apps", "Open the apps"),
    Feature("soon", "What you open around now", "A small row above the search bar with the apps you usually want at this hour. It needs usage access, and nothing is kept.", "apps", "Open the apps", p.soon),
    Feature("scenes", "Scenes", "Home changes by itself: at night, at work, with headphones on, or after an app you just left.", "scenes", "Make one"),
    Feature("widgets", "Widgets that wear your look", "From any app, or our own. Drag an edge to resize them, and put them on home.", "board", "Open widgets"),
    Feature("icons", "Icons that say something", "A ring for time spent, a dot or number for what waits, a small moon for apps you stopped using.", "icons", "Icons and badges"),
    Feature("peek", "Peek into an app", "Hold an app with a badge to read what waits, answer it or clear it, without opening the app.", "icons", "Icons and badges", p.peek),
    Feature("pieces", "Style every piece", "The card, the panel, the shade and all pages: background, blur, colour, shape, size and outline.", "wear pages", "Style the pages"),
    Feature("give", "Give your setup to someone", "All of it as a file or a code, with none of your apps, places or habits in it.", "give", "Share it"),
    Feature("power", "Power tools", "Freeze apps, colour the whole phone, hide status bar icons. Needs Shizuku, no root.", "power", "Have a look"),
)

/** Everything there is, each with a small moving picture. A picture moves only while it is on screen, a few times, and rests after that. */
@Composable fun ExplorePage(p: Prefs, flip: (String, Boolean) -> Unit, page: (String) -> Unit, again: () -> Unit, back: () -> Unit) = FullPage("Explore", back) { val all = features(p); val s = LocalSkin.current; val list = rememberLazyListState()
    // the one or two nearest the middle move, so there is never a whole screen of movement
    val live by remember { derivedStateOf { val v = list.layoutInfo; val mid = (v.viewportStartOffset + v.viewportEndOffset) / 2; v.visibleItemsInfo.filter { it.key is String && (it.key as String).startsWith("f ") }.sortedBy { abs(it.offset + it.size / 2 - mid) }.take(2).map { it.key as String }.toSet() } }
    LazyColumn(Modifier.fillMaxSize().testTag("explore"), list, contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(all, key = { "f " + it.id }) { f -> Column(Modifier.fillMaxWidth().clip(s.card).background(s.soft).let { if (s.lined) it.border(s.stroke.dp, s.soft2, s.card) else it }.testTag("feature ${f.id}").padding(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Moving(f.id, "f " + f.id in live, Modifier.size(92.dp, 150.dp)); Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { Text(f.title, size = 19.sp * s.headSize, face = s.display); Text(f.text, size = 15.sp, color = s.dim) } }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (f.on != null) Pill(if (f.on) "On" else "Turn it on", { flip(f.id, !f.on) }, on = f.on, main = !f.on, tag = "flip ${f.id}"); Pill(f.word, { page(f.open) }, Modifier.weight(1f, false), glyph = Glyphs.NEXT, tag = "open ${f.id}") } } }
        item(key = "again") { Row(Modifier.padding(vertical = 10.dp)) { Pill("Show the first-time hints again", again) } }
    } }

/** Finished sets: home together with the ring, the panel, the shade and the pages. */
@Composable fun GalleryPage(now: String, code: (Theme) -> String, locked: (Theme) -> Boolean, picture: @Composable (Theme) -> State<ImageBitmap?>, wear: (Theme) -> Unit, own: () -> Unit, back: () -> Unit) = FullPage("Finished sets", back, { Pill("Make one", own, main = true) }) { val s = LocalSkin.current; Note("Each one also styles the ring, the edge panel, the shade and the pages. Undo brings yours back.")
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize().testTag("gallery"), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 60.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { itemsIndexed(Theme.ALL) { _, t -> val on = code(t) == now; val img by picture(t)
        Column(Modifier.clip(s.card).background(s.soft).border(if (on) 3.dp else 1.dp, if (on) s.pop else s.soft2.copy(alpha = .5f), s.card).clickable { wear(t) }.semantics(mergeDescendants = true) { role = Role.Button; selected = on }.testTag("set ${t.name}").padding(8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Box(Modifier.fillMaxWidth().aspectRatio(.52f).clip(s.small).background(s.soft2)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; if (locked(t)) Text("Pro", Modifier.align(Alignment.TopEnd).padding(6.dp).clip(s.small).background(s.pop).padding(8.dp, 3.dp), 13.sp, s.onPop) }; Text(t.name, size = 15.sp, lines = 1) } } } }

// ---- the small moving pictures ----
@Composable private fun Moving(id: String, live: Boolean, m: Modifier) { val s = LocalSkin.current; var t by remember(id) { mutableFloatStateOf(.62f) }
    LaunchedEffect(live) { if (live) { val t0 = withFrameNanos { it }; while (true) { val now = withFrameNanos { it }; val x = (now - t0) / 3.4e9f; if (x >= 3f) break; t = x % 1f }; t = .62f } }
    Canvas(m.clearAndSetSemantics {}) { draw(id, t, s) } }
private fun ease(t: Float, a: Float, b: Float): Float { val x = ((t - a) / (b - a)).coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
/** Goes from 0 to 1 and back again between [a] and [d]. */
private fun hump(t: Float, a: Float, b: Float, c: Float, d: Float) = ease(t, a, b) - ease(t, c, d)
private fun DrawScope.draw(id: String, t: Float, s: Skin) { val w = size.width; val h = size.height; val u = w / 92f; val r = CornerRadius(13 * u); val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, r)) }; val dark = s.ink; val pop = s.pop; val pale = s.soft2; val q = CornerRadius((2 + 6 * (1 - s.q.s.toFloat())) * u)
    fun box(x: Float, y: Float, a: Float, b: Float, c: Color, k: CornerRadius = q) = drawRoundRect(c, Offset(x * u, y * u), Size(a * u, b * u), k)
    fun icon(i: Int, j: Int, c: Color = pale, dx: Float = 0f, dy: Float = 0f, z: Float = 1f) = box(12f + i * 24 + dx + 10 * (1 - z), 62f + j * 24 + dy + 10 * (1 - z), 20f * z, 20f * z, c)
    fun clock(c: Color = dark, y: Float = 22f, z: Float = 1f) { box(12f, y, 30f * z, 13f * z, c); box(12f + 34 * z, y, 30f * z, 13f * z, pop) }
    fun finger(x: Float, y: Float, press: Float) { if (press <= 0) return; drawCircle(dark.copy(alpha = .22f * press), 9 * u, Offset(x * u, y * u)); drawCircle(dark.copy(alpha = .7f * press), 5 * u, Offset(x * u, y * u)) }
    fun home() { clock(); for (i in 0..2) for (j in 0..2) icon(i, j) }
    drawPath(body, s.onInk); clipPath(body) { when (id) {
        "dials" -> { val k = hump(t, .1f, .4f, .6f, .9f); val n = 1 + (k * 8).toInt(); clock(z = 1 - .25f * k); for (i in 0 until 9) if (i < n) icon(i % 3, i / 3, if (i % 4 == 0) pop else pale, z = .8f + .2f * k); box(10f, 134f, 72f, 9f, pale, CornerRadius(5 * u)); box(10f + 58 * k, 132f, 12f, 13f, pop, CornerRadius(4 * u)); finger(16f + 58 * k, 140f, 1f) }
        "shuffle" -> { val n = (t * 4).toInt(); val f = (t * 4) % 1f; for (i in 0 until 9) { val c = when ((i * 7 + n * 5) % 4) { 0 -> pop; 1 -> dark; 2 -> pale; else -> dark.copy(alpha = .45f) }; val z = .5f + .5f * ease(f, .02f * i, .3f + .02f * i); if (n % 2 == 0) icon(i % 3, i / 3, c, z = z) else drawCircle(c, (6 + (i * 5 + n) % 7) * u * z, Offset((20 + (i % 3) * 26) * u, (70 + (i / 3) * 25) * u)) }; clock(if (n % 2 == 0) dark else pop, if (n % 3 == 0) 22f else 34f) }
        "hold" -> { home(); val k = hump(t, .2f, .4f, .8f, .95f); icon(1, 1, pop, z = 1 + .25f * k); if (k > 0) box(8f, 150 - 52 * k, 76f, 60f, s.soft, CornerRadius(9 * u)); if (k > .5f) for (i in 0..3) drawCircle(listOf(pop, dark, pale, dark.copy(alpha = .5f))[i], 6 * u, Offset((22 + i * 16) * u, (150 - 52 * k + 18) * u)); finger(46f, 96f, hump(t, .05f, .15f, .4f, .5f)) }
        "swipe" -> { home(); val k = hump(t, .1f, .38f, .6f, .85f); box(0f, 150 - 142 * k, 92f, 150f, s.soft, CornerRadius(10 * u)); for (i in 0..5) box(12f, 150 - 142 * k + 14 + i * 19, 14f, 13f, if (i == 1) pop else pale); for (i in 0..5) box(32f, 150 - 142 * k + 17 + i * 19, 30f + (i * 17) % 20, 6f, pale, CornerRadius(3 * u)); finger(66f, 134 - 104 * k, hump(t, .02f, .1f, .85f, .95f)) }
        "double" -> { home(); val a = hump(t, .12f, .16f, .2f, .24f); val b = hump(t, .28f, .32f, .36f, .4f); finger(74f, 48f, max(a, b)); val off = hump(t, .42f, .55f, .85f, .95f); drawRect(Color.Black.copy(alpha = off)); if (off > .6f) { box(40f, 70f, 12f, 10f, Color.White.copy(alpha = (off - .6f) * 2), CornerRadius(2 * u)); drawArc(Color.White.copy(alpha = (off - .6f) * 2), 180f, 180f, false, Offset(42 * u, 64 * u), Size(8 * u, 12 * u), style = Stroke(2 * u)) } }
        "ring" -> { home(); val c = Offset(46 * u, 11 * u); val k = (t * 3) % 1f; drawCircle(pop.copy(alpha = (1 - k) * .7f), (6 + 12 * k) * u, c, style = Stroke(1.6f * u)); drawCircle(pop, 6 * u, c, style = Stroke(2 * u)); drawCircle(Color.Black, 4 * u, c); val o = hump(t, .45f, .6f, .85f, .97f); if (o > 0) { drawRoundRect(s.soft, Offset((46 - 40 * o) * u, 4 * u), Size(80 * u * o, (14 + 28 * o) * u), CornerRadius(9 * u)); if (o > .7f) { box(14f, 20f, 34f, 5f, dark, CornerRadius(3 * u)); box(14f, 29f, 22f, 4f, pale, CornerRadius(2 * u)); drawCircle(pop, 6 * u, Offset(72 * u, 26 * u)) } } }
        "lights" -> { home(); val k = hump(t, .08f, .3f, .7f, .95f); for (i in 3 downTo 0) drawPath(body, androidx.compose.ui.graphics.Brush.sweepGradient(List(5) { if (((it + (t * 8).toInt()) % 2) == 0) pop.copy(alpha = k * (.2f + .2f * (3 - i))) else dark.copy(alpha = k * .15f) }.let { it.dropLast(1) + it.first() }, Offset(w / 2, h / 2)), style = Stroke((3f + i * 4) * u)); box(18f, 24f - 14 * (1 - k), 56f, 18f, s.soft.copy(alpha = k)); box(24f, 30f - 14 * (1 - k), 30f, 5f, dark.copy(alpha = k), CornerRadius(2 * u)) }
        "edge" -> { home(); box(88.5f, 60f, 2f, 30f, pop, CornerRadius(1 * u)); val k = hump(t, .1f, .35f, .75f, .92f); box(92 - 30 * k, 34f, 26f, 92f, s.soft, CornerRadius(9 * u)); val at = (ease(t, .4f, .68f) * 3).roundToInt(); for (i in 0..3) box(92 - 30 * k + 5 - (if (i == at && k > .9f) 1 else 0), 40f + i * 21, 16f + (if (i == at && k > .9f) 2 else 0), 16f, if (i == at && k > .9f) pop else pale); finger(90 - 24 * k, 74f - 26 * ease(t, .35f, .4f) + 63 * ease(t, .4f, .68f), hump(t, .04f, .1f, .74f, .8f)) }
        "shade" -> { home(); val k = hump(t, .1f, .4f, .7f, .92f); val y = -150 + 150 * k; box(0f, y, 92f, 150f, s.soft, CornerRadius(10 * u)); for (i in 0..3) box(8f + i * 20, y + 14, 16f, 12f, if (i == 1) pop else pale); for (i in 0..2) { box(8f, y + 36 + i * 30, 76f, 25f, pale.copy(alpha = .55f)); box(14f, y + 42 + i * 30, 10f, 10f, if (i == 0) pop else dark.copy(alpha = .6f)); box(30f, y + 43 + i * 30, 36f, 4f, dark, CornerRadius(2 * u)); box(30f, y + 51 + i * 30, 24f, 3f, dark.copy(alpha = .5f), CornerRadius(2 * u)) }; finger(30f, 12 + 116 * k, hump(t, .02f, .1f, .7f, .78f)) }
        "command" -> { val n = (ease(t, .1f, .5f) * 7).toInt(); box(8f, 118f, 76f, 18f, s.soft2.copy(alpha = .5f)); for (i in 0 until n) box(14f + i * 7, 124f, 5f, 6f, dark, CornerRadius(2 * u)); if ((t * 8).toInt() % 2 == 0) box(15f + n * 7, 122f, 1.5f, 10f, pop, CornerRadius(0f)); val k = ease(t, .5f, .65f); if (k > 0) { box(8f, 90f + 8 * (1 - k), 76f, 20f, pop.copy(alpha = k)); box(16f, 98f + 8 * (1 - k), 40f, 5f, s.onPop.copy(alpha = k), CornerRadius(2 * u)); box(8f, 66f + 8 * (1 - k), 76f, 20f, pale.copy(alpha = .6f * k)) } }
        "letters" -> { box(8f, 122f, 76f, 16f, s.soft2.copy(alpha = .5f)); val x = 14 + 62 * hump(t, .1f, .5f, .6f, .95f); for (i in 0..8) { val lx = 14f + i * 7.8f; val z = 1 + 2f * exp(-((lx - x) / 9f).pow(2)); box(lx - 1.6f * z, 114 - 5 * z * 1.4f, 3.2f * z, 5f * z, if (z > 2.2f) pop else pale, CornerRadius(1 * u)) }; val n = ((x - 14) / 7.8f).toInt(); for (i in 0..(n * 3 % 4)) box(8f, 80f - i * 17, 76f, 14f, pale.copy(alpha = .7f)); finger(x, 130f, 1f) }
        "soon" -> { val n = (t * 3).toInt(); for (i in 0..8) box(8f + (i % 3) * 27, 14f + (i / 3) * 27, 20f, 20f, pale.copy(alpha = .5f)); box(6f, 98f, 80f, 24f, s.soft2.copy(alpha = .5f)); for (i in 0..3) box(11f + i * 18.5f, 103f, 14f, 14f, if ((i + n) % 3 == 0) pop else if ((i + n) % 3 == 1) dark else pale); box(6f, 126f, 80f, 14f, s.soft2.copy(alpha = .4f)) }
        "scenes" -> { val k = hump(t, .3f, .5f, .85f, 1f); drawRect(Color.Black.copy(alpha = .8f * k)); val a = PI.toFloat() * (1.15f + 1.1f * t); drawCircle(if (k > .5f) Color.White else pop, 7 * u, Offset((46 + 40 * cos(a)) * u, (62 + 44 * sin(a)) * u)); val c = androidx.compose.ui.graphics.lerp(dark, Color.White, k); clock(c, 40f); for (i in 0..2) for (j in 0..2) if (i + j * 3 < 9 - 6 * k) icon(i, j, pale) }
        "widgets" -> { val k = hump(t, .15f, .45f, .7f, .92f); box(8f, 22f, 36f + 40 * k, 34f + 26 * k, pop); box(14f, 30f, 18f + 14 * k, 6f, s.onPop, CornerRadius(3 * u)); for (i in 0..(3 + (k * 4).toInt())) box(14f + i * 8, 48f + 24 * k - (6 + (i * 5) % 11) * (.5f + k * .5f), 5f, (6f + (i * 5) % 11) * (.5f + k * .5f), s.onPop.copy(alpha = .8f), CornerRadius(1.5f * u)); box(8f, 64f + 26 * k, 36f, 30f, pale); box(48f, 64f + 26 * k, 36f, 30f, pale); finger(44f + 40 * k, 56f + 26 * k, hump(t, .05f, .13f, .92f, .98f)) }
        "icons" -> { clock(); for (i in 0..2) for (j in 0..2) icon(i, j); val k = ease(t, .1f, .5f); drawArc(pop, -90f, 300 * k, false, Offset(9 * u, 59 * u), Size(26 * u, 26 * u), style = Stroke(2.4f * u, cap = StrokeCap.Round)); val b = ease(t, .4f, .55f); if (b > 0) { drawCircle(pop, 6 * u * b, Offset(56 * u, 64 * u)); }; val m = ease(t, .6f, .75f); if (m > 0) { drawCircle(dark, 6 * u * m, Offset(80 * u, 104 * u)); drawCircle(s.onInk, 5 * u * m, Offset(83 * u, 102 * u)) } }
        "peek" -> { home(); drawCircle(pop, 6 * u, Offset(56 * u, 64 * u)); val k = hump(t, .22f, .42f, .82f, .95f); box(0f, 150 - 84 * k, 92f, 90f, s.soft, CornerRadius(10 * u)); for (i in 0..1) { val y = 150 - 84 * k + 10 + i * 32; box(8f, y, 76f, 27f, pale.copy(alpha = .6f)); box(14f, y + 6, 11f, 11f, if (i == 0) pop else dark.copy(alpha = .5f)); box(31f, y + 6, 40f, 4f, dark, CornerRadius(2 * u)); box(31f, y + 14, 28f, 4f, dark.copy(alpha = .5f), CornerRadius(2 * u)) }; finger(46f, 72f, hump(t, .05f, .12f, .3f, .4f)) }
        "pieces" -> { drawRect(pale.copy(alpha = .4f)); for (i in 0..4) drawCircle(pop.copy(alpha = .5f), (8 + i * 3) * u, Offset((12 + i * 18) * u, (30 + (i * 37) % 90) * u)); val n = (t * 3).toInt(); val c = listOf(s.onInk.copy(alpha = .55f), Color.Black, Color(0xfff4f1ea))[n % 3]; val ink = if (n % 3 == 1) Color.White else if (n % 3 == 2) Color.Black else dark; val rr = listOf(12f, 2f, 7f)[n % 3]; box(12f, 44f, 68f, 62f, c, CornerRadius(rr * u)); if (n % 3 == 1) drawRoundRect(pop, Offset(12 * u, 44 * u), Size(68 * u, 62 * u), CornerRadius(rr * u), style = Stroke(1.6f * u)); box(22f, 56f, 36f, 6f, ink, CornerRadius(3 * u)); box(22f, 68f, 24f, 5f, ink.copy(alpha = .6f), CornerRadius(3 * u)); box(22f, 84f, 48f, 12f, pop, CornerRadius(min(rr, 6f) * u)) }
        "give" -> { val k = ease(t, .1f, .45f); box(8f, 30f, 30f, 58f, pale, CornerRadius(6 * u)); box(12f, 38f, 14f, 6f, pop); for (i in 0..3) box(12f + (i % 2) * 11, 52f + (i / 2) * 11, 8f, 8f, dark); box(54f, 62f, 30f, 58f, pale.copy(alpha = .5f), CornerRadius(6 * u)); val x = 24 + 44 * k; val y = 58 + 32 * k - 18 * sin(PI.toFloat() * k); if (k < 1) for (i in 0..2) for (j in 0..2) if ((i + j) % 2 == 0) box(x - 7 + i * 5, y - 7 + j * 5, 4f, 4f, pop, CornerRadius(1 * u)); val g = ease(t, .45f, .6f); if (g > 0) { box(58f, 70f, 14f, 6f, pop.copy(alpha = g)); for (i in 0..3) box(58f + (i % 2) * 11, 84f + (i / 2) * 11, 8f, 8f, dark.copy(alpha = g)) } }
        else -> { val k = hump(t, .15f, .4f, .7f, .9f); home(); for (i in 0..2) { icon(i, 2, pale.copy(alpha = 1 - .6f * k)); if (k > 0) { val c = Offset((22 + i * 24) * u, 120 * u); for (a in 0..2) { val g = a * PI.toFloat() / 3; drawLine(pop.copy(alpha = k), Offset(c.x - cos(g) * 6 * u, c.y - sin(g) * 6 * u), Offset(c.x + cos(g) * 6 * u, c.y + sin(g) * 6 * u), 1.6f * u) } } } }
    } }
    drawPath(body, pale, style = Stroke(1.2f * u)) }
