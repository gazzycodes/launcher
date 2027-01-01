package com.urujlabs.unplain.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/**
 * How one piece outside the home screen looks. Everything left out follows the look, so a piece nobody touched changes along with it.
 * [clear], [blur] and [size] are 0 to 100 (size 50 is normal), [shape] is the same 0 to 127 as the look's soft to sharp dial, [line] is 0 none, 1 thin, 2 strong,
 * and [move] is 0 lively, 1 calm, 2 hardly.
 */
@Serializable
data class Piece(val color: Int? = null, val back: Int? = null, val clear: Int? = null, val blur: Int? = null, val shape: Int? = null, val size: Int? = null, val line: Int? = null, val move: Int? = null) {
    val isPlain get() = this == PLAIN
    fun safe() = Piece(color?.and(0xffffff), back?.and(0xffffff), clear?.coerceIn(0, 100), blur?.coerceIn(0, 100), shape?.coerceIn(0, 127), size?.coerceIn(0, 100), line?.coerceIn(0, 2), move?.coerceIn(0, 2))
    companion object { private val PLAIN = Piece(); const val CARD = "card"; const val EDGE = "edge"; const val SHADE = "shade"; const val PAGES = "pages"; val ALL = listOf(CARD, EDGE, SHADE, PAGES)
        /** Ready-made ones to start from. */
        class Ready(val name: String, val piece: Piece)
        val READY = listOf(Ready("With the look", Piece()), Ready("Glass", Piece(clear = 45, blur = 70, line = 1)), Ready("Black", Piece(back = 0x000000, line = 0)), Ready("Night line", Piece(back = 0x05070c, line = 2, shape = 60)), Ready("Paper", Piece(back = 0xf4f1ea, line = 0, shape = 20)), Ready("Sharp", Piece(shape = 118, line = 2)), Ready("Bubble", Piece(shape = 0, line = 0)), Ready("Clear", Piece(clear = 80, blur = 100, line = 0))) }
}

/** What home itself has beyond the look: pieces moved, resized or with their own font, the tidy grid, and widgets of ours on it. Nothing in here names an app. */
@Serializable
data class Parts(val trims: Map<String, Trim> = emptyMap(), val nudges: Map<String, Nudge> = emptyMap(), val stretch: Map<String, Stretch> = emptyMap(), val cells: Map<String, Cell> = emptyMap(), val widgets: List<BoardItem> = emptyList()) {
    companion object {
        private val PIECE = Regex("[a-z]{1,24}"); private val PLACED = Regex("\\d{1,2}/[a-z]{1,24}"); private val KIND = Regex("[a-z]{0,12}:[a-z]{0,12}:[a-z]{0,12}")
        fun of(s: HomeState): Parts { val w = if (Grid.on(s.look)) s.board.filter { it.at != BoardItem.PAGE && it.id < 0 && it.kind.isNotEmpty() } else emptyList(); val ids = w.map { Grid.board(it.id) }
            return clean(Parts(s.trims.filterKeys { PIECE.matches(it) || it in ids }, s.nudges.filterKeys { PLACED.matches(it) }, s.stretch.filterKeys { PLACED.matches(it) }, if (Grid.on(s.look)) s.cells.filterKeys { it == Grid.CLOCK || it in ids } else emptyMap(), w)) }
        fun clean(p: Parts): Parts { val w = p.widgets.filter { it.id in -9999..-1 && KIND.matches(it.kind) }.distinctBy { it.id }.take(24).map { BoardItem(it.id, it.height.coerceIn(60, 700), cols = it.cols.coerceIn(1, 4), at = BoardItem.GRID, kind = it.kind) }; val ids = w.map { Grid.board(it.id) }
            return Parts(p.trims.filterKeys { PIECE.matches(it) || it in ids }.mapValues { it.value.safe() }.filterValues { !it.isPlain }, p.nudges.filterKeys { PLACED.matches(it) }, p.stretch.filterKeys { PLACED.matches(it) }.mapValues { it.value.safe() }, p.cells.filterKeys { it == Grid.CLOCK || it in ids }.filterValues { it.within(Grid.COLS.last, Grid.ROWS.last) }, w) }
        /** Puts [p] on [s]. Pieces that are the person's own, their apps and widgets of other apps, keep what they have. */
        fun wear(s: HomeState, p: Parts): HomeState { val mine = s.board.filter { it.at == BoardItem.GRID && it.id < 0 }; val stay = if (p.cells.isEmpty() && p.widgets.isEmpty()) s.board else s.board - mine.toSet(); var free = -1; val new = p.widgets.associate { w -> while (stay.any { it.id == free }) free--; w.id to free-- }
            fun name(k: String) = if (k.startsWith(Grid.BOARD)) Grid.board(new[k.removePrefix(Grid.BOARD).toIntOrNull()] ?: 0) else k
            val n = s.copy(trims = s.trims.filterKeys { !PIECE.matches(it) } + p.trims.mapKeys { name(it.key) }, nudges = s.nudges.filterKeys { !PLACED.matches(it) } + p.nudges, stretch = s.stretch.filterKeys { !PLACED.matches(it) } + p.stretch, board = stay + p.widgets.map { it.copy(id = new.getValue(it.id)) })
            return if (p.cells.isEmpty() || !Grid.on(n.look)) n else n.at(p.cells.mapKeys { name(it.key) }) }
    }
}

/**
 * A whole setup to give to someone: the look, scenes, ring, edge panel, shade, gestures and how each piece looks.
 * It never holds apps, folders, hidden apps, places, usage or anything else about the person.
 */
@Serializable
data class Setup(val look: Look, val prefs: Prefs = Prefs(), val pieces: Map<String, Piece> = emptyMap(), val scenes: List<Scene> = emptyList(), val saved: List<Look> = emptyList(), val v: Int = 1, /** Null in codes from before build 8. Then whoever loads one keeps their own. */ val parts: Parts? = null) {
    /** What is inside, in words, for the page that asks before sharing or loading. */
    fun inside(): List<Pair<String, String>> = listOfNotNull("Look" to Engine.derive(look).name, if (scenes.isEmpty()) null else "Scenes" to scenes.joinToString { it.name }, if (saved.isEmpty()) null else "Saved looks" to "${saved.size}",
        "Camera ring" to if (prefs.ring) "On" else "Off", "Edge lights" to if (prefs.lights) "On" else "Off", "Edge panel" to if (prefs.edge) "On, without its apps" else "Off", "Notification shade" to if (prefs.shade) "On" else "Off", if (!Grid.on(look)) null else "Tidy grid" to Grid.size(look).let { "${it.first} by ${it.second}" } + (parts?.widgets?.size ?: 0).let { if (it == 0) "" else ", with $it ${if (it == 1) "widget" else "widgets"}" }, if (parts == null || parts.trims.isEmpty() && parts.stretch.isEmpty() && parts.nudges.isEmpty()) null else "Pieces of home" to "Their own fonts, sizes and places", "Gestures and buttons" to "As they are set",
        if (pieces.isEmpty()) null else "Own styling" to pieces.keys.mapNotNull { NAMES[it] }.joinToString())
    companion object {
        val NAMES = mapOf(Piece.CARD to "ring card", Piece.EDGE to "edge panel", Piece.SHADE to "shade", Piece.PAGES to "pages"); const val MARK = "UNPLAIN1."; /** What codes began with while the app was still called Facet. They load for good. */ private const val OLD = "FACET1."; private const val MOST = 200_000; private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }
        /** Only the settings that are about looks and feel. */
        private fun public(p: Prefs) = Prefs(gestures = p.gestures.filterKeys { it in Prefs.DEFAULT_GESTURES }.filterValues { it.length < 20 && it.all { c -> c in 'a'..'z' } }, haptics = p.haptics, showStatusBar = p.showStatusBar, navButtons = p.navButtons, soon = p.soon, wallDim = p.wallDim.coerceIn(0, 100), clock24 = p.clock24,
            edge = p.edge, edgeLeft = p.edgeLeft, edgeAt = p.edgeAt.coerceIn(0, 100), edgeLine = p.edgeLine.coerceIn(0, 100), edgeSlide = p.edgeSlide, ring = p.ring, ringSize = p.ringSize.coerceIn(0, 100), ringDown = p.ringDown.coerceIn(0, 100), ringKind = p.ringKind.coerceIn(0, 6), ringTint = p.ringTint.coerceIn(0, 3), ringBattery = p.ringBattery, ringRests = p.ringRests,
            ringColor = p.ringColor?.and(0xffffff), ringWide = p.ringWide.coerceIn(0, 100), ringMove = p.ringMove.coerceIn(0, 2), ringCalls = p.ringCalls, ringNotes = p.ringNotes, ringPower = p.ringPower, spot = p.spot, lights = p.lights, lightKind = p.lightKind.coerceIn(0, 5), lightWhere = p.lightWhere.coerceIn(0, 2), lightTint = p.lightTint.coerceIn(0, 4), lightColor = p.lightColor?.and(0xffffff), lightWide = p.lightWide.coerceIn(0, 100), lightMove = p.lightMove.coerceIn(0, 2), lightNotes = p.lightNotes, lightCalls = p.lightCalls, lightPower = p.lightPower, badges = p.badges.coerceIn(0, 2), missed = p.missed, moons = p.moons, levels = p.levels, growth = p.growth, shade = p.shade, gaps = p.gaps.coerceIn(0, 2))
        /** A scene without the parts that say something about the person: a place, an app, their own set of apps. One that needs them stays off. */
        private fun public(s: Scene) = Scene(s.id.take(12), s.name.trim().take(24), s.look, null, s.on && s.place == null && s.afterApp == null, s.from?.coerceIn(0, 1439), s.to?.coerceIn(0, 1439), s.days.filter { it in 1..7 }.toSet(), s.charging, s.headphones, s.wifi)
        fun of(s: HomeState) = clean(Setup(s.look, s.prefs, s.pieces, s.scenes, s.saved.take(12), parts = Parts.of(s)))
        private fun clean(s: Setup) = Setup(s.look.safe(), public(s.prefs), s.pieces.filterKeys { it in Piece.ALL }.mapValues { it.value.safe() }.filterValues { !it.isPlain }, s.scenes.take(30).map { public(it.copy(look = it.look.safe())) }.distinctBy { it.id }, s.saved.take(12).map { it.safe() }, parts = s.parts?.let { Parts.clean(it) })
        fun encode(s: Setup): String { val o = ByteArrayOutputStream(); DeflaterOutputStream(o, java.util.zip.Deflater(9, true)).use { it.write(json.encodeToString(clean(s)).toByteArray()) }; return MARK + Base64.getUrlEncoder().withoutPadding().encodeToString(o.toByteArray()) }
        /** The setup in [text], wherever it stands in it, or null. Whatever it says, only looks and settings can come out. */
        fun find(text: String): Setup? = Regex("(?:" + Regex.escape(MARK) + "|" + Regex.escape(OLD) + ")([0-9A-Za-z_-]{20,60000})").find(text)?.groupValues?.get(1)?.let { c -> runCatching { val b = Base64.getUrlDecoder().decode(c); val i = InflaterInputStream(ByteArrayInputStream(b), Inflater(true)); val o = ByteArrayOutputStream(); val buf = ByteArray(8192); while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n); if (o.size() > MOST) return null }; clean(json.decodeFromString<Setup>(o.toString("UTF-8"))) }.getOrNull() }
        /** Puts [n] on [s]. Apps, folders and everything personal stay, and so does what this person allowed or has seen. On a locked home nothing moves either. */
        fun wear(s: HomeState, n: Setup): HomeState { val p = n.prefs; val old = s.prefs; val k = s.dress(n.look).look; return s.copy(look = if (old.lockHome) k.placed(s.look) else k, pieces = n.pieces, scenes = n.scenes, saved = (n.saved + s.saved).distinctBy { ShareCode.encode(it) }.take(60),
            prefs = p.copy(iconPack = old.iconPack, clock24 = p.clock24 ?: old.clock24, lockHome = old.lockHome, drawerIcons = old.drawerIcons, edgeItems = old.edgeItems, peek = old.peek, ringWords = old.ringWords, grow = old.grow, rewind = old.rewind, rewindOut = old.rewindOut, lightLocked = old.lightLocked, badgeOut = old.badgeOut, met = old.met)).let { x -> n.parts?.let { p -> Parts.wear(x, p).let { if (old.lockHome) it.copy(nudges = x.nudges, stretch = x.stretch, board = x.board, grids = x.grids, trims = it.trims.filterKeys { k -> !k.startsWith(Grid.BOARD) || k in x.trims }.mapValues { (k, t) -> t.copy(off = x.trims[k]?.off == true) } + x.trims.filter { (k, t) -> t.off && k !in it.trims }) else it } } ?: x }.seated() }
    }
}
