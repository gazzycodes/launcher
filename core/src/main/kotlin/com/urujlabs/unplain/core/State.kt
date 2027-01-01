package com.urujlabs.unplain.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Changes to one app's icon. Null means "as the look decides". */
@Serializable
data class Own(val icon: Int? = null, val color: Int? = null, val size: Int? = null, val shape: Int? = null, val label: String? = null, val art: String? = null, /** A font of its own for the name, out of [Engine.FACES], and how large it is (32 is normal). */ val font: Int? = null, val text: Int? = null, /** Whether the others make room for a larger one, as with [Stretch.push]. */ val push: Boolean = false, /** Whether it shows its news where it is large enough. Null is as [Prefs.grow] says. */ val live: Boolean? = null) {
    val isEmpty get() = this == Own()
}

/** How far a piece was moved from where its layout puts it, in thousandths of the screen. */
@Serializable data class Nudge(val x: Int, val y: Int)
/** Several apps in one place, or with [fuse] a new piece made of two, see [Fuse]. [with] is what it needs to know: minutes, or a person's id in the app. */
@Serializable data class Folder(val name: String, val apps: List<String>, val fuse: String? = null, val with: String? = null)
/**
 * A widget. [height] is in dp and [cols] is how many of the page's four columns it takes. [at] says where it sits: 0 on the widgets page,
 * 1 at the top of home, 2 at the bottom. [kind] is only set for the launcher's own widgets ("type:what:kind"), whose ids are below zero,
 * and for the kept spot of another app's widget that Android didn't let along ([SPOT]). [from] is the part of the other app that draws it, so a backup knows which one it was.
 */
@Serializable data class BoardItem(val id: Int, val height: Int, val half: Boolean = false, val cols: Int = 4, val at: Int = PAGE, val kind: String = "", val from: String? = null) { /** A widget of another app that has to be added once more. Its place and size are kept. */ val isSpot get() = kind == SPOT; /** One of the launcher's own. */ val own get() = kind.isNotEmpty() && !isSpot
    companion object { const val SPOT = "spot"; const val PAGE = 0; const val TOP = 1; const val BOTTOM = 2; /** Only on the tidy grid. */ const val GRID = 3 } }

/** Fits widgets of different widths together, each as high up as it can go. */
object Shelf {
    const val COLS = 4; const val GAP = 10
    class Spot(val item: BoardItem, val col: Int, val y: Int)
    fun place(items: List<BoardItem>): List<Spot> { val top = IntArray(COLS); return items.map { w -> val c = w.cols.coerceIn(1, COLS); var best = 0; var y = Int.MAX_VALUE
        for (s in 0..COLS - c) { val t = (s until s + c).maxOf { top[it] }; if (t < y) { y = t; best = s } }
        for (i in best until best + c) top[i] = y + w.height + GAP; Spot(w, best, y) } }
    fun height(s: List<Spot>) = s.maxOfOrNull { it.y + it.item.height } ?: 0
    /** A good first size for another app's widget. [cw] and [ch] are how many squares of a home screen it asks for, [w] and [h] its smallest size in dp. */
    fun size(cw: Int, ch: Int, w: Int, h: Int, canGrow: Boolean): Pair<Int, Int> { val c = (if (cw > 0) cw else (w + 25) / 80 + 1).coerceIn(1, COLS); val r = (if (ch > 0) ch else (h + 20) / 80 + 1).coerceIn(1, 5)
        val cols = if (c == 3) 4 else c; val rows = if (canGrow && r == 1 && cols == 4) 2 else r; return cols to maxOf(rows * 96 - GAP, h.coerceAtMost(560)) }
}

/** A spot on the map. [within] is how far off, in metres, the phone's own answer may be. */
@Serializable data class Place(val lat: Double, val lon: Double, val within: Int = 0) {
    fun metres(o: Place): Double { val r = Math.PI / 180; val a = Math.sin((o.lat - lat) * r / 2).let { it * it } + Math.cos(lat * r) * Math.cos(o.lat * r) * Math.sin((o.lon - lon) * r / 2).let { it * it }; return 2 * 6_371_000 * Math.asin(Math.sqrt(a.coerceIn(0.0, 1.0))) }
    /** Near enough to count as there: 200 metres, or more when the phone only knows roughly where it is. */
    fun near(o: Place) = metres(o) <= 200 + (within + o.within).coerceAtMost(2500)
}
/** A look that switches itself on. Every condition that is set must hold; days use 1 = Monday. */
@Serializable
data class Scene(
    val id: String, val name: String, val look: Look, val home: List<String>? = null, val on: Boolean = true,
    val from: Int? = null, val to: Int? = null, val days: Set<Int> = emptySet(), val charging: Boolean? = null, val headphones: Boolean? = null, val wifi: Boolean? = null, val afterApp: String? = null, val place: Place? = null,
) {
    val hasTrigger get() = from != null || days.isNotEmpty() || charging != null || headphones != null || wifi != null || afterApp != null || place != null
}

/** Scenes to start from. Each keeps the person's own look and only moves it, so it still feels like theirs. */
object SceneIdeas {
    class Idea(val name: String, val why: String, val make: (Look) -> Scene)
    private fun turn(k: Look, d: Int, e: Int, s: Int, vararg p: Pair<String, Int?>): Look { val n = Look((k.d + d).coerceIn(0, 127), (k.e + e).coerceIn(0, 127), (k.s + s).coerceIn(0, 127), k.seed, k.pins); return p.fold(n) { a, (key, v) -> a.pin(key, v) } }
    val ALL = listOf(
        Idea("Night", "Black and quiet from 10 PM to 6 AM") { k -> Scene("", "Night", turn(k, -70, -80, -20, "palette" to 0, "layout" to 0, "wall" to 0, "icon" to 0), from = 22 * 60, to = 6 * 60) },
        Idea("Morning", "Light and simple from 6 to 9 AM") { k -> Scene("", "Morning", turn(k, -30, -20, -20, "palette" to 6, "layout" to 1, "wall" to null), from = 6 * 60, to = 9 * 60) },
        Idea("Work", "Every reading at hand on weekdays, 10 AM to 6 PM") { k -> Scene("", "Work", turn(k, 60, -10, 20, "layout" to 9), from = 10 * 60, to = 18 * 60, days = setOf(1, 2, 3, 4, 5)) },
        Idea("Weekend", "Loud on Saturday and Sunday") { k -> Scene("", "Weekend", turn(k, -10, 60, -10, "layout" to 6), days = setOf(6, 7)) },
        Idea("Charging", "Big clock while it charges") { k -> Scene("", "Charging", turn(k, -40, 20, 0, "layout" to 2), charging = true) },
        Idea("Headphones", "Bold colour when headphones are on") { k -> Scene("", "Headphones", turn(k, 0, 70, 0, "layout" to 5), headphones = true) },
    )
}

/** What the phone is doing, for scenes. minute = minutes since midnight. */
data class Moment(val minute: Int, val day: Int, val charging: Boolean, val headphones: Boolean, val wifi: Boolean, val lastApp: String?, val place: Place? = null)

object Scenes {
    fun clock(min: Int, h24: Boolean): String { val h = min / 60 % 24; val m = (min % 60).toString().padStart(2, '0'); return if (h24) "${h.toString().padStart(2, '0')}:$m" else "${(h + 11) % 12 + 1}:$m ${if (h < 12) "AM" else "PM"}" }
    /** When a scene starts, in words. */
    fun words(s: Scene, h24: Boolean, name: (String) -> String? = { it }): String { val n = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val w = listOfNotNull(
            s.from?.let { f -> if (f == s.to) null else "${clock(f, h24)} to ${clock(s.to ?: 0, h24)}" },
            when (s.days) { emptySet<Int>(), (1..7).toSet() -> null; (1..5).toSet() -> "Monday to Friday"; setOf(6, 7) -> "weekends"; else -> s.days.sorted().joinToString(" ") { n[it - 1] } },
            s.charging?.let { if (it) "while charging" else "on battery" }, s.headphones?.let { if (it) "with headphones" else "without headphones" }, s.wifi?.let { if (it) "on Wi-Fi" else "off Wi-Fi" }, s.place?.let { "at its place" }, s.afterApp?.let { "after ${name(it) ?: "an app that is gone"}" })
        return if (w.isEmpty()) (if (s.hasTrigger) "All the time" else "Only when you turn it on") else w.joinToString(", ").replaceFirstChar { it.uppercase() } }
    fun newId(all: List<Scene>) = "s" + (1..9999).first { n -> all.none { it.id == "s$n" } }
    fun holds(s: Scene, m: Moment): Boolean {
        if (!s.on || !s.hasTrigger) return false
        val f = s.from; val t = s.to
        if (f != null && t != null && f != t) {
            val night = f > t; if (if (night) m.minute < f && m.minute >= t else m.minute < f || m.minute >= t) return false
            // after midnight a night scene still belongs to the day it began
            val day = if (night && m.minute < t) (m.day + 5) % 7 + 1 else m.day
            if (s.days.isNotEmpty() && day !in s.days) return false
        } else if (s.days.isNotEmpty() && m.day !in s.days) return false
        return (s.charging == null || s.charging == m.charging) && (s.headphones == null || s.headphones == m.headphones) && (s.wifi == null || s.wifi == m.wifi) && (s.afterApp == null || s.afterApp == m.lastApp) && (s.place == null || m.place?.near(s.place) == true)
    }
    /** The scene with the most conditions wins, and the first in the list between equals. */
    fun pick(all: List<Scene>, m: Moment): Scene? = all.filter { holds(it, m) }.maxByOrNull { s -> listOf(s.from, s.charging, s.headphones, s.wifi, s.afterApp, s.place).count { it != null } * 2 + (if (s.days.isNotEmpty()) 1 else 0) }
    /** Minutes until a time condition may change, so the phone sleeps until then. */
    fun nextCheck(all: List<Scene>, minute: Int): Int? = all.filter { it.on }.flatMap { listOfNotNull(it.from, it.to, if (it.days.isNotEmpty()) 0 else null) }.map { ((it - minute) % 1440 + 1440) % 1440 }.map { if (it == 0) 1440 else it }.minOrNull()
}

@Serializable
data class Prefs(
    val gestures: Map<String, String> = DEFAULT_GESTURES,
    val iconPack: String? = null,
    val clock24: Boolean? = null,
    val haptics: Boolean = true,
    val showStatusBar: Boolean = true,
    val navButtons: Boolean = true,
    /** A row above the search bar with what is usually opened around this time. */
    val soon: Boolean = true,
    /** Holding an app shows what its notifications say. Off until someone asks for it. */
    val peek: Boolean = false,
    /** Nothing on home moves, grows, comes or goes until it is unlocked. */
    val lockHome: Boolean = false,
    val drawerIcons: Boolean = true,
    val wallDim: Int = 0,
    /** Drawn over other apps: a panel at the edge, and a ring round the front camera. Heights and sizes are 0 to 100. */
    val edge: Boolean = false, val edgeLeft: Boolean = false, val edgeAt: Int = 40,
    /** What the edge panel holds: app keys and "tool:" names. Null is the first six apps on home and three tools. How strong the line shows is 0 to 100. */
    val edgeItems: List<String>? = null, val edgeLine: Int = 60, /** Pulling the panel out, sliding to an app and letting go opens it. Otherwise the panel stays open until something is pressed. */ val edgeSlide: Boolean = false,
    val ring: Boolean = false, val ringSize: Int = 20, val ringDown: Int = 50,
    /** The ring's kind (0 goes with the look), its colour (0 accent, 1 second colour, 2 white, 3 both), whether it shows the battery, and whether it hides until something happens. */
    val ringKind: Int = 0, val ringTint: Int = 0, val ringBattery: Boolean = false, val ringRests: Boolean = false,
    /** A colour of its own for the ring, how thick it is, how much it moves (0 lively, 1 calm, 2 hardly), and what it reacts to. */
    val ringColor: Int? = null, val ringWide: Int = 50, val ringMove: Int = 0, val ringCalls: Boolean = true, val ringNotes: Boolean = true, val ringPower: Boolean = true,
    /** A spot right under the camera that takes taps for the ring, where the status bar keeps them from the ring itself. */
    val spot: Boolean = true,
    /** Lights along the screen's edges, over every app: their kind (0 goes with the look), where they run (0 all round, 1 the sides, 2 top and bottom), their colour (as the ring's, and 4 is the app's own), how wide, how much they move, and what they react to. */
    val lights: Boolean = false, val lightKind: Int = 0, val lightWhere: Int = 0, val lightTint: Int = 0, val lightColor: Int? = null, val lightWide: Int = 50, val lightMove: Int = 0, val lightNotes: Boolean = true, val lightCalls: Boolean = true, val lightPower: Boolean = true,
    /** Wake a dark, locked screen for a moment to show them. Only the lights, never what a notification says. */
    val lightLocked: Boolean = false,
    /** The ring's card says what waiting notifications say. Off until someone asks for it. */
    val ringWords: Boolean = false,
    /** Features that have introduced themselves already. */
    val met: Set<String> = emptySet(),
    /** Waiting notifications on icons: 0 nothing, 1 a dot, 2 how many. */
    val badges: Int = 2,
    /** A hollow ring on apps whose notifications are out of sight and that weren't opened since. */
    val missed: Boolean = true,
    /** A small moon on apps left alone for two weeks. */
    val moons: Boolean = true,
    /** A level under each icon: how much that app was used today, next to the one used most. */
    val levels: Boolean = true,
    /** A small arrow on apps that take much more storage than days ago. Off until someone asks for it. */
    val growth: Boolean = false,
    /** Apps whose waiting notifications aren't shown on their icon, as [Waits.key] says it. */
    val badgeOut: Set<String> = emptySet(),
    /** The launcher's own notification shade, on home and over other apps. */
    val shade: Boolean = false,
    /** What an app leaves behind on home: 0 a box to press for another app, 1 its empty place, 2 nothing, and the others move up. */
    val gaps: Int = BOX,
    /** Apps that were made large show their latest message, song or event. Off until someone asks for it. */
    val grow: Boolean = false,
    /** A shake lets the pieces of home go. Off until someone asks for it. */
    val loose: Boolean = false,
    /** Remember what waited today, to turn back to. Off until someone asks for it. [rewindOut] are the packages it never remembers. */
    val rewind: Boolean = false, val rewindOut: Set<String> = emptySet(),
) {
    /** These settings, with how things look and what they hold taken from [o]. For undo. */
    fun dressed(o: Prefs) = copy(edge = o.edge, edgeLeft = o.edgeLeft, edgeAt = o.edgeAt, edgeItems = o.edgeItems, edgeLine = o.edgeLine, edgeSlide = o.edgeSlide, ring = o.ring, ringSize = o.ringSize, ringDown = o.ringDown, ringKind = o.ringKind, ringTint = o.ringTint, ringBattery = o.ringBattery, ringRests = o.ringRests, ringColor = o.ringColor, ringWide = o.ringWide, ringMove = o.ringMove, ringCalls = o.ringCalls, ringNotes = o.ringNotes, ringPower = o.ringPower, spot = o.spot, lights = o.lights, lightKind = o.lightKind, lightWhere = o.lightWhere, lightTint = o.lightTint, lightColor = o.lightColor, lightWide = o.lightWide, lightMove = o.lightMove, lightNotes = o.lightNotes, lightCalls = o.lightCalls, lightPower = o.lightPower, lightLocked = o.lightLocked, shade = o.shade, gestures = o.gestures, badges = o.badges, missed = o.missed, moons = o.moons, levels = o.levels, growth = o.growth, badgeOut = o.badgeOut, wallDim = o.wallDim, gaps = o.gaps, grow = o.grow, loose = o.loose)
    /** What is in the edge panel. With [extras], the tools that need the accessibility service are there from the start. */
    fun edge(home: List<String>, extras: Boolean = false) = edgeItems ?: (home.filter { !it.startsWith(HomeState.FOLDER) && !it.startsWith(HomeState.GAP) }.take(6) + if (extras) listOf("tool:shot", "tool:quick", "tool:lock") else listOf("tool:quick", "tool:torch", "tool:sound"))
    companion object { const val BOX = 0; const val EMPTY = 1; const val CLOSE = 2; const val EDGE_MOST = 24; val DEFAULT_GESTURES = mapOf("up" to "apps", "down" to "notifications", "double" to "lock", "left" to "board", "right" to "none", "hold" to "style", "clock" to "alarms") }
}

/** Everything the launcher remembers. Saved as one JSON file, which is also the backup file. */
@Serializable
data class HomeState(
    val version: Int = 1,
    val look: Look = START,
    val own: Map<String, Own> = emptyMap(),
    val clockColor: Int? = null,
    val home: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val folders: Map<String, Folder> = emptyMap(),
    val saved: List<Look> = emptyList(),
    val taste: Taste = Taste(),
    val board: List<BoardItem> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    /** Moved pieces, by layout and piece: "9/clock". A layout keeps its own, so changing layouts and back loses nothing. */
    val nudges: Map<String, Nudge> = emptyMap(),
    /** Resized pieces, named the same way. */
    val stretch: Map<String, Stretch> = emptyMap(),
    /** Fonts, text sizes and colours that single pieces have of their own, by piece: "clock", "date", "batterybar", "board:3". */
    val trims: Map<String, Trim> = emptyMap(),
    /** Where everything sits on the tidy grid, by the grid's size: "5x7". Each size keeps its own, and so does a scene with its own apps: "s1:5x7". */
    val grids: Map<String, Map<String, Cell>> = emptyMap(),
    val prefs: Prefs = Prefs(),
    /** How pieces outside home look, where someone changed them. */
    val pieces: Map<String, Piece> = emptyMap(),
    /** Styles someone made and kept, to put on any piece. */
    val mine: List<Piece> = emptyList(),
    /** What the small readings of a layout show, where someone picked something else: "ring" to "battery". */
    val picks: Map<String, String> = emptyMap(),
    val setupDone: Boolean = false,
) {
    /** What one step of undo brings back. */
    /** Whether any app may show its news. */
    val grows get() = prefs.grow || own.values.any { it.live == true }
    val style get() = Style(look, own, clockColor, home, folders, scenes, nudges, pieces, prefs, stretch, trims, grids, board)
    fun with(s: Style) = copy(look = s.look, own = s.own, clockColor = s.clockColor, home = s.home, folders = s.folders, scenes = s.scenes, nudges = s.nudges, pieces = s.pieces, prefs = s.prefs?.let { prefs.dressed(it) } ?: prefs, stretch = s.stretch, trims = s.trims, grids = s.grids, board = s.board ?: board)
    /** Changes how one piece looks. One that is back to following the look is forgotten. */
    fun wear(piece: String, f: (Piece) -> Piece): HomeState { val n = f(pieces[piece] ?: Piece()).safe(); return copy(pieces = if (n.isPlain) pieces - piece else pieces + (piece to n)) }
    /** Home as it is while the scene [id] is on. */
    fun seen(id: String?): HomeState { val c = scenes.find { it.id == id } ?: return this; return copy(look = c.look, home = c.home ?: home, grids = if (c.home == null) grids else grids.filterKeys { it.startsWith("$id:") }.mapKeys { it.key.substringAfter(':') }) }
    /** A change made while the scene [id] is on. Its look, and its own apps if it has any, change in the scene; the everyday home stays as it was. */
    fun edit(id: String?, f: (HomeState) -> HomeState): HomeState { val n = edited(id, f); val now = n.seen(id).look.pins["seconds"]
        // seconds are about the person and not about one look: switched on or off anywhere, they are so everywhere
        return if (now == seen(id).look.pins["seconds"]) n else n.copy(look = n.look.pin("seconds", now), scenes = n.scenes.map { it.copy(look = it.look.pin("seconds", now)) }) }
    private fun edited(id: String?, f: (HomeState) -> HomeState): HomeState {
        val c = scenes.find { it.id == id } ?: return f(this); val a = f(seen(id))
        return a.copy(look = look, home = if (c.home == null) a.home else home, scenes = a.scenes.map { if (it.id == id) it.copy(look = a.look, home = if (c.home == null) null else a.home) else it }, grids = if (c.home == null) a.grids else grids.filterKeys { !it.startsWith("$id:") } + a.grids.mapKeys { "$id:${it.key}" }).tidy()
    }

    /** Puts another look on: from a card, a code or a finished set. Seconds that are on stay on. */
    fun dress(k: Look) = copy(look = if (look.pins["seconds"] == 1 && "seconds" !in k.pins) k.pin("seconds", 1) else k)

    // ---- the lock ----
    /** Where everything is and how large: all that the lock keeps. */
    private fun places(): List<Any?> { val q = Engine.derive(look); val grid = Grid.on(look); val own = "${q.layout}/"
        return listOf(q.layout, q.dateAt, if (grid) Triple(q.cols, q.rows, q.dock) else null, home, folders.mapValues { it.value.apps }, trims.filterValues { it.off }.keys, board.filter { it.at != BoardItem.PAGE }, if (grid) cells else nudges.filterKeys { it.startsWith(own) } to stretch.filterKeys { it.startsWith(own) }) }
    /** Whether anything is moved, resized, added or taken away between this home and [o]. */
    fun moves(o: HomeState) = places() != o.places()
    /**
     * A change while home is locked: what comes of it, or null when it would move things, which is then asked first.
     * Another look, a dial or a shuffle still works. It comes without its own arrangement.
     */
    fun locked(id: String?, f: (HomeState) -> HomeState): HomeState? { val was = seen(id); val a = edit(id, f).seated(); if (!was.moves(a.seen(id))) return a; if (a.seen(id).look.loose() == was.look.loose()) return null
        return edit(id) { f(it).let { n -> n.copy(look = n.look.placed(was.look)) } }.seated().takeIf { !was.moves(it.seen(id)) } }

    // ---- the tidy grid ----
    private val gridKey get() = Grid.size(look).let { "${it.first}x${it.second}" }
    /** Where everything sits, on the grid of the look that is on. */
    val cells: Map<String, Cell> get() = grids[gridKey] ?: emptyMap()
    /** Whether something is on home that the grid has no room for. */
    val unseated: List<String> get() = if (!Grid.on(look)) emptyList() else cells.let { m -> things().map { it.key }.filter { it !in m } }
    private fun things(size: Pair<Int, Int> = Grid.size(look)): List<Grid.Thing> { val (C, R) = size; val k = C / 4.0; val clock = if (trims[Grid.CLOCK]?.off == true) emptyList() else listOf(Grid.Thing(Grid.CLOCK, C, maxOf(1, R / 4)))
        return clock + board.filter { it.at != BoardItem.PAGE }.map { Grid.Thing(Grid.board(it.id), Math.round(it.cols * k).toInt().coerceIn(1, C), Math.round((it.height + 10) / (680.0 / R)).toInt().coerceIn(1, R)) } + home.map { Grid.Thing(it) } }
    fun at(m: Map<String, Cell>) = copy(grids = grids - gridKey + (gridKey to m))
    /** Gives everything on the grid a spot that has none yet. A size used for the first time starts from the one before it, so things stay where they are on the screen. */
    private fun seat(): HomeState { if (!Grid.on(look)) return this; val (C, R) = Grid.size(look); val t = things(); val old = grids[gridKey]
        val m = if (old != null) Grid.seat(old, t, C, R) else { val last = grids.entries.lastOrNull { ':' !in it.key }?.takeIf { e -> size(e.key).let { (c, r) -> e.value != Grid.auto(things(c to r).filter { it.key in e.value }, c, r) } }; if (last == null) Grid.auto(t, C, R) else size(last.key).let { (c, r) -> Grid.seat(Grid.scale(last.value.filterKeys { k -> t.any { it.key == k } }, c, r, C, R), t, C, R) } }
        return if (m == old) this else at(m) }
    private fun size(key: String) = key.substringAfter(':').split('x').let { it[0].toInt() to it[1].toInt() }
    /** The same, for the everyday home and for every scene. Called after each change, so that a spot is given once and then kept. */
    fun seated(): HomeState { var s = seat(); for (c in scenes) if (Grid.on(c.look)) s = s.edit(c.id) { it.seat() }; val ids = s.scenes.map { it.id }; val g = s.grids.filterKeys { ':' !in it || it.substringBefore(':') in ids }; return if (g.size == s.grids.size) s else s.copy(grids = g) }
    /**
     * A home for someone who is used to an ordinary one: rows of apps in their own colours, a dock, the clock on top and the phone's own wallpaper.
     * Everything that was on home is still there. With [fresh], for a first start, the buttons at the bottom make way too, and holding an empty spot moves things, as people expect.
     */
    fun familiar(fresh: Boolean = false): HomeState { val C = 5; val R = 7; val k = Look(look.d, look.e, look.s, look.seed).pin("layout", Grid.LAYOUT).pin("cols", C).pin("rows", R).pin("dock", 1).pin("labels", 1).pin("icon", 7).pin("wall", 11).pin("palette", look.pins["palette"])
        val m = LinkedHashMap<String, Cell>(); if (trims[Grid.CLOCK]?.off != true) m[Grid.CLOCK] = Cell(0, 0, C, 2); val l = home.filter { !it.startsWith(GAP) }; l.take(C).forEachIndexed { i, a -> m[a] = Cell(i, R - 1) }; val rest = l.drop(C).take(C * (R - 3)); val from = R - 1 - (rest.size + C - 1) / C; rest.forEachIndexed { i, a -> m[a] = Cell(i % C, from + i / C) }
        val s = copy(look = k, home = l, grids = grids - "${C}x$R" + ("${C}x$R" to m)).let { if (it.prefs.wallDim == 0) it.copy(prefs = it.prefs.copy(wallDim = 45)) else it }; return (if (fresh) s.copy(prefs = s.prefs.copy(navButtons = false, gestures = s.prefs.gestures + ("hold" to "arrange"))) else s).seated() }
    /** Puts everything side by side again: no gaps, nothing moved aside. Sizes stay. */
    fun arranged(): HomeState { val n = if (Grid.on(look)) cells.let { m -> home.sortedBy { k -> m[k]?.let { it.y * 100 + it.x } ?: 100_000 } } else home; val l = Engine.derive(look).layout; val s = copy(home = n.filter { !it.startsWith(GAP) }, nudges = nudges.filterKeys { !it.startsWith("$l/") }); if (!Grid.on(look)) return s
        val (C, R) = Grid.size(look); return s.at(Grid.auto(s.things().map { t -> cells[t.key]?.takeIf { !t.app }?.let { Grid.Thing(t.key, it.w, it.h) } ?: t }, C, R).let { m -> val big = cells.filter { (k, c) -> Grid.isApp(k) && c.w * c.h > 1 && k in m }; big.entries.fold(m) { a, (k, c) -> val from = a.getValue(k); Grid.put(a, k, Cell(minOf(from.x, C - c.w), maxOf(0, minOf(from.y, R - c.h)), c.w, c.h), C, R) ?: a } }) }
    /** Moves a piece on the grid. A gap it lands on is filled by it. */
    fun place(key: String, to: Cell): HomeState { val (C, R) = Grid.size(look); val m = Grid.put(cells, key, to, C, R) ?: return this; return copy(home = home.filter { !it.startsWith(GAP) || it in m }).at(m) }
    fun size(key: String, w: Int, h: Int): HomeState { val (C, R) = Grid.size(look); val m = Grid.size(cells, key, w, h, C, R); return copy(home = home.filter { !it.startsWith(GAP) || it in m || it !in cells }).at(m) }
    fun trim(id: String, f: (Trim) -> Trim): HomeState { val t = f(trims[id] ?: Trim()).safe(); return copy(trims = if (t.isPlain) trims - id else trims + (id to t)) }
    fun stretch(layout: Int, id: String, z: Stretch?) = "$layout/$id".let { k -> copy(stretch = if (z == null || z.isPlain) stretch - k else stretch + (k to z.safe())) }

    // ---- apps come and go, and the others stay where they are ----
    private fun gap(used: Collection<String> = emptyList()): String { val all = (home + scenes.flatMap { it.home ?: emptyList() } + used).toSet(); return GAP + (1..9999).first { GAP + it !in all } }
    /** [to] takes the exact place of [from]: in the order, on every grid, and where a layout was changed by hand. */
    private fun instead(from: String, to: String): HomeState { fun <T> over(m: Map<String, T>) = m.filterKeys { it.substringAfter('/') != to } + m.filterKeys { it.substringAfter('/') == from }.mapKeys { it.key.substringBefore('/') + "/" + to }
        return copy(home = home.map { if (it == from) to else it }, nudges = over(nudges), stretch = over(stretch), grids = grids.mapValues { (k, m) -> if (':' in k || from !in m) m else (m - from - to) + (to to m.getValue(from)) }) }
    private fun forget(gone: String) = copy(home = home - gone, nudges = nudges.filterKeys { it.substringAfter('/') != gone }, stretch = stretch.filterKeys { it.substringAfter('/') != gone })
    /** Takes something off home. What stays behind is up to the person: see [Prefs.gaps]. */
    fun leave(key: String): HomeState = if (key !in home) this else if (key.startsWith(GAP)) forget(key) else if (prefs.gaps == Prefs.CLOSE) copy(home = home - key) else instead(key, gap())
    /** Puts [key] into the gap [at]. From somewhere else on home, it leaves that place. */
    fun fill(at: String, key: String): HomeState = if (at !in home || at == key) this else leave(key).let { s -> s.instead(at, key).forget(at).let { n -> n.copy(home = n.home.distinct()) } }
    /** [new] takes the exact place of [old], which leaves home. */
    fun trade(old: String, new: String): HomeState = if (new in home || old !in home) this else instead(old, new)
    /** Puts [key] on home: into the first gap, or after the others. [room] is how many this look can show. Null when home is full. */
    fun add(key: String, room: Int = Int.MAX_VALUE): HomeState? { if (key in home) return this; home.firstOrNull { it.startsWith(GAP) && (!Grid.on(look) || it in cells) && home.indexOf(it) < room }?.let { return fill(it, key) }
        if (Grid.on(look)) { val (C, R) = Grid.size(look); val c = Grid.next(cells, C, R) ?: return null; return copy(home = home + key).at(cells + (key to c)) }; return if (home.size >= room) null else copy(home = home + key) }
    /** Puts [key] into the free spot [c] of the grid. */
    fun add(key: String, c: Cell): HomeState = leave(key).let { s -> s.copy(home = s.home + key).at(s.cells - key + (key to c)) }
    /** Two things on home change places, and nothing else moves. */
    fun swap(key: String, other: String): HomeState = if (key == other || key !in home || other !in home) this else copy(home = home.map { if (it == key) other else if (it == other) key else it })
    fun nudge(layout: Int, id: String, n: Nudge?) = "$layout/$id".let { k -> copy(nudges = if (n == null || (n.x == 0 && n.y == 0)) nudges - k else nudges + (k to n)) }
    fun hide(key: String, on: Boolean): HomeState = if (!on) copy(hidden = hidden - key) else scenes.filter { it.home != null }.fold(copy(hidden = hidden + key).leave(key)) { s, c -> s.edit(c.id) { it.leave(key) } }
    /** A scene's own apps can use a folder that the everyday home doesn't show, so a folder goes only when no home has it. */
    private fun tidy(): HomeState { val used = (home + scenes.flatMap { it.home ?: emptyList() }).toSet(); return if (folders.keys.all { it in used }) this else copy(folders = folders.filterKeys { it in used }) }
    fun own(key: String, f: (Own) -> Own): HomeState { val o = f(own[key] ?: Own()); return copy(own = if (o.isEmpty) own - key else own + (key to o)) }

    /** Drops apps that are gone and folders that emptied. Their places stay, as with anything that leaves home. [gone] is asked per app, so a phone that is still starting up loses nothing. */
    fun without(gone: (String) -> Boolean): HomeState {
        val f = folders.mapValues { (_, v) -> v.copy(apps = v.apps.filterNot(gone)) }; val dead = f.filterValues { it.apps.isEmpty() }.keys
        fun clean(s: HomeState): HomeState = s.home.fold(s) { n, k -> val a = f[k]; if (k.startsWith(GAP)) n else if (k in dead || (a == null && !k.startsWith(FOLDER) && gone(k))) n.leave(k) else if (a != null && a.apps.size == 1) (if (a.apps[0] in n.home) n.leave(k) else n.instead(k, a.apps[0])) else n }
        val n = scenes.filter { it.home != null }.fold(clean(this)) { s, c -> s.edit(c.id) { clean(it) } }.let { it.copy(folders = f - dead) }.tidy(); return if (n == this) this else n
    }
    // ---- a backup comes in ----
    /**
     * What a backup holds, made ready for this launcher. [held] says whether a widget of another app is already here: Android ties those to the app that added them,
     * so all others keep their place and size as a spot to fill again. [selves] are this launcher's own packages, now and before: a home screen never shows itself.
     */
    fun arrived(held: (BoardItem) -> Boolean, selves: Set<String>): HomeState { fun self(k: String) = '/' in k && k.substringBefore('/') in selves
        return copy(board = board.map { if (it.kind.isNotEmpty() || held(it)) it else it.copy(kind = BoardItem.SPOT) }, hidden = hidden.filterNot(::self).toSet(), own = own.filterKeys { !self(it) }, setupDone = true,
            prefs = prefs.copy(edgeItems = prefs.edgeItems?.filterNot(::self), badgeOut = prefs.badgeOut.filterNot { it.substringBeforeLast('#') in selves }.toSet(), rewindOut = prefs.rewindOut - selves)).without(::self) }
    /** The spot [id] gets its widget back, right where it was and just as large. */
    fun refill(id: Int, with: BoardItem): HomeState { if (board.none { it.id == id && it.isSpot }) return this; val was = Grid.board(id); val now = Grid.board(with.id); fun <T> names(m: Map<String, T>) = m.mapKeys { (k, _) -> if (k == was) now else if (k.endsWith("/$was")) k.removeSuffix(was) + now else k }
        return copy(board = board.map { if (it.id == id) it.copy(id = with.id, kind = with.kind, from = with.from) else it }, trims = names(trims), nudges = names(nudges), stretch = names(stretch), grids = grids.mapValues { names(it.value) }) }
    /** Spots that still wait for their widget. */
    val spots get() = board.filter { it.isSpot }
    /** Whether home, or one of its scenes, shows a picture of the person's own. */
    val wantsPhoto get() = (listOf(look) + scenes.map { it.look }).any { Engine.derive(it).wall == 12 }
    /** What someone finds again here, line by line, in plain words. */
    fun carried(): List<Pair<String, String>> {
        fun n(c: Int, one: String, many: String = "${one}s"): String? = when (c) { 0 -> null; 1 -> "1 $one"; else -> "$c $many" }
        val apps = home.count { !it.startsWith(FOLDER) && !it.startsWith(GAP) }; val f = folders.values
        return listOfNotNull("Look" to Engine.derive(look).name + (if (saved.isEmpty()) "" else ", and ${n(saved.size, "saved look")}"), (listOfNotNull(n(apps, "app"), n(f.count { it.fuse == null }, "folder"), n(f.count { it.fuse != null }, "pair that became one", "pairs that became one"))).takeIf { it.isNotEmpty() }?.let { "Home" to it.joinToString(", ") },
            n(board.count { it.own }, "widget of Unplain's own", "widgets of Unplain's own")?.let { "Widgets" to it }, n(own.size, "app with its own style, name or size", "apps with their own style, name or size")?.let { "Icons" to it }, n(hidden.size, "app")?.let { "Hidden" to it }, n(scenes.size, "scene")?.let { "Scenes" to it },
            "Ring, lights, panel, shade" to listOfNotNull("ring".takeIf { prefs.ring }, "lights".takeIf { prefs.lights }, "panel".takeIf { prefs.edge }, "shade".takeIf { prefs.shade }).let { if (it.isEmpty()) "All off, as before" else it.joinToString(", ").replaceFirstChar { c -> c.uppercase() } + " on, as you set them" }, "Gestures and settings" to "All of them") }

    /** Puts [key] on [target]: joins its folder, or makes one of the two apps. */
    fun group(key: String, target: String, name: String, fuse: String? = null, with: String? = null): HomeState {
        if (key == target || key.startsWith(FOLDER) || target.startsWith(GAP) || key.startsWith(GAP)) return this
        val f = folders[target]; if (f?.fuse != null) return this; if (f != null) return copy(folders = folders + (target to f.copy(apps = (f.apps + key).distinct()))).leave(key)
        val id = FOLDER + (1..9999).first { FOLDER + it !in folders }
        return copy(folders = folders + (id to Folder(name, listOf(target, key), fuse, with))).instead(target, id).leave(key)
    }
    /** Undoes a folder: its first app takes its place, and the others come after everything else. */
    fun unfold(id: String): HomeState { val f = folders[id] ?: return this; val here = f.apps.filter { it !in home }; val s = if (here.isEmpty()) leave(id) else instead(id, here[0]).let { n -> here.drop(1).fold(n) { a, k -> a.add(k) ?: a.copy(home = a.home + k) } }; return s.copy(folders = s.folders - id) }
    fun move(key: String, to: Int): HomeState { val l = (home - key).toMutableList(); l.add(to.coerceIn(0, l.size), key); return copy(home = l) }

    companion object {
        const val FOLDER = "folder:"
        /** A place on home that is kept for an app to come. */
        const val GAP = "gap:"
        val START = Look(121, 92, 88, 11, mapOf("palette" to 11, "layout" to 9, "font" to 9))
        /** The format on disk. Files from before 2 were written while a double tap did nothing unless someone chose something for it. Those from before 3 belong to someone who knows their way around, so the guide doesn't open by itself. */
        private const val SAVED = 3
        private val GRID = Regex("(?:[^:]*:)?\\d{1,2}x\\d{1,2}")
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }
        fun read(text: String): HomeState? = runCatching { json.decodeFromString<HomeState>(text).safe().let { s ->
            val a = if (s.version >= 2) s else s.copy(prefs = s.prefs.copy(gestures = s.prefs.gestures.let { g -> if (g["double"] == "none") g + ("double" to "lock") else g }))
            (if (s.version >= SAVED || !s.setupDone) a else a.copy(prefs = a.prefs.copy(met = a.prefs.met + "guide"))).copy(version = 1) } }.getOrNull()
        fun write(s: HomeState): String = json.encodeToString(s.copy(version = SAVED))
    }
    private fun safe() = copy(look = look.safe(), pieces = pieces.mapValues { it.value.safe() }, stretch = stretch.mapValues { it.value.safe() }, trims = trims.mapValues { it.value.safe() }, grids = grids.filterKeys { GRID.matches(it) }, saved = saved.map { it.safe() }, scenes = scenes.map { it.copy(look = it.look.safe()) })
}
@Serializable data class Style(val look: Look, val own: Map<String, Own>, val clockColor: Int?, val home: List<String>, val folders: Map<String, Folder>, val scenes: List<Scene> = emptyList(), val nudges: Map<String, Nudge> = emptyMap(), val pieces: Map<String, Piece> = emptyMap(), val prefs: Prefs? = null, val stretch: Map<String, Stretch> = emptyMap(), val trims: Map<String, Trim> = emptyMap(), val grids: Map<String, Map<String, Cell>> = emptyMap(), val board: List<BoardItem>? = null)

/** The looks to start from, chosen to sit far apart. */
object ReadyLooks {
    private fun l(d: Int, e: Int, s: Int, seed: Int, vararg p: Pair<String, Int>) = Look(d, e, s, seed, p.toMap())
    val ALL = listOf(
        l(122, 92, 88, 11, "palette" to 11, "layout" to 9, "font" to 9), l(24, 108, 96, 8, "palette" to 5, "layout" to 2, "font" to 5, "clock" to 1, "icon" to 3),
        l(70, 54, 18, 14, "palette" to 10, "layout" to 5, "font" to 7, "clock" to 3, "wall" to 4), l(52, 118, 4, 21, "palette" to 7, "layout" to 6, "font" to 3, "wall" to 9),
        l(4, 22, 66, 3, "palette" to 1, "layout" to 0, "font" to 0, "clock" to 0), l(96, 72, 104, 40, "palette" to 17, "layout" to 8, "font" to 8),
        l(80, 84, 58, 33, "palette" to 22, "layout" to 7, "font" to 4), l(14, 40, 14, 17, "palette" to 13, "layout" to 1, "font" to 1, "wall" to 1, "icon" to 0),
        l(121, 20, 122, 5, "palette" to 21, "layout" to 10, "font" to 10, "clock" to 5, "wall" to 0), l(40, 122, 116, 9, "palette" to 4, "layout" to 3, "font" to 12, "clock" to 6),
        l(46, 44, 112, 77, "palette" to 0, "layout" to 4, "font" to 7),
    )
    val DECK = ALL.take(8)
}

private val PLACES = listOf("cols", "rows", "dock", "date")
/** This look with the arrangement of [o]. */
internal fun Look.placed(o: Look) = PLACES.fold(pin("layout", Engine.derive(o).layout)) { k, p -> k.pin(p, o.pins[p]) }
/** This look without anything about where things are. */
private fun Look.loose() = PLACES.fold(pin("layout", null)) { k, p -> k.pin(p, null) }
internal fun Look.safe() = Look(d.coerceIn(0, 127), e.coerceIn(0, 127), s.coerceIn(0, 127), seed and 65535, pins.filter { (k, v) -> k in ShareCode.PINS && v in 0..63 })
