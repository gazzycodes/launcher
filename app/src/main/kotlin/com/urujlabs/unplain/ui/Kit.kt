package com.urujlabs.unplain.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.Piece
import com.urujlabs.unplain.core.Engine.contrast
import com.urujlabs.unplain.core.Engine.mix
import kotlinx.coroutines.launch
import kotlin.math.*

/**
 * The colours, shapes and type of the launcher's own panels. They follow the look, so a panel looks like it belongs to the home it opens over.
 * With [bare], for pages that lie straight on the wallpaper; without, for sheets with a body of their own.
 */
class Skin(val q: Derived, val display: FontFamily = FontFamily.Default, val words: FontFamily = FontFamily.Default, bare: Boolean = false, val piece: Piece = Piece()) {
    /** How much of what is behind shows through, how large everything is, how fast it moves (0 is at once), and how strong its lines are. */
    val solid = 1 - (piece.clear ?: 0) / 100f * .82f; val scale = piece.size?.let { .82f + it * .0036f } ?: 1f; val slow = when (piece.move) { 1 -> 1.7f; 2 -> 0f; else -> 1f }; val stroke = if (piece.line == 2) 2.4f else 1.2f
    private val sheet = if (bare) q.bg else if (q.dark) mix(q.bg, 0xffffff, .09) else mix(q.bg, 0xffffff, .55)
    private val text = if (contrast(q.ink, sheet) > 6 || (bare && contrast(q.ink, sheet) > 4.5)) q.ink else Engine.on(sheet, 0xffffff, 0x0b0b0b)
    private val strong = if (contrast(q.accent, sheet) < 1.7) text else q.accent
    val tray = c(sheet).copy(alpha = solid); val ink = c(text); val soft = c(mix(sheet, text, .10)); val soft2 = c(mix(sheet, text, .30)); val dim = c(mix(sheet, text, .74)); val pop = c(strong); val onPop = c(Engine.on(strong, 0xffffff, 0x0b0b0b)); val onInk = c(sheet)
    /** The accent where it is readable as text, else the plain text colour. */
    val say = c(if (contrast(q.accent, sheet) > 3.2) q.accent else text)
    val page = if (q.dark) mix(q.bg, 0, .25) else mix(q.bg, 0, .08); val warn = c(if (contrast(0xe5484d, sheet) > 3) 0xe5484d else if (q.dark) 0xff8f8f else 0xa3122a)
    /** Some fonts run large or small for their size. */
    val size = scale * when (q.pair().text) { "Big Shoulders Text" -> 1.17f; "Unbounded" -> .84f; "Space Mono", "JetBrains Mono" -> .92f; "Chakra Petch", "Oxanium" -> 1.02f; "Syne" -> .94f; else -> 1f }
    val headSize = when (q.pair().name) { "Big Shoulders Display", "Anton" -> 1.2f; "Unbounded" -> .8f; "Doto", "JetBrains Mono" -> .92f; "Instrument Serif" -> 1.15f; else -> 1f }
    /** Outlines for buttons and small things, for cards, and for sheets that rise from the bottom. */
    val button = LookShape(q.shape, 100f); val card = LookShape(q.shape, 24f); val sheetTop = LookShape(q.shape, 30f, top = true); val small = LookShape(q.shape, 14f)
    /** Looks made of lines get lines here as well. */
    val lined = piece.line?.let { it > 0 } ?: (q.icon == 1 || q.icon == 6)
    companion object { fun c(rgb: Int) = Color(rgb or (0xff shl 24)) }
}
private fun Derived.pair() = Engine.FONTS[font]
/** The same outline as the look's icons, for anything drawn here. [most] is the largest corner in dp. */
class LookShape(private val s: com.urujlabs.unplain.core.Shape, private val most: Float, private val top: Boolean = false) : Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Outline {
        val m = min(size.width, size.height); val r = min(min((s.r * m).toFloat(), most * density.density * (.35f + 1.3f * s.r.toFloat())), m / 2); val c = s.c.toFloat(); val k = s.round.toFloat(); val w = size.width; val h = size.height; val p = Path()
        fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
        fun corner(x0: Float, y0: Float, x1: Float, y1: Float, cx: Float, cy: Float) = p.cubicTo(l(l(x0, x1, 1 / 3f), l(x0, cx, c), k), l(l(y0, y1, 1 / 3f), l(y0, cy, c), k), l(l(x0, x1, 2 / 3f), l(x1, cx, c), k), l(l(y0, y1, 2 / 3f), l(y1, cy, c), k), x1, y1)
        p.moveTo(r, 0f); p.lineTo(w - r, 0f); corner(w - r, 0f, w, r, w, 0f); val b = if (top) 0f else r
        p.lineTo(w, h - b); if (!top) corner(w, h - b, w - b, h, w, h); p.lineTo(b, h); if (!top) corner(b, h, 0f, h - b, 0f, h); p.lineTo(0f, r); corner(0f, r, r, 0f, 0f, 0f); p.close(); return Outline.Generic(p)
    }
}
val LocalSkin = staticCompositionLocalOf<Skin> { error("no skin") }
val LocalFace = staticCompositionLocalOf<FontFamily> { FontFamily.Default }
/** A light wash of the text colour while something is pressed. Nothing shows for focus or hover, which touch screens leave behind. */
class Press(private val c: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = N(interactionSource, c)
    override fun equals(other: Any?) = other is Press && other.c == c
    override fun hashCode() = c.hashCode()
    private class N(private val i: InteractionSource, private val c: Color) : Modifier.Node(), DrawModifierNode {
        private var on = false
        override fun onAttach() { coroutineScope.launch { var n = 0; i.interactions.collect { when (it) { is PressInteraction.Press -> n++; is PressInteraction.Release, is PressInteraction.Cancel -> n-- }; if (on != n > 0) { on = n > 0; invalidateDraw() } } } }
        override fun ContentDrawScope.draw() { drawContent(); if (on) drawRect(c.copy(alpha = .14f)) }
    }
}

object Glyphs {
    const val UP = "M6 15l6-6 6 6"; const val DOWN = "M6 9l6 6 6-6"; const val BACK = "M14 6l-6 6 6 6"; const val NEXT = "M10 6l6 6-6 6"; const val STYLE = "M4 7h9M19 7h1M4 17h1M11 17h9M19 7a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM11 17a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"
    const val UNDO = "M8 5L4 9l4 4M4 9h10a5 5 0 0 1 0 10h-3"; const val REDO = "M16 5l4 4-4 4M20 9H10a5 5 0 0 0 0 10h3"; const val HEART = "M12 20s-7.5-4.6-7.5-10A4.2 4.2 0 0 1 12 7.5 4.2 4.2 0 0 1 19.5 10C19.5 15.4 12 20 12 20z"
    const val MIX = "M3 7h4l9 10h5M3 17h4l2.5-2.8M13.500 9.800L16 7h5M18 4l3 3-3 3M18 14l3 3-3 3"; const val EDIT = "M4 20l1-4L16 5l3 3L8 19zM13.500 7.500l3 3"; const val SHARE = "M12 15V4M8 7.500L12 4l4 3.500M5 13v7h14v-7"; const val CLOSE = "M6 6l12 12M18 6L6 18"
    const val GEAR = "M12 8.5a3.500 3.500 0 1 0 0 7 3.500 3.500 0 0 0 0-7zM12 3v3M12 18v3M3 12h3M18 12h3M5.600 5.600l2.100 2.100M16.300 16.300l2.100 2.100M18.400 5.600l-2.100 2.100M7.700 16.300l-2.100 2.100"; const val PLUS = "M12 5v14M5 12h14"; const val TRASH = "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13"; const val CHECK = "M5 12.500l4.500 4.500L19 7.500"; const val SEARCH = "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM16 16l4.500 4.500"
    const val PLAY = "M8 5l11 7-11 7z"; const val PAUSE = "M8 5v14M16 5v14"; const val SKIP = "M6 5l9 7-9 7zM18 5v14"; const val PREV = "M18 5l-9 7 9 7zM6 5v14"
    const val LOCK = "M6 11h12v9H6zM8.5 11V8a3.500 3.500 0 0 1 7 0v3"; const val SHOT = "M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5"
    const val HAND = "M9 11V5.500a1.500 1.500 0 0 1 3 0V10M12 10V4.500a1.500 1.500 0 0 1 3 0V10M15 10.500V6.500a1.500 1.500 0 0 1 3 0V14a6 6 0 0 1-6 6c-3 0-4.500-1.500-6-4l-2-3.500a1.500 1.500 0 0 1 2.500-1.600L9 13"; const val GRID = "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z"; const val BELL = "M6 16V11a6 6 0 0 1 12 0v5l1.500 2h-15zM10 21h4"; const val MOON = "M19 14.500A8 8 0 1 1 9.500 5a6.500 6.500 0 0 0 9.500 9.500z"; const val EYE = "M2.500 12S6 5.500 12 5.500 21.500 12 21.500 12 18 18.500 12 18.500 2.500 12 2.500 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z"; const val BOLT = "M13 3L5 14h6l-1 7 8-11h-6z"; const val LAYERS = "M12 4l9 5-9 5-9-5zM3 14l9 5 9-5"; const val CLOCKG = "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17zM12 7.500V12l3 2"; const val SAVE = "M12 4v11M8 11l4 4 4-4M5 20h14"; const val LOAD = "M12 15V4M8 8l4-4 4 4M5 20h14"; const val HOME = "M4 11l8-7 8 7v9h-5v-6H9v6H4z"; const val BAR = "M3 6h18M3 11h18v9H3zM6 8.500h0"; const val INFO = "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17zM12 11v5.500M12 7.500v.500"; const val SNOW = "M12 3v18M4.500 7.500l15 9M19.500 7.500l-15 9"; const val FOLDERG = "M3 6h6l2 2.500h10V19H3z"; const val LEFT = "M19 12H5M11 6l-6 6 6 6"; const val RIGHT = "M5 12h14M13 6l6 6-6 6"; const val UPP = "M12 19V5M6 11l6-6 6 6"; const val DOWNN = "M12 5v14M6 13l6 6 6-6"
    const val GRIP = "M5 8h14M5 12h14M5 16h14"
    const val SOUND = "M4 9.500v5h3.500L12 18.500v-13L7.500 9.500zM15.500 9a4.200 4.200 0 0 1 0 6M18 6.500a7.800 7.800 0 0 1 0 11"; const val POWER = "M12 3v8M7 6a8 8 0 1 0 10 0"
    const val WIFI = "M2.500 9.500a14 14 0 0 1 19 0M5.500 13a9.500 9.500 0 0 1 13 0M8.700 16.300a5 5 0 0 1 6.600 0M12 19.500v.300"; const val SIGNAL = "M5 20v-4M10 20v-8M15 20V8M20 20V4"; const val BLUE = "M7 7.500l10 9L12 21V3l5 4.500-10 9"; const val TORCH = "M7 3h10v4l-3 4v10h-4V11L7 7zM12 14v2"; const val TURN = "M4 12a8 8 0 0 1 14-5.300M20 4v4h-4M20 12a8 8 0 0 1-14 5.300M4 20v-4h4"; const val PLANE = "M12 3c1 0 1.500 1 1.500 2.500V10l8 4.500v2l-8-2.500v4l2.500 2v1.500L12 20.500l-4 1V20l2.500-2v-4l-8 2.500v-2l8-4.500V5.500C10.500 4 11 3 12 3z"
    private val cache = HashMap<String, Path>()
    fun path(d: String) = cache.getOrPut(d) { PathParser().parsePathString(d).toPath() }
}
@Composable fun Glyph(d: String, size: Dp = 20.dp, color: Color = LocalSkin.current.ink) = Canvas(Modifier.size(size)) { scale(this.size.width / 24f, Offset.Zero) { drawPath(Glyphs.path(d), color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }

@Composable fun Text(t: String, m: Modifier = Modifier, size: TextUnit = 16.sp, color: Color = LocalSkin.current.ink, weight: FontWeight = FontWeight.Medium, lines: Int = Int.MAX_VALUE, face: FontFamily = LocalFace.current, align: androidx.compose.ui.text.style.TextAlign? = null) =
    androidx.compose.foundation.text.BasicText(t, m, TextStyle(color = color, fontSize = size * (if (face === LocalSkin.current.words) LocalSkin.current.size else 1f), fontWeight = weight, fontFamily = face, lineHeight = size * 1.3f, textAlign = align ?: androidx.compose.ui.text.style.TextAlign.Unspecified), maxLines = lines, overflow = TextOverflow.Ellipsis)

/** Whether something lies on a card. A plain button has the colour of a card, so there it takes a stronger one, or nobody would see that it is a button. */
private val LocalOnCard = compositionLocalOf { false }
/** Every button in the app is one of these two, so what can be pressed always looks it. */
@Composable fun Pill(label: String, onClick: () -> Unit, m: Modifier = Modifier, glyph: String? = null, main: Boolean = false, on: Boolean = false, enabled: Boolean = true, tag: String? = null, face: FontFamily = LocalFace.current, lead: (@Composable () -> Unit)? = null) {
    val s = LocalSkin.current; val bg by animateColorAsState(if (main) s.pop else if (on) s.ink else if (LocalOnCard.current) s.soft2.copy(alpha = .62f) else s.soft, tween(200)); val fg = if (main) s.onPop else if (on) s.onInk else s.ink
    Row(m.heightIn(min = 48.dp).clip(s.button).background(bg).let { if (s.lined && !main && !on) it.border(s.stroke.dp, s.soft2, s.button) else it }.clickable(enabled = enabled, onClick = onClick).semantics(mergeDescendants = true) { role = Role.Button; selected = on }.testTag(tag ?: label).alpha(if (enabled) 1f else .4f).padding(horizontal = 17.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { lead?.invoke(); glyph?.let { Glyph(it, 20.dp, fg) }; if (label.isNotEmpty()) Text(label, color = fg, lines = 1, face = face) }
}
@Composable fun Round(glyph: String, label: String, onClick: () -> Unit, enabled: Boolean = true, m: Modifier = Modifier, on: Boolean = false) { val s = LocalSkin.current; Box(m.size(48.dp).clip(s.button).background(if (on) s.ink else if (LocalOnCard.current) s.soft2.copy(alpha = .62f) else s.soft).let { if (s.lined && !on) it.border(s.stroke.dp, s.soft2, s.button) else it }.clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label; role = Role.Button }.testTag(label).alpha(if (enabled) 1f else .35f), Alignment.Center) { Glyph(glyph, 20.dp, if (on) s.onInk else s.ink) } }

@Composable fun Scroller(m: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(m.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)
@Composable fun Head(title: String, back: (() -> Unit)? = null, small: Boolean = false, content: @Composable RowScope.() -> Unit = {}) { val s = LocalSkin.current; Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 60.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { back?.let { Round(Glyphs.BACK, "Back", it) }; Whole(title, Modifier.weight(1f).padding(start = if (back != null) 4.dp else 0.dp), (if (small || title.length > 20) 20 else if (title.length > 14) 23 else 27) * s.headSize); content() } }
/** A title that is never cut off: it gets smaller until it fits beside the buttons, and takes a second line when that isn't enough. */
@Composable private fun Whole(t: String, m: Modifier, most: Float) = BoxWithConstraints(m, Alignment.CenterStart) { val s = LocalSkin.current; val ruler = androidx.compose.ui.text.rememberTextMeasurer(); val room = constraints.maxWidth
    val (size, lines) = remember(t, room, most, s.display) { fun fits(z: Float, l: Int) = !ruler.measure(t, TextStyle(fontSize = z.sp, fontWeight = FontWeight.Medium, fontFamily = s.display, lineHeight = z.sp * 1.3f), maxLines = l, constraints = androidx.compose.ui.unit.Constraints(maxWidth = room)).let { it.hasVisualOverflow || (l == 1 && it.lineCount > 1) || (0 until it.lineCount - 1).any { i -> t.getOrNull(it.getLineEnd(i) - 1)?.isWhitespace() == false && t.getOrNull(it.getLineEnd(i))?.isWhitespace() == false } }
        var z = most; while (z > maxOf(16f, most * .72f) && !fits(z, 1)) z -= 1f; if (fits(z, 1)) z to 1 else { z = minOf(most, 20f); while (z > 13f && !fits(z, 2)) z -= 1f; z to 2 } }
    Text(t, Modifier.semantics { heading() }, size.sp, lines = lines, face = s.display) }
/** The small bar at the top of a sheet that says it can be pulled down. */
@Composable fun Grip() = Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(LocalSkin.current.soft2)) }
/** A group of rows that belong together, on a plate of their own. */
@Composable fun Card(m: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) { val s = LocalSkin.current; Column(m.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clip(s.card).background(s.soft).let { if (s.lined) it.border(s.stroke.dp, s.soft2, s.card) else it }.padding(vertical = 6.dp)) { val here = this; CompositionLocalProvider(LocalOnCard provides true) { here.content() } } }
/** A square to press: what it is, how it stands now, and lit up when it is on. */
@Composable fun Tile(label: String, state: String?, glyph: String, m: Modifier = Modifier, on: Boolean = false, tag: String = label, onClick: () -> Unit) { val s = LocalSkin.current; val bg by animateColorAsState(if (on) s.pop else s.soft, tween(200)); val fg = if (on) s.onPop else s.ink
    Column(m.fillMaxHeight().heightIn(min = 104.dp).clip(s.card).background(bg).let { if (s.lined && !on) it.border(s.stroke.dp, s.soft2, s.card) else it }.clickable(onClick = onClick).semantics(mergeDescendants = true) { role = Role.Button; selected = on }.testTag(tag).padding(14.dp), Arrangement.SpaceBetween) { Glyph(glyph, 24.dp, fg); Column(Modifier.padding(top = 14.dp)) { Text(label, size = 16.sp, color = fg, lines = 2); state?.let { Text(it, size = 13.sp, color = fg.copy(alpha = .78f), lines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f) 5 else 3) } } } }
/** Tiles side by side, all as tall as the tallest. */
@Composable fun Tiles(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp), content = content)
/** One choice out of a few, in one bar. */
@Composable fun <T> OneOf(all: List<Pair<T, String>>, cur: T, m: Modifier = Modifier, pick: (T) -> Unit) { val s = LocalSkin.current; Row(m.fillMaxWidth().clip(s.button).background(s.soft2.copy(alpha = .35f)).padding(4.dp), Arrangement.spacedBy(4.dp)) { all.forEach { (v, n) -> val on = v == cur; Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(s.button).background(if (on) s.pop else Color.Transparent).clickable { pick(v) }.semantics { role = Role.Button; selected = on }.testTag(n), Alignment.Center) { Text(n, color = if (on) s.onPop else s.ink, size = 15.sp, lines = 1) } } } }
/** How much waits, at the corner of an icon that isn't drawn on home. [t] is empty for a dot and null for nothing. */
@Composable fun BoxScope.Count(t: String?, left: Float? = null) { val s = LocalSkin.current; if (t == null) { if (left != null) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-2).dp).size(14.dp).clip(androidx.compose.foundation.shape.CircleShape).background(s.page.let { Color(it or (0xff shl 24)) }).border(2.4.dp, s.pop.copy(alpha = left), androidx.compose.foundation.shape.CircleShape)); return }; Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-3).dp).defaultMinSize(if (t.isEmpty()) 10.dp else 17.dp, if (t.isEmpty()) 10.dp else 17.dp).clip(androidx.compose.foundation.shape.CircleShape).background(s.pop).padding(horizontal = if (t.length > 1) 4.dp else 0.dp)/* the row it is in says it in words */.clearAndSetSemantics {}, Alignment.Center) { if (t.isNotEmpty()) Text(t, size = 11.sp, color = s.onPop, lines = 1) } }
@Composable fun Note(t: String, m: Modifier = Modifier) = Text(t, m.padding(horizontal = 16.dp, vertical = 4.dp), 14.sp, LocalSkin.current.dim)

/** A ridged wheel to turn sideways. It says which end it is nearer to by how strongly the two words show. */
@Composable fun Dial(low: String, high: String, value: Int, onStart: () -> Unit, onChange: (Int) -> Unit) {
    val s = LocalSkin.current; val v by rememberUpdatedState(value); val start by rememberUpdatedState(onStart); val change by rememberUpdatedState(onChange); val f = value / 127f
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(low, Modifier.width(66.dp).alpha(.5f + .5f * (1 - f)), 15.sp, lines = 1)
        Canvas(Modifier.weight(1f).height(48.dp).clip(s.small).background(s.soft).testTag("dial $low")
            .semantics { contentDescription = "$low to $high"; progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..127f); setProgress { change(it.roundToInt()); true } }
            .pointerInput(Unit) { var at = 0f; detectHorizontalDragGestures(onDragStart = { at = v.toFloat(); start() }) { ch, dx -> ch.consume(); at = (at - dx / (size.width / 110f)).coerceIn(0f, 127f); val n = at.roundToInt(); if (n != v) change(n) } }) {
            val w = size.width; val h = size.height; val R = w * .54f; val u = density
            for (i in 0..127 step 4) { val a = (i - value) * .0245f; if (abs(a) > 1.45f) continue; val k = cos(a); val x = w / 2 + sin(a) * R; val big = i % 16 == 0; val hh = h * (if (big) .58f else .36f); val ww = (.8f + 1.6f * k) * u; drawRoundRect(s.ink.copy(alpha = .12f + .62f * k * k), Offset(x - ww / 2, (h - hh) / 2), Size(ww, hh), CornerRadius(ww / 2)) }
            drawRoundRect(s.pop, Offset(w / 2 - 2 * u, 4 * u), Size(4 * u, h - 8 * u), CornerRadius(2 * u))
        }
        Text(high, Modifier.width(66.dp).alpha(.5f + .5f * f), 15.sp, lines = 1, align = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable fun Slide(label: String, value: Int, range: IntRange, words: androidx.compose.ui.unit.Dp = 92.dp, tag: String = label, onChange: (Int) -> Unit) {
    val s = LocalSkin.current; val change by rememberUpdatedState(onChange)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(words * s.size.coerceIn(1f, 1.4f)), 15.sp, lines = 1)
        Canvas(Modifier.weight(1f).height(48.dp).testTag("slider $tag").semantics { contentDescription = tag; progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat()); setProgress { change(it.roundToInt().coerceIn(range)); true } }
            .pointerInput(range) { fun at(x: Float) { val r = 13.dp.toPx(); change((range.first + ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f) * (range.last - range.first)).roundToInt()) }; detectHorizontalDragGestures(onDragStart = { at(it.x) }) { ch, _ -> ch.consume(); at(ch.position.x) } }
            .pointerInput(range) { detectTapGestures { val r = 13.dp.toPx(); change((range.first + ((it.x - r) / (size.width - 2 * r)).coerceIn(0f, 1f) * (range.last - range.first)).roundToInt()) } }) {
            val r = 13.dp.toPx(); val y = size.height / 2; val f = (value - range.first) / (range.last - range.first).toFloat(); val x = r + f.coerceIn(0f, 1f) * (size.width - 2 * r); val t = 3.dp.toPx(); drawRoundRect(s.soft2, Offset(0f, y - t), Size(size.width, 2 * t), CornerRadius(t)); drawRoundRect(s.pop, Offset(0f, y - t), Size(x, 2 * t), CornerRadius(t)); drawCircle(s.pop, r, Offset(x, y))
        }
    }
}

@Composable fun Switch(label: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) { val s = LocalSkin.current; Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.semantics(mergeDescendants = true) { role = Role.Switch; stateDescription = if (on) "On" else "Off" }.testTag(label).padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 36.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(label); sub?.let { Text(it, size = 14.sp, color = s.dim) } }; Box(Modifier.size(50.dp, 30.dp).clip(s.button).background(if (on) s.pop else s.soft2).padding(4.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.size(22.dp).clip(s.button).background(if (on) s.onPop else s.tray)) } } }
/** A row that opens something. The arrow says so. */
@Composable fun Go(label: String, sub: String? = null, end: String? = null, glyph: String = Glyphs.NEXT, onClick: () -> Unit) { val s = LocalSkin.current; Row(Modifier.fillMaxWidth().clickable(onClick = onClick).semantics(mergeDescendants = true) { role = Role.Button }.testTag(label).padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 36.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(label); sub?.let { Text(it, size = 14.sp, color = s.dim) } }; end?.let { Text(it, size = 14.sp, color = s.dim, lines = 1) }; Glyph(glyph, 18.dp, s.dim) } }

@Composable fun Field(value: String, onChange: (String) -> Unit, hint: String, m: Modifier = Modifier, focus: FocusRequester? = null, action: ImeAction = ImeAction.Go, onGo: () -> Unit = {}) { val s = LocalSkin.current
    BasicTextField(value, onChange, m.fillMaxWidth().heightIn(min = 54.dp).clip(s.button).background(s.soft).border(1.5.dp, s.soft2, s.button).let { if (focus != null) it.focusRequester(focus) else it }.testTag(hint).semantics { contentDescription = hint }, textStyle = TextStyle(color = s.ink, fontSize = 18.sp, fontFamily = LocalFace.current, fontWeight = FontWeight.Medium), singleLine = true, cursorBrush = SolidColor(s.pop), keyboardOptions = KeyboardOptions(imeAction = action, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onAny = { onGo() }), decorationBox = { f -> Box(Modifier.padding(horizontal = 16.dp), Alignment.CenterStart) { if (value.isEmpty()) Text(hint, color = s.dim, size = 18.sp, lines = 1); f() } }) }
@Composable fun Swatch(vararg c: Int) = Row(Modifier.clip(RoundedCornerShape(8.dp))) { c.forEach { Box(Modifier.size(if (c.size == 1) 28.dp else 13.dp, 22.dp).background(Skin.c(it))) } }
