package com.urujlabs.unplain.core

import kotlinx.serialization.Serializable
import kotlin.math.*

/** Where something sits on the tidy grid: its column and row, and how many of each it takes. */
@Serializable data class Cell(val x: Int, val y: Int, val w: Int = 1, val h: Int = 1) {
    val right get() = x + w; val low get() = y + h
    fun hits(o: Cell) = x < o.right && o.x < right && y < o.low && o.y < low
    fun within(c: Int, r: Int) = x >= 0 && y >= 0 && w >= 1 && h >= 1 && right <= c && low <= r
}
/** How large a piece is in its own layout, in hundredths of what the look gives it. */
@Serializable data class Stretch(val w: Int = 100, val h: Int = 100, /** Whether its neighbours make room. Homes from before build 9 keep looking the way they were left. */ val push: Boolean = false) { val isPlain get() = w == 100 && h == 100; fun safe() = Stretch(w.coerceIn(LEAST, MOST), h.coerceIn(LEAST, MOST), push); companion object { const val LEAST = 35; const val MOST = 400 } }
/** What one piece of home has of its own: a font out of [Engine.FACES], a text size (32 is normal), a colour of the look, or nothing at all when it is [off]. Null follows the look. */
@Serializable data class Trim(val font: Int? = null, val text: Int? = null, val color: Int? = null, val off: Boolean = false) {
    val isPlain get() = this == PLAIN
    fun safe() = Trim(font?.takeIf { it in Engine.FACES.indices }, text?.coerceIn(TEXT), color?.takeIf { it in 0..5 }, off)
    companion object { private val PLAIN = Trim(); val TEXT = 16..64; /** The names under and beside all apps. */ const val NAMES = "names" }
}

/**
 * The tidy home: columns and rows, where everything has a spot and keeps it. Nothing here ever moves a piece that wasn't touched,
 * apart from those that stand right where another one was put.
 */
object Grid {
    const val LAYOUT = 11; const val CLOCK = "clock"; const val BOARD = "board:"
    val COLS = 3..10; val ROWS = 3..12
    /** The sizes to pick from, columns first. */
    val SIZES = listOf(4 to 6, 5 to 5, 5 to 7, 6 to 6, 6 to 8, 8 to 8, 10 to 10)
    fun board(id: Int) = "$BOARD$id"
    fun on(k: Look) = k.pins["layout"] == LAYOUT
    fun size(k: Look) = (k.pins["cols"] ?: 5).coerceIn(COLS) to (k.pins["rows"] ?: 7).coerceIn(ROWS)
    /** Something that wants a spot, and how big it would like to be. */
    class Thing(val key: String, val w: Int = 1, val h: Int = 1) { val app get() = key != CLOCK && !key.startsWith(BOARD) }
    fun isApp(key: String) = key != CLOCK && !key.startsWith(BOARD)

    private fun free(m: Map<String, Cell>, c: Cell, C: Int, R: Int) = c.within(C, R) && m.values.none { it.hits(c) }
    /** The free spot nearest to where [c] would like to be, smaller if it has to. */
    fun near(m: Map<String, Cell>, c: Cell, C: Int, R: Int): Cell? { var w = min(c.w, C); var h = min(c.h, R)
        while (true) { var best: Cell? = null; var bd = 1e9; for (y in 0..R - h) for (x in 0..C - w) { val n = Cell(x, y, w, h); val d = hypot((x - c.x).toDouble(), (y - c.y).toDouble()) + (if (y < c.y) .001 else 0.0) + x * 1e-6; if (d < bd && free(m, n, C, R)) { bd = d; best = n } }
            if (best != null) return best; if (h > 1) h-- else if (w > 1) w-- else return null } }
    /** The next free spot for an app: in the lowest row that has one, so it lands beside the others and not under the clock. */
    fun next(m: Map<String, Cell>, C: Int, R: Int): Cell? { for (y in R - 1 downTo 0) for (x in 0 until C) Cell(x, y).let { if (free(m, it, C, R)) return it }; return null }

    /** Everything in its place from nothing: the clock on top, widgets under it, and the apps together at the bottom, where a thumb is. */
    fun auto(things: List<Thing>, C: Int, R: Int): Map<String, Cell> { val m = LinkedHashMap<String, Cell>()
        things.filter { !it.app }.forEach { t -> top(m, t, C, R)?.let { m[t.key] = it } }; apps(m, things.filter { it.app }.map { it.key }, C, R); return m }
    private fun top(m: Map<String, Cell>, t: Thing, C: Int, R: Int): Cell? { var w = min(t.w, C); var h = min(t.h, R); while (true) { for (y in 0..R - h) for (x in 0..C - w) Cell(x, y, w, h).let { if (free(m, it, C, R)) return it }; if (h > 1) h-- else if (w > 1) w-- else return null } }
    private fun apps(m: MutableMap<String, Cell>, keys: List<String>, C: Int, R: Int) { val open = (0 until C * R).map { Cell(it % C, it / C) }.filter { free(m, it, C, R) }; var from = R; var n = 0; while (n < keys.size && from > 0) { from--; n += open.count { it.y == from } }; keys.zip(open.filter { it.y >= from }).forEach { (k, c) -> m[k] = c } }

    /** Gives a spot to everything that has none and forgets what is gone. Whatever has a spot keeps it. */
    fun seat(old: Map<String, Cell>, things: List<Thing>, C: Int, R: Int): Map<String, Cell> { val m = LinkedHashMap<String, Cell>(); val by = things.associateBy { it.key }
        old.forEach { (k, c) -> if (k in by && free(m, c, C, R)) m[k] = c }; val rest = things.filter { it.key !in m }; rest.filter { !it.app }.forEach { t -> top(m, t, C, R)?.let { m[t.key] = it } }
        if (m.keys.none { isApp(it) }) apps(m, rest.filter { it.app }.map { it.key }, C, R) else rest.filter { it.app }.forEach { t -> next(m, C, R)?.let { m[t.key] = it } }; return m }

    /** The same home on another grid. Things stay where they are on the screen; only the steps between them change. */
    fun scale(old: Map<String, Cell>, c0: Int, r0: Int, C: Int, R: Int): Map<String, Cell> { val m = LinkedHashMap<String, Cell>(); val kx = C / c0.toDouble(); val ky = R / r0.toDouble()
        for ((k, c) in old.entries.sortedBy { isApp(it.key) }.map { it.key to it.value }) { val w = if (isApp(k)) c.w.coerceAtMost(C) else max(1, (c.w * kx).roundToInt()); val h = if (isApp(k)) c.h.coerceAtMost(R) else max(1, (c.h * ky).roundToInt()); near(m, Cell((c.x * kx).roundToInt().coerceIn(0, C - min(w, C)), (c.y * ky).roundToInt().coerceIn(0, R - min(h, R)), w, h), C, R)?.let { m[k] = it } }; return m }

    /** Puts [key] at [to], also when that is a new size. An app of the same size there changes places with it; anything else in the way steps to the nearest free spot. Null when there isn't enough room. */
    fun put(m: Map<String, Cell>, key: String, to: Cell, C: Int, R: Int): Map<String, Cell>? { if (!to.within(C, R)) return null; val was = m[key]; val n = LinkedHashMap(m); n.remove(key); val inWay = n.filter { it.value.hits(to) }; inWay.keys.forEach { n.remove(it) }; n[key] = to
        for ((k, c) in inWay) { if (k.startsWith(HomeState.GAP)) continue; val back = if (inWay.size == 1 && was != null && was.w == c.w && was.h == c.h && free(n, was, C, R)) was else null; n[k] = back ?: near(n, c, C, R)?.takeIf { it.w == c.w && it.h == c.h } ?: return null }; return n }
    /** The largest size up to [w] by [h] that [key] can take from its corner. At the edge of home it grows the other way instead. */
    fun size(m: Map<String, Cell>, key: String, w: Int, h: Int, C: Int, R: Int): Map<String, Cell> { val c = m[key] ?: return m; val W = w.coerceIn(1, C); val H = h.coerceIn(1, R)
        return (1..W).flatMap { a -> (1..H).map { b -> Cell(min(c.x, C - a), min(c.y, R - b), a, b) } }.sortedBy { (W - it.w) + (H - it.h) }.firstNotNullOfOrNull { put(m, key, it, C, R) } ?: m }

    // ---- how it is drawn ----
    const val EDGE = 14.0
    fun box(c: Cell, W: Double, H: Double, top: Double, bot: Double, C: Int, R: Int): Box { val w = (W - 2 * EDGE) / C; val h = (H - top - bot) / R; return Box(EDGE + c.x * w, top + c.y * h, c.w * w, c.h * h) }
    /** The spot under a point, as if [w] by [h] were held by its corner there. */
    fun at(x: Double, y: Double, W: Double, H: Double, top: Double, bot: Double, C: Int, R: Int, w: Int = 1, h: Int = 1): Cell { val a = (W - 2 * EDGE) / C; val b = (H - top - bot) / R; return Cell(((x - EDGE) / a).roundToInt().coerceIn(0, max(0, C - w)), ((y - top) / b).roundToInt().coerceIn(0, max(0, R - h)), w, h) }
    /** Names need a little room. On a fine grid only the larger tiles have them. */
    fun named(W: Double, C: Int) = (W - 2 * EDGE) / C >= 46
    fun slot(q: Derived, c: Cell, W: Double, H: Double, top: Double, bot: Double, C: Int, R: Int): Slot { val b = box(c, W, H, top, bot, C, R); val ts = q.textSize
        if (c.w > 1 || c.h > 1) { val g = 4.0; return tile(q, b.x + g, b.y + g, b.w - 2 * g, b.h - 2 * g) }
        val low = q.dock && c.y == R - 1; val name = q.labels && !low && named(W, C); val rings = if (q.living > .05 && b.w >= 56) 5.0 else 0.0; val lab = if (name) 11.5 * ts * 1.3 + 5 + rings else 0.0; val s = max(18.0, min(min(b.w - 8 - rings * 2.4, b.h - lab - 6 - rings * 2), 62.0) * min(q.iconSize, 1.2)).coerceAtMost(max(18.0, min(b.w - 4, b.h - lab - 2))); val px = (b.w - s) / 2; val py = max(0.0, (b.h - s - lab) / 2)
        return Slot(b.x, b.y, b.w, b.h, Box(px, py, s, s), Box(px + s * .24, py + s * .24, s * .52, s * .52), if (name) Label(b.w / 2, py + s + 5 + rings, 11.5 * ts, 'm', b.w - 3) else null) }
    /** A tile of any size: the icon beside its name when it is wide, above it when it isn't, and alone when there is no room for more. */
    fun tile(q: Derived, x: Double, y: Double, w: Double, h: Double): Slot { val ts = q.textSize; val wide = w > h * 1.4; val m = min(w, h); val s = min(m * (if (wide) .5 else .42) * q.iconSize, if (wide) h * .7 else m * .62); val pad = min(16.0, (h - s) / 2 + 2); val name = q.labels && (if (wide) w - s - pad * 2 - 14 > 34 else h > 58 && w > 40); val f = if (wide) 15 * ts else min(15.0, 9 + m * .03) * ts
        return Slot(x, y, w, h, Box(0.0, 0.0, w, h), if (wide && name) Box(pad, h / 2 - s / 2, s, s) else Box(w / 2 - s / 2, h / 2 - s / 2 - (if (name) f * .7 else 0.0), s, s), if (!name) null else if (wide) Label(pad + s + 10, h / 2 - f * .6, f, 's', w - s - pad * 2 - 14, inside = true) else Label(w / 2, h / 2 + s / 2 - f * .7 + max(6.0, (h - s) * .08), f, 'm', w - 10, inside = true), tile = true) }
    /** What stands behind the lowest row when it is a dock. */
    private fun dock(q: Derived, W: Double, H: Double, top: Double, bot: Double, R: Int): List<Deco> { if (!q.dock) return emptyList(); val h = (H - top - bot) / R; val t = min(h - 4, 92.0); return listOf(Deco("dock", EDGE - 2, H - bot - h / 2 - t / 2, W - 2 * EDGE + 4, t)) }
    /** The whole home. [keys] are the apps that have a spot, in the order of the slots that come back. */
    fun arrange(q: Derived, m: Map<String, Cell>, keys: List<String>, W: Double, H: Double, top: Double, bot: Double, C: Int, R: Int): Arrangement { val c = m[CLOCK]?.let { box(it, W, H, top, bot, C, R) }
        return Arrangement(if (c == null) ClockSlot(W / 2, top, 1.0, 1.0, 'm', off = true) else ClockSlot(c.x + 6, c.y + 6, c.w - 12, c.h - 12, 'm', fill = true), emptyList(), keys.map { slot(q, m.getValue(it), W, H, top, bot, C, R) }, dock(q, W, H, top, bot, R), boxes = m.filterKeys { it.startsWith(BOARD) }.mapValues { box(it.value, W, H, top, bot, C, R).let { b -> Box(b.x + 4, b.y + 4, b.w - 8, b.h - 8) } }) }
}
