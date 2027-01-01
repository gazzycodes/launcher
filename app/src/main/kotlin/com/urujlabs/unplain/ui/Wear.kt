package com.urujlabs.unplain.ui

import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.urujlabs.unplain.EdgeItem
import com.urujlabs.unplain.EdgePanel
import com.urujlabs.unplain.Island
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.HomeState
import com.urujlabs.unplain.core.Piece
import com.urujlabs.unplain.draw.Reading

/** What the pages below can do. Every change goes through [change], so undo knows about it. */
class WearActions(val change: (String?, (HomeState) -> HomeState) -> Unit, val undo: () -> Unit, val redo: () -> Unit, val real: (() -> Unit)?, val back: () -> Unit)
private val TITLES = mapOf(Piece.CARD to "Ring card", Piece.EDGE to "Edge panel style", Piece.SHADE to "Shade style", Piece.PAGES to "Pages style")
val WORN = mapOf(Piece.CARD to "The card that opens from the ring", Piece.EDGE to "The panel you pull from the edge", Piece.SHADE to "Your own notification shade", Piece.PAGES to "Apps, widgets and settings")

/** How one piece looks, in every detail. A living copy of it stays at the top and shows each change at once. */
@Composable fun WearPage(id: String, s: HomeState, q: Derived, undo: Int, redo: Int, canBlur: Boolean, home: ImageBitmap?, face: Typeface?, icons: List<Pair<String, ImageBitmap?>>, a: WearActions) = FullPage(TITLES.getValue(id), a.back, { Round(Glyphs.UNDO, "Undo", a.undo, undo > 0); Round(Glyphs.REDO, "Redo", a.redo, redo > 0) }) {
    val k = LocalSkin.current; val p = s.pieces[id] ?: Piece(); var drag by remember { mutableIntStateOf(0) }; fun set(tag: String?, f: (Piece) -> Piece) = a.change(tag?.let { "wear$id$it$drag" }) { it.wear(id, f) }
    Stage(id, p, q, home, face, icons)
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        Part("Ready-made"); Scroller { Piece.READY.forEach { r -> Pick(r.name, p == r.piece, { drag++; set(null) { r.piece } }) { Swatch(q, r.piece, home) } }; s.mine.forEachIndexed { i, m -> Pick("Mine ${i + 1}", p == m, { drag++; set(null) { m } }) { Swatch(q, m, home) } } }
        Shade("Background", p.back, q.bg) { v -> set("back") { it.copy(back = v) } }
        Shade("Colour", p.color, q.accent) { v -> set("color") { it.copy(color = v) } }
        Part("See-through"); Slide("Clear", p.clear ?: 0, 0..100) { v -> set("clear") { it.copy(clear = v) } }; if (canBlur) Slide("Blur behind", p.blur ?: 0, 0..100) { v -> set("blur") { it.copy(blur = v) } } else Note(if (Build.VERSION.SDK_INT < 31) "Blur needs Android 12 or newer." else "This phone has blur switched off, often because of battery saver.")
        Part("Shape and size"); Slide("Sharpness", p.shape ?: (q.s * 127).toInt(), 0..127) { v -> set("shape") { it.copy(shape = v) } }; Slide("Size", p.size ?: 50, 0..100) { v -> set("size") { it.copy(size = v) } }
        Part("Outline"); Box(Modifier.padding(16.dp, 4.dp)) { OneOf(listOf(null to "Auto", 0 to "None", 1 to "Thin", 2 to "Strong"), p.line) { v -> set(null) { it.copy(line = v) } } }
        if (id != Piece.PAGES) { Part("Movement"); Box(Modifier.padding(16.dp, 4.dp)) { OneOf(listOf(null to "Lively", 1 to "Calm", 2 to "None"), p.move) { v -> set(null) { it.copy(move = v) } } } }
        // down here, so nothing jumps under a finger that is on a slider
        if (!p.isPlain && p !in s.mine && Piece.READY.none { it.piece == p }) Row(Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp)) { Pill("Keep this style", { a.change(null) { it.copy(mine = (listOf(p) + it.mine).distinct().take(12)) } }, glyph = Glyphs.HEART) }
        if (p in s.mine) Row(Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp)) { Pill("Forget this style", { a.change(null) { it.copy(mine = it.mine - p) } }, glyph = Glyphs.TRASH) }
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill("Use everywhere", { a.change(null) { h -> Piece.ALL.fold(h) { x, i -> x.wear(i) { p } } } }, Modifier.weight(1f)); Pill("Match the look", { drag++; set(null) { Piece() } }, Modifier.weight(1f), enabled = !p.isPlain) }
        a.real?.let { r -> Row(Modifier.padding(16.dp, 4.dp)) { Pill("Show the real one", r, main = true) } }
        Note("Whatever you leave alone follows your look, so it changes along with it.")
    } }
@Composable private fun Part(t: String) = Text(t, Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), 15.sp, LocalSkin.current.say)
/** A colour that follows the look until someone picks their own. */
@Composable private fun Shade(name: String, own: Int?, auto: Int, set: (Int?) -> Unit) { Part(name); Scroller { Pill("Match the look", { set(null) }, on = own == null, tag = "$name auto"); listOf("Black" to 0x000000, "White" to 0xffffff).forEach { (n, c) -> Pill(n, { set(c) }, on = own == c, tag = "$name $n") }; Pill("My own", { set(auto and 0xffffff) }, on = own != null && own != 0 && own != 0xffffff, tag = "$name mine") }; if (own != null && own != 0 && own != 0xffffff) Hues(own) { set(it) } }
/** A style in small: a plate over home with its colours on it. */
@Composable private fun Swatch(q: Derived, p: Piece, home: ImageBitmap?) { val k = remember(q, p) { Skin(Engine.dress(q, p), piece = p) }; Box(Modifier.size(72.dp, 52.dp).clip(LocalSkin.current.small), Alignment.Center) { Behind(home, p.blur ?: 0, .35f)
    Column(Modifier.size(56.dp, 38.dp).clip(k.small).background(k.tray).let { if (k.lined) it.border(k.stroke.dp, k.soft2, k.small) else it }.padding(7.dp), Arrangement.spacedBy(5.dp)) { Box(Modifier.size(30.dp, 5.dp).clip(k.button).background(k.ink)); Box(Modifier.size(20.dp, 5.dp).clip(k.button).background(k.pop)) } } }
@Composable private fun Behind(home: ImageBitmap?, blur: Int, zoom: Float = 1f) { home?.let { Image(it, null, Modifier.fillMaxSize().then(if (blur > 0 && Build.VERSION.SDK_INT >= 31) Modifier.blur((blur * .3f * zoom).dp) else Modifier), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) } ?: Box(Modifier.fillMaxSize().background(LocalSkin.current.soft)) }

/** The piece itself, standing over a picture of home. */
@Composable private fun Stage(id: String, p: Piece, q: Derived, home: ImageBitmap?, face: Typeface?, icons: List<Pair<String, ImageBitmap?>>) { val s = LocalSkin.current; val k = remember(p, q, s) { Skin(Engine.dress(q, p), s.display, s.words, piece = p) }
    Box(Modifier.fillMaxWidth().padding(16.dp, 0.dp).height(if (id == Piece.CARD) 190.dp else 216.dp).clip(s.card).testTag("wear stage").semantics { contentDescription = "How it looks now" }) { Behind(home, p.blur ?: 0)
        when (id) {
            Piece.CARD -> key(k) { AndroidView({ c -> val d = c.resources.displayMetrics; Island(c, k, RectF(d.widthPixels / 2f - 24 * d.density, 8 * d.density, d.widthPixels / 2f - 8 * d.density, 24 * d.density), face, {}, {}, sample = true).also { v -> v.show(null, Island.Inside(listOf(Island.Line("a", "A message", "", 2, null) {}), 0, listOf(Reading("Battery", "82", "%", sub = "Until about 9 PM"), Reading("Next", "Standup", sub = "In 25 min"), Reading("Alarm", "7:00", sub = "Tomorrow")).zip(listOf("battery", "event", "alarm")) { r, k -> Island.Fact(k, r) })) } }, Modifier.fillMaxSize()) }
            Piece.EDGE -> key(k, icons.size) { AndroidView({ c -> EdgePanel(c, k, false, 108 * c.resources.displayMetrics.density, face, sample = true) {}.also { v -> v.items(icons.map { EdgeItem(it.first, null) {} } + EdgeItem("Torch", Glyphs.TORCH) {} + EdgeItem("Lock", Glyphs.LOCK) {}); v.stand() } }, Modifier.fillMaxSize(), update = { v -> icons.forEachIndexed { i, (_, b) -> v.icon(i, b?.let { x -> x.asAndroidBitmap() }) } }) }
            else -> CompositionLocalProvider(LocalSkin provides k, LocalFace provides k.words) { Column(Modifier.fillMaxSize().background(k.tray).padding(vertical = 10.dp)) { if (id == Piece.SHADE) { Text("9:41", Modifier.padding(horizontal = 16.dp), 34.sp * k.headSize, face = k.display); Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { listOf(Glyphs.TORCH, Glyphs.SOUND, Glyphs.BELL, Glyphs.LOCK).forEachIndexed { i, g -> Box(Modifier.weight(1f).height(44.dp).clip(k.button).background(if (i == 0) k.pop else k.soft).let { if (k.lined && i > 0) it.border(k.stroke.dp, k.soft2, k.button) else it }, Alignment.Center) { Glyph(g, 20.dp, if (i == 0) k.onPop else k.ink) } } }; Card { Text("A message", Modifier.padding(horizontal = 14.dp)); Text("This is how your notifications read.", Modifier.padding(horizontal = 14.dp), 14.sp, k.dim) } }
                else { Head("Apps", small = true); Row(Modifier.fillMaxWidth().padding(16.dp, 2.dp), Arrangement.spacedBy(12.dp)) { icons.take(5).forEach { (_, b) -> b?.let { Image(it, null, Modifier.size(44.dp)) } } }; Card { Text("Settings and lists look like this", Modifier.padding(horizontal = 14.dp)) }; Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill("A button", {}); Pill("Main", {}, main = true) } } } }
        } } }
