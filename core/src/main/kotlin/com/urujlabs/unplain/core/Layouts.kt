package com.urujlabs.unplain.core

import com.urujlabs.unplain.core.Engine.clamp
import com.urujlabs.unplain.core.Engine.jsRound
import com.urujlabs.unplain.core.Engine.lerp
import kotlin.math.*

/** A box in dp. */
data class Box(val x: Double, val y: Double, val w: Double, val h: Double)
/** align: 's' start, 'm' middle, 'e' end. size in dp, w = the widest it may get. */
data class Label(val x: Double, val y: Double, val size: Double, val align: Char, val w: Double = 0.0, val big: Boolean = false, val inside: Boolean = false)
/** One app on the home screen. Every slot has the same parts, so any layout can fly into any other. Parts are relative to the slot. */
data class Slot(
    val x: Double, val y: Double, val w: Double, val h: Double, val plate: Box?, val glyph: Box?, val name: Label?, val meta: Label? = null,
    val band: Boolean = false, val tile: Boolean = false, val hex: Boolean = false, /** How much of its news it shows, see [Grow]. */ val grow: Int = Grow.NONE,
)
data class ClockSlot(val x: Double, val y: Double, val w: Double, val h: Double, val align: Char, val fill: Boolean = false, val mid: Boolean = false, val panel: Box? = null, val off: Boolean = false)
data class WidgetSlot(val type: String, val x: Double, val y: Double, val w: Double, val h: Double, val kind: String = "", val align: Char = 's', val panel: Boolean = false, val panelText: Boolean = false)
data class Deco(val type: String, val x: Double, val y: Double, val w: Double = 0.0, val h: Double = 0.0, val r: Double = 0.0, val faint: Boolean = false)
/** [boxes] is where widgets go that something else draws, by their names. */
class Arrangement(val clock: ClockSlot, val widgets: List<WidgetSlot>, val apps: List<Slot>, val deco: List<Deco> = emptyList(), val boxes: Map<String, Box> = emptyMap(), /** Whether something grew so large that others had no room left to step aside. */ val crowded: Boolean = false)

/** Where everything goes. A port of mockup/layouts.js, compared with it by golden tests. */
object Layouts {
    private class L(val q: Derived, val W: Double, val H: Double, val n: Int, val top: Double, val bot: Double) {
        val d get() = q.d; val e get() = q.e; val s get() = q.s; val IS get() = q.iconSize; val ts get() = q.textSize
        fun rand(a: Int, b: Int) = q.rand(a, b)
    }

    fun arrange(q: Derived, W: Double, H: Double, n: Int, top: Double, bot: Double): Arrangement = L(q, W, H, n, top, bot).run {
        if (q.layout == Grid.LAYOUT) { val m = Grid.auto(listOf(Grid.Thing(Grid.CLOCK, q.cols, max(1, q.rows / 4))) + List(n) { Grid.Thing("$it") }, q.cols, q.rows); return Grid.arrange(q, m, List(n) { "$it" }.filter { it in m }, W, H, top, bot, q.cols, q.rows) }
        when (q.layout) { 0 -> whisper(); 1 -> horizon(); 2 -> poster(); 3 -> strata(); 4 -> rail(); 5 -> orbit(); 6 -> pebbles(); 7 -> bento(); 8 -> hive(); 9 -> cockpit(); else -> terminal() }
    }
    /** The same on screens wider than a phone (unfolded, tablets): the look keeps a phone's proportions, in the middle. */
    fun arrangeWide(q: Derived, W: Double, H: Double, n: Int, top: Double, bot: Double): Arrangement {
        val w = max(320.0, H * .7); if (W <= w) return arrange(q, W, H, n, top, bot)
        val dx = (W - w) / 2; val a = arrange(q, w, H, n, top, bot)
        return Arrangement(a.clock.copy(x = a.clock.x + dx, panel = a.clock.panel?.let { it.copy(x = it.x + dx) }), a.widgets.map { it.copy(x = it.x + dx) }, a.apps.map { it.copy(x = it.x + dx) }, a.deco.map { it.copy(x = it.x + dx) })
    }
    /** Puts moved and resized pieces the way the person left them, and keeps every one of them on the screen. [keys] are the apps in slot order. */
    fun moved(a: Arrangement, layout: Int, keys: List<String>, n: Map<String, Nudge>, W: Double, H: Double, z: Map<String, Stretch> = emptyMap(), q: Derived? = null, top: Double = 24.0, bot: Double = 60.0, sizes: Map<String, Double> = emptyMap()): Arrangement {
        if (n.isEmpty() && z.isEmpty() && sizes.isEmpty()) return a
        fun by(id: String, x: Double, y: Double, w: Double, h: Double): Pair<Double, Double>? { val k = n["$layout/$id"] ?: return null; val seen = 40.0
            return (x + k.x * W / 1000).coerceIn(min(x, seen - w), max(x, W - seen)) - x to (y + k.y * H / 1000).coerceIn(min(y, seen - h), max(y, H - seen)) - y }
        fun big(id: String) = z["$layout/$id"]?.safe()?.takeIf { !it.isPlain }?.let { it.w / 100.0 to it.h / 100.0 }
        var c = a.clock; var low = 0.0; big("clock")?.let { (kx, ky) -> val p = c.panel; c = if (p == null) c.copy(w = c.w * kx, h = c.h * ky, x = if (c.align == 'm') c.x + c.w * (1 - kx) / 2 else if (c.align == 'e') c.x + c.w * (1 - kx) else c.x) else c.copy(panel = p.copy(w = p.w * kx, h = p.h * ky), w = p.w * kx - (p.w - c.w), h = max(20.0, p.h * ky - (p.h - c.h))).also { low = p.h * (ky - 1) } }
        val cm = by("clock", c.x, c.y, c.w, c.h)
        return Arrangement(if (cm == null) c else c.copy(x = c.x + cm.first, y = c.y + cm.second, panel = c.panel?.let { it.copy(x = it.x + cm.first, y = it.y + cm.second) }),
            a.widgets.map { w0 -> val id = w0.type + w0.kind; val w = (if (w0.panelText) w0.copy(y = w0.y + low) else w0).let { v -> big(id)?.let { (kx, ky) -> v.copy(w = v.w * kx, h = v.h * ky, x = if (v.align == 'e') v.x + v.w * (1 - kx) else if (v.align == 'm') v.x + v.w * (1 - kx) / 2 else v.x) } ?: v }; by(id, w.x, w.y, w.w, w.h)?.let { w.copy(x = w.x + it.first, y = w.y + it.second) } ?: w },
            a.apps.mapIndexed { i, s0 -> val k = keys.getOrNull(i) ?: return@mapIndexed s0; val s = big(k)?.let { (kx, ky) -> resized(s0, kx, ky, q, z["$layout/$k"]?.push == true) } ?: s0; by(k, s.x, s.y, s.w, s.h)?.let { s.copy(x = s.x + it.first, y = s.y + it.second) } ?: s }, a.deco, a.boxes).let { r -> val out = if (q == null) emptySet() else z.filter { (k, v) -> v.push && !v.isPlain && k.startsWith("$layout/") }.keys.map { it.substringAfter('/') }.toSet() + sizes.keys; if (out.isEmpty()) r else aside(moved(a, layout, keys, n, W, H, z - out.map { "$layout/$it" }.toSet(), q), r, keys, out, q!!, W, H, top, bot, sizes) }
    }
    /**
     * Makes room for pieces that were made larger. What is under them gives up that part of itself, as long as enough is left of it;
     * anything else slides away. [was] is the same home before those pieces grew: what overlapped there, on purpose, still may.
     */
    fun aside(was: Arrangement, now: Arrangement, keys: List<String>, grown: Set<String>, q: Derived, W: Double, H: Double, top: Double, bot: Double, sizes: Map<String, Double> = emptyMap()): Arrangement {
        class P(val id: String, val a: Box, var b: Box, val still: Boolean, val cuts: Boolean, val hex: Boolean = false) { val big = id in grown; val from = b }
        fun of(s: Slot) = s.plate?.let { Box(s.x + it.x, s.y + it.y, it.w, it.h) } ?: Box(s.x, s.y, s.w, s.h)
        fun of(w: WidgetSlot) = Box(w.x, w.y, w.w, w.h)
        fun of(c: ClockSlot) = c.panel ?: Box(c.x, c.y, c.w, c.h)
        val all = now.apps.mapIndexed { i, s -> P(keys.getOrElse(i) { "?$i" }, of(was.apps[i]), of(s).let { b -> sizes[keys.getOrNull(i)]?.let { k -> Box(b.x - b.w * (k - 1) / 2, b.y - b.h * (k - 1) / 2, b.w * k, b.h * k) } ?: b }, s.band || s.plate == null, s.tile, s.hex) } + now.widgets.mapIndexed { i, w -> P(w.type + w.kind, of(was.widgets[i]), of(w), w.panelText || w.type == "prompt", true) } + (if (now.clock.off) emptyList() else listOf(P("clock", of(was.clock), of(now.clock), false, false)))
        val inPanel = now.clock.panel != null
        // two that both grew don't lie on each other either: the later one steps aside. And whatever grew stays on the screen
        fun onto(b: Box, x: Double, y: Double) = Box(x.coerceIn(4.0, max(4.0, W - 4 - b.w)), y.coerceIn(min(top, b.y), max(min(top, b.y), H - bot - b.h)), b.w, b.h)
        val grew = all.filter { it.big && !it.still }; for (o in grew) if (o.cuts || o.id.contains('/')) o.b = onto(o.b, o.b.x, o.b.y)
        for (n in 0 until 6) for ((i, o) in grew.withIndex()) for (f in grew.take(i)) { val dx = min(o.b.x + o.b.w, f.b.x + f.b.w) - max(o.b.x, f.b.x); val dy = min(o.b.y + o.b.h, f.b.y + f.b.h) - max(o.b.y, f.b.y); val ok = max(0.0, min(min(o.a.x + o.a.w, f.a.x + f.a.w) - max(o.a.x, f.a.x), min(o.a.y + o.a.h, f.a.y + f.a.h) - max(o.a.y, f.a.y))) + .5; if (min(dx, dy) <= ok) continue
            val g = 4.0; o.b = listOf(onto(o.b, f.b.x + f.b.w + g, o.b.y), onto(o.b, f.b.x - o.b.w - g, o.b.y), onto(o.b, o.b.x, f.b.y + f.b.h + g), onto(o.b, o.b.x, f.b.y - o.b.h - g)).filter { b -> min(min(b.x + b.w, f.b.x + f.b.w) - max(b.x, f.b.x), min(b.y + b.h, f.b.y + f.b.h) - max(b.y, f.b.y)) <= .5 }.minByOrNull { abs(it.x - o.b.x) + abs(it.y - o.b.y) } ?: o.b }
        fun deep(a: Box, b: Box) = min(min(a.x + a.w, b.x + b.w) - max(a.x, b.x), min(a.y + a.h, b.y + b.h) - max(a.y, b.y))
        fun may(o: P, f: P) = max(0.0, deep(o.a, f.a)) + .5
        // sixfold shapes reach into each other above and below. Side by side they don't, so there they get no such leave
        fun mayX(o: P, f: P) = if (o.hex && f.hex && min(o.a.x + o.a.w, f.a.x + f.a.w) - max(o.a.x, f.a.x) > min(o.a.y + o.a.h, f.a.y + f.a.h) - max(o.a.y, f.a.y)) .5 else may(o, f)
        fun mayY(o: P, f: P) = if (o.hex && f.hex && min(o.a.x + o.a.w, f.a.x + f.a.w) - max(o.a.x, f.a.x) <= min(o.a.y + o.a.h, f.a.y + f.a.h) - max(o.a.y, f.a.y)) .5 else may(o, f)
        fun skip(o: P, f: P) = o === f || (inPanel && ((o.id == "clock" && f.still) || (f.id == "clock" && o.still)))
        for (o in all) if (!o.big && !o.still && o.cuts) for (f in all) if (f.big && !skip(o, f) && deep(o.b, f.b) > may(o, f)) { val g = 4.0; val b = o.b; val r = f.b
            val left = listOf(Box(r.x + r.w + g, b.y, b.x + b.w - r.x - r.w - g, b.h), Box(b.x, b.y, r.x - g - b.x, b.h), Box(b.x, r.y + r.h + g, b.w, b.y + b.h - r.y - r.h - g), Box(b.x, b.y, b.w, r.y - g - b.y)).filter { it.w >= 40 && it.h >= min(40.0, b.h) && it.w * it.h > b.w * b.h * .4 }.maxByOrNull { it.w * it.h }; if (left != null) o.b = left }
        for (round in 0 until 4) { var calm = true; for (n in 0 until 60) { calm = true
            for (o in all) if (!o.big && !o.still) for (f in all) { if (skip(o, f)) continue; val r = f.b; val b = o.b; if (min(b.x + b.w, r.x + r.w) - max(b.x, r.x) <= mayX(o, f) || min(b.y + b.h, r.y + r.h) - max(b.y, r.y) <= mayY(o, f)) continue; calm = false; val share = if (f.big || f.still) 1.0 else .5
                val dx = min(b.x + b.w, r.x + r.w) - max(b.x, r.x); val dy = min(b.y + b.h, r.y + r.h) - max(b.y, r.y); val sx = if (b.x + b.w / 2 >= r.x + r.w / 2) 1 else -1; val sy = if (b.y + b.h / 2 >= r.y + r.h / 2) 1 else -1
                fun to(ax: Double, ay: Double) = Box((b.x + ax).coerceIn(4.0, max(4.0, W - 4 - b.w)), (b.y + ay).coerceIn(top, max(top, H - bot - b.h)), b.w, b.h)
                val ex = min(mayX(o, f) - .5, dx - .1); val ey = min(mayY(o, f) - .5, dy - .1); val a1 = to(sx * (dx - ex + 2) * share, 0.0); val a2 = to(0.0, sy * (dy - ey + 2) * share); val m1 = abs(a1.x - b.x); val m2 = abs(a2.y - b.y); val go1 = m1 >= (dx - ex) * share - .5; val go2 = m2 >= (dy - ey) * share - .5
                o.b = if (go1 && (!go2 || dx <= dy)) a1 else if (go2) a2 else if (n % 2 == 0) to(-sx * (b.w + r.w - dx + 2), 0.0) else to(0.0, -sy * (b.h + r.h - dy + 2)) }
            if (calm) break }
            if (calm) break
            // not enough room for everyone: the ones in the way get a little smaller, and try again
            for (o in all) if (!o.big && !o.still && !o.cuts && o.id != "clock" && all.any { f -> !skip(o, f) && deep(o.b, f.b) - may(o, f) > 0 }) o.b = o.b.let { Box(it.x + it.w * .1, it.y + it.h * .1, it.w * .8, it.h * .8) } }
        val by = all.associateBy { it.id }; fun moved(p: P?) = p != null && p.b != p.from
        return Arrangement(by["clock"].let { p -> if (!moved(p)) now.clock else { val x = p!!.b.x - p.from.x; val y = p.b.y - p.from.y; now.clock.copy(x = now.clock.x + x, y = now.clock.y + y, panel = now.clock.panel?.let { it.copy(x = it.x + x, y = it.y + y) }) } },
            now.widgets.map { w -> val p = by[w.type + w.kind]; if (!moved(p)) (if (w.panelText && moved(by["clock"])) by["clock"]!!.let { c -> w.copy(x = w.x + c.b.x - c.from.x, y = w.y + c.b.y - c.from.y) } else w) else w.copy(x = p!!.b.x, y = p.b.y, w = p.b.w, h = p.b.h) },
            now.apps.mapIndexed { i, s -> val p = by[keys.getOrElse(i) { "?$i" }]; if (!moved(p)) s else if (!p!!.cuts && p.b.w != p.from.w) smaller(s, p.b.w / p.from.w).let { v -> val b = of(v); v.copy(x = v.x + p.b.x - b.x, y = v.y + p.b.y - b.y) } else if (p.b.w != p.from.w || p.b.h != p.from.h) Grid.tile(q, p.b.x, p.b.y, p.b.w, p.b.h) else s.copy(x = s.x + p.b.x - p.from.x, y = s.y + p.b.y - p.from.y) }, now.deco, now.boxes, all.any { o -> all.any { f -> !(o.still && f.still) && !skip(o, f) && deep(o.b, f.b) - may(o, f) > 2 } })
    }
    private fun smaller(s: Slot, k: Double): Slot { fun b(x: Box?) = x?.let { Box(it.x * k, it.y * k, it.w * k, it.h * k) }
        return s.copy(w = s.w * k, h = s.h * k, plate = b(s.plate), glyph = b(s.glyph), name = s.name?.let { it.copy(x = it.x * k, y = it.y * k, size = max(it.size * k, 9.0), w = it.w * k) }) }
    /** An app's box in another size. A tile rearranges what is in it; anything else keeps its proportions. */
    private fun resized(s: Slot, kx: Double, ky: Double, q: Derived?, free: Boolean): Slot { if (s.tile && q != null) return Grid.tile(q, s.x, s.y, s.w * kx, s.h * ky); if (!s.hex) return if (q != null && free) Grow.freed(s, kx, ky, q) else s; val k = min(kx, ky); val w = s.w * kx; val h = s.h * ky
        return s.copy(w = w, h = h, plate = Box(0.0, 0.0, w, h), glyph = s.glyph?.let { g -> val z = g.w * k; Box(w / 2 - z / 2, h / 2 - z / 2 - (if (s.name != null) 6 * k else 0.0), z, z) }, name = s.name?.copy(x = w / 2, y = h * .64, w = w * .9, size = s.name.size * min(k, 1.5).coerceAtLeast(.8))) }
    /** How many apps this look can show at once. */
    fun capacity(q: Derived, W: Double, H: Double, top: Double, bot: Double) = arrange(q, W, H, 60, top, bot).apps.size

    private fun icon(x: Double, y: Double, s: Double, name: Double) =
        Slot(x - s / 2, y - s / 2, s, s, Box(0.0, 0.0, s, s), Box(s * .24, s * .24, s * .52, s * .52), if (name > 0) Label(s / 2, s + 5, name, 'm', s + 26) else null)

    private fun L.whisper(): Arrangement {
        val n = min(n, jsRound(lerp(4.0, 7.0, clamp(d * 4))).toInt()); val f = lerp(27.0, 36.0, e) * ts; val rh = f * 1.62; val m = 30.0; val right = rand(11, 0) > .62
        val y0 = H - bot - n * rh - 14; val a = if (right) 'e' else 's'
        return Arrangement(ClockSlot(m, top + H * .05, W - 2 * m, H * .12, a), listOf(WidgetSlot("date", m, top + H * .05 + H * .125 * max(1.0, q.clockSize) + 6, W - 2 * m, 20.0, align = a)),
            List(n) { i -> Slot(m, y0 + i * rh, W - 2 * m, rh, null, null, Label(if (right) W - 2 * m else 0.0, rh / 2 - f * .6, f, a, W - 2 * m, big = true)) })
    }

    private fun L.horizon(): Arrangement {
        val n = min(n, 5); val s = lerp(50.0, 60.0, e) * IS; val r = W * .98; val cx = W / 2; val cy = H - bot - 74 + r
        return Arrangement(ClockSlot(40.0, top + H * .09, W - 80, H * .15, 'm'), listOf(WidgetSlot("date", 40.0, top + H * .09 + H * .155 * max(1.0, q.clockSize) + 4, W - 80, 20.0, align = 'm')),
            List(n) { i -> val a = (i - (n - 1) / 2.0) * .19; icon(cx + sin(a) * r, cy - cos(a) * r, s, if (q.labels) 12 * ts else 0.0) }, listOf(Deco("arc", cx, cy, r = r)))
    }

    private fun L.poster(): Arrangement {
        val n = min(n, 5); val s = lerp(50.0, 58.0, e) * IS; val y = H - bot - s / 2 - (if (q.labels) 26 else 12); val m = 26.0; val g = if (n > 1) (W - 2 * m - s) / (n - 1) else 0.0
        return Arrangement(ClockSlot(14.0, top - 6, W - 28, y - s / 2 - top - 50, 's', fill = true),
            listOf(WidgetSlot("date", m, y - s / 2 - 40, W * .55, 20.0), WidgetSlot("battery", W - m - 90, y - s / 2 - 40, 90.0, 20.0, "num", 'e')),
            List(n) { i -> icon(m + s / 2 + i * g, y, s, if (q.labels) 11.5 * ts else 0.0) })
    }

    private fun L.strata(): Arrangement {
        val n = min(n, 6); val flip = rand(11, 1) > .5; val w = List(n) { i -> 1 + (if (flip) n - 1 - i else i) * .16 }; val ch = max(H * .33, top + 132); val under = max(bot * .9, bot - 14); val k = (H - ch - under) / max(1.0, w.sum())
        var y = ch
        val apps = w.mapIndexed { i, v ->
            val last = if (i == n - 1) under else 0.0; val h = v * k + last; val f = min((h - last) * .62, 62.0) * ts; val yy = y; y += h
            Slot(0.0, yy, W, h + 1, Box(0.0, 0.0, W, h + 1), Box(W - 24 - f * .8, (h - last - f * .8) / 2, f * .8, f * .8), Label(22.0, (h - last) / 2 - f * .6, f, 's', W - 90, big = true), band = true)
        }
        return Arrangement(ClockSlot(20.0, top, W - 40, ch - top - 34, 's', fill = true),
            listOf(WidgetSlot("date", 22.0, ch - 29, W * .6, 20.0), WidgetSlot("battery", W - 112, ch - 29, 90.0, 20.0, "num", 'e')), apps)
    }

    private fun L.rail(): Arrangement {
        val n = min(n, jsRound(lerp(6.0, 9.0, d)).toInt()); val s = lerp(44.0, 54.0, 1 - d) * IS; val left = rand(11, 2) > .7; val x = if (left) 22 + s / 2 else W - 22 - s / 2
        val g = min(s + 22, (H - top - bot - 20) / max(1, n)); val y0 = H - bot - 16 - (n - 1) * g - s / 2; val cx = if (left) s + 46 else 26.0; val cw = W - s - 72
        val ws = ArrayList<WidgetSlot>(); var y = H - bot - 14
        fun put(t: String, h: Double, k: String) { y -= h; ws.add(0, WidgetSlot(t, cx, y, cw, h, k)); y -= 18 }
        if (d > .5) put("storage", 40.0, "bar"); if (d > .3) put("battery", 40.0, "bar"); if (d > .2) put("event", 54.0, "")
        return Arrangement(ClockSlot(cx - 4, top + 4, cw, H * .40, 's', fill = true), listOf(WidgetSlot("date", cx, top + H * .40 + 18, cw, 20.0)) + ws,
            List(n) { i -> icon(x, y0 + i * g, s, 0.0) }, listOf(Deco("line", if (left) s + 32 else W - s - 34, top + 10, h = H - top - bot - 24)))
    }

    private fun L.orbit(): Arrangement {
        val cx = W / 2; val cy = top + (H - top - bot) * .43; val r = min(W * .39, (H - top - bot) * .26); val s = lerp(58.0, 48.0, d) * IS; val k = min(n, 8); val phase = rand(11, 3) * PI / 4; val out = ArrayList<Slot>()
        for (i in 0 until k) { val a = i.toDouble() / k * PI * 2 - PI / 2 + phase; out += icon(cx + cos(a) * r, cy + sin(a) * r, s, 0.0) }
        val m = min(n - k, 5); val y = H - bot - s / 2 - 12; if (m > 1) for (i in 0 until m) out += icon(34 + s / 2 + i * (W - 68 - s) / (m - 1), y, s * .92, 0.0)
        val low = cy + r + s / 2; val wy = low + (y - s / 2 - low) / 2 - 24; val ws = ArrayList<WidgetSlot>()
        ws += if (q.clock == 3) WidgetSlot("date", 30.0, top + 2, W - 60, 18.0, align = 'm') else WidgetSlot("date", cx - r * .6, cy + r * .44, r * 1.2, 18.0, align = 'm')
        if (d > .4 && y - s / 2 - low > 62) { ws += WidgetSlot("event", 30.0, wy, W / 2 - 36, 48.0); ws += WidgetSlot("steps", W / 2 + 12, wy + 4, W / 2 - 42, 40.0, "bar") }
        val dc = arrayListOf(Deco("orbit", cx, cy, r = r), Deco("orbit", cx, cy, r = r * .66, faint = true)); if (d > .3) dc += Deco("orbit", cx, cy, r = r * 1.32, faint = true)
        return Arrangement(ClockSlot(cx - r * .62, cy - r * .62, r * 1.24, r * 1.24, 'm', mid = true), ws, out, dc)
    }

    private fun L.pebbles(): Arrangement {
        val n = min(n, jsRound(lerp(8.0, 14.0, d)).toInt()); val top0 = top + H * .24; val x0 = 14.0; val x1 = W - 14; val y1 = H - bot - 8
        val w = DoubleArray(n) { .84.pow(it) + .3 }; val sum = w.sumOf { it * it }; var k = if (n > 0) sqrt((x1 - x0) * (y1 - top0) * .66 / (PI * sum)) else 0.0
        val my = (top0 + y1) / 2; var out = ArrayList<DoubleArray>()
        for (t in 0 until 40) { // biggest first, each as close to the middle as it fits
            out = ArrayList(); var ok = true
            for (i in 0 until n) {
                val r = w[i] * k; var best: DoubleArray? = null; var bd = 1e9; val a0 = rand(12, i) * 6.28
                for (z in 0 until 900) {
                    val a = a0 + z * 2.39996; val dd = sqrt(z.toDouble()) * 11.5; val x = W / 2 + cos(a) * dd * .8; val y = my + sin(a) * dd * 1.15
                    if (x - r < x0 || x + r > x1 || y - r < top0 || y + r > y1) continue
                    if (out.all { hypot(it[0] - x, it[1] - y) >= it[2] + r + 5 }) { val v = hypot(x - W / 2, y - my); if (v < bd) { bd = v; best = doubleArrayOf(x, y, r); if (z > 200) break } }
                }
                if (best != null) out.add(best) else { ok = false; break }
            }
            if (ok) break
            k *= .965
        }
        return Arrangement(ClockSlot(24.0, top + 4, W - 48, H * .17, 'm'), listOf(WidgetSlot("date", 24.0, top0 - 30, W - 48, 20.0, align = 'm')), out.map { o -> // corners stick out of the circle they were packed as
            val s = o[2] * 2 * (1 - .24 * (1 - clamp(q.shape.r * 2))); val nm = q.labels && s > 74; val g = if (nm) Box(s * .31, s * .2, s * .38, s * .38) else Box(s * .28, s * .28, s * .44, s * .44)
            icon(o[0], o[1], s, 0.0).copy(glyph = g, name = if (nm) Label(s / 2, s * .64, clamp(s * .13, 11.0, 17.0), 'm', s * .8, inside = true) else null)
        })
    }

    private val BENTO = arrayOf(
        arrayOf("cccc", "cccc", "01ww", "23ww", "44ee", "56bb", "789s"),
        arrayOf("ccww", "ccww", "0123", "ee44", "ee56", "7bbs", "89ts"),
        arrayOf("0ccc", "1ccc", "22ww", "34ww", "eeb5", "ee67", "89ss"),
        arrayOf("wwcc", "wwcc", "0ee1", "2ee3", "44bb", "5678", "ss9t"),
    )
    private val KIND = mapOf('w' to ("weather" to ""), 'e' to ("event" to ""), 'b' to ("battery" to "bar"), 's' to ("storage" to "ring"), 't' to ("steps" to "ring"))

    private fun L.bento(): Arrangement {
        val t = BENTO[floor(rand(11, 4) * BENTO.size).toInt() % BENTO.size]; val m = 16.0; val g = lerp(12.0, 7.0, d); val hh = H - top - bot - 8; val cw = (W - 2 * m - 3 * g) / 4; val ch = min((hh - 6 * g) / 7, cw * 1.28); val y0 = top + (hh - 7 * ch - 6 * g) * .4
        val b = sortedMapOf<Char, IntArray>()
        t.forEachIndexed { j, row -> row.forEachIndexed { i, c -> val z = b.getOrPut(c) { intArrayOf(i, j, i, j) }; z[2] = max(z[2], i); z[3] = max(z[3], j) } }
        fun box(z: IntArray) = Box(m + z[0] * (cw + g), y0 + z[1] * (ch + g), (z[2] - z[0] + 1) * (cw + g) - g, (z[3] - z[1] + 1) * (ch + g) - g)
        val ws = ArrayList<WidgetSlot>(); val apps = ArrayList<Slot>(); var C = Box(0.0, 0.0, 0.0, 0.0)
        for ((c, z) in b) {
            val o = box(z); val k = KIND[c]
            if (c == 'c') C = o else if (k != null) ws += WidgetSlot(k.first, o.x, o.y, o.w, o.h, k.second, panel = true) else {
                val wide = o.w > o.h * 1.4; val s = min(o.w, o.h) * .42 * IS; val tight = wide && o.w < cw * 1.5 // squeezed by widgets on home
                apps += Slot(o.x, o.y, o.w, o.h, Box(0.0, 0.0, o.w, o.h), if (tight) Box(o.w / 2 - s / 2, o.h / 2 - s / 2, s, s) else if (wide) Box(16.0, o.h / 2 - s / 2, s, s) else Box(o.w / 2 - s / 2, o.h / 2 - s / 2 - (if (q.labels) 7 else 0), s, s),
                    if (!q.labels || tight) null else if (wide) Label(26 + s, o.h / 2 - 10, 15 * ts, 's', o.w - s - 30, inside = true) else Label(o.w / 2, o.h - 21, 11 * ts, 'm', o.w, inside = true), tile = true)
            }
        }
        val p = 14.0
        return Arrangement(ClockSlot(C.x + p, C.y + p, C.w - 2 * p, C.h - 2 * p - 20, 's', fill = true, panel = C), listOf(WidgetSlot("date", C.x + p + 2, C.y + C.h - 30, C.w - 2 * p, 18.0, panelText = true)) + ws, apps.take(n))
    }

    private fun L.hive(): Arrangement {
        val across = if (d > .8) 5 else 4; val hw = (W - 20) / across; val hh = hw * 1.1547; val pitch = hh * .75; val top0 = top + H * .23; val rows = min(if (across == 5) 6 else 5, floor((H - bot - top0 - hh * .25) / pitch).toInt())
        val y0 = top0 + (H - bot - top0 - (rows - 1) * pitch - hh) / 2; val apps = ArrayList<Slot>()
        for (j in 0 until rows) {
            val c = across - j % 2; val left = min(c, n - apps.size); val pad = (c - left) * hw / 2
            for (i in 0 until left) {
                val w = hw * .93; val h = hh * .93; val x = 10 + pad + (if (j % 2 == 1) hw / 2 else 0.0) + i * hw + (hw - w) / 2; val y = y0 + j * pitch + (hh - h) / 2; val s = w * .4 * IS
                apps += Slot(x, y, w, h, Box(0.0, 0.0, w, h), Box(w / 2 - s / 2, h / 2 - s / 2 - (if (q.labels) 6 else 0), s, s), if (q.labels) Label(w / 2, h * .64, 10.5 * ts, 'm', w * .9, inside = true) else null, hex = true)
            }
        }
        return Arrangement(ClockSlot(26.0, top + 2, W - 52, H * .145, 's'), listOf(WidgetSlot("date", 28.0, top0 - 32, W * .5, 18.0), WidgetSlot("battery", W - 128, top0 - 32, 100.0, 18.0, "num", 'e')), apps)
    }

    private fun L.cockpit(): Arrangement {
        val m = 16.0; val w = W - 2 * m; val cols = if (d > .85) 5 else 4; val pw = w / cols; val bar = 38.0; val y9 = H - bot - bar - 4; val y0 = top; val sh = 42.0; val y1 = y0 + sh + 12
        val rows = min(min(cols, 5), ceil(n / cols.toDouble()).toInt()).coerceAtLeast(1); val lab = if (q.labels) 24.0 else 15.0; val room = y9 - 10 - y1 - 16; val s0 = min(pw - 14, 60.0); val sq = clamp(room - rows * (s0 + lab), 110.0, w * .47); val rh = min((room - sq) / rows, s0 + lab + 24)
        val s = min(s0, rh - lab) * IS; val gy = y9 - 10 - rows * rh; val rx = m + sq + 12; val rw = w - sq - 12; val swap = rand(11, 5) > .55; val lx = if (swap) m + rw + 12 else m; val rx2 = if (swap) m else rx; val ch = sq * .5
        val ws = arrayListOf<WidgetSlot>(); listOf("net", "mem", "temp", "screen").forEachIndexed { i, t -> ws += WidgetSlot(t, m + i * w / 4, y0, w / 4 - 8, sh, "stat") }
        ws += WidgetSlot("radar", lx, y1, sq, sq); ws += WidgetSlot("date", rx2, y1 + ch - 10, rw, 16.0); ws += WidgetSlot("graph", rx2, y1 + ch + 14, rw, sq - ch - 14); ws += WidgetSlot("prompt", m, y9, w, bar)
        return Arrangement(ClockSlot(rx2, y1 + 2, rw, ch - 18, 's', fill = true), ws,
            List(min(n, rows * cols)) { i -> icon(m + pw * (i % cols + .5), gy + (i / cols) * rh + s / 2 + 4, s, if (q.labels) 10 * ts else 0.0) },
            listOf(Deco("ticks", m, y0 + sh + 3, w), Deco("corners", 6.0, top - 8, W - 12, H - top - bot + 12)))
    }

    private fun L.terminal(): Arrangement {
        val m = 20.0; val w = W - 2 * m; val bar = 34.0; val y9 = H - bot - bar; val ch = H * .115; val y1 = top + ch + 12; val sh = 74.0; val y2 = y1 + 20 + sh + 12; val f = 14.5 * ts
        val n = min(n, floor((y9 - y2 - 6) / (f * 1.85)).toInt()); val rh = min((y9 - y2 - 6) / max(1, n), f * 2.4)
        return Arrangement(ClockSlot(m, top, w, ch, 's'), listOf(WidgetSlot("date", m, y1 - 4, w, 18.0), WidgetSlot("text", m, y1 + 20, w, sh), WidgetSlot("prompt", m, y9, w, bar)),
            List(n) { i -> Slot(m, y2 + i * rh, w, rh, null, Box(0.0, rh / 2 - f * .58, f * 1.16, f * 1.16), Label(f * 1.9, rh / 2 - f * .62, f, 's', w * .5), Label(w, rh / 2 - f * .55, f * .84, 'e', w * .45)) })
    }
}
