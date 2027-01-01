package com.urujlabs.unplain.core

import com.urujlabs.unplain.core.Engine.clamp
import com.urujlabs.unplain.core.Engine.lerp
import kotlin.math.*

/**
 * One row of the list of all apps. [apps] are places in the list with where each is drawn, measured from the row's own corner.
 * [tall] is how far the drawing reaches down; more than [h] means the next row overlaps it, as in a honeycomb.
 */
class ListRow(val h: Double, val apps: List<Pair<Int, Slot>>, val tall: Double = h, val letter: Label? = null, val word: String = "", val deco: List<Deco> = emptyList(), val wave: List<Pair<Double, Double>> = emptyList())

/** The list of all apps, laid out the way the look lays out home. Each look has its own. */
object Lists {
    private fun initial(n: String): String { val t = n.trim(); if (t.isEmpty()) return "#"; val c = t.substring(0, t.offsetByCodePoints(0, 1)).uppercase(); return if (c[0].isLetter()) c else "#" }
    /** [names] in the order they show, [use] how much each app is used (any scale), [found] when it is an answer to a search rather than everything. */
    fun rows(q: Derived, W: Double, names: List<String>, use: List<Double>, found: Boolean = false): List<ListRow> {
        val w = min(W, 560.0); val dx = (W - w) / 2; val r = R(q, w, names, use, found).run { when (q.layout) { 0 -> words(); 1 -> arcs(); 2 -> poster(); 3 -> bands(); 4 -> rail(); 5 -> wave(); 6 -> pebbles(); 7 -> bento(); 8 -> hive(); 9 -> cockpit(); Grid.LAYOUT -> tidy(); else -> terminal() } }
        return if (dx <= 0) r else r.map { o -> ListRow(o.h, o.apps.map { (i, s) -> i to s.copy(x = s.x + dx) }, o.tall, o.letter?.let { it.copy(x = it.x + dx) }, o.word, o.deco.map { it.copy(x = it.x + dx) }, o.wave.map { (x, y) -> x + dx to y }) }
    }
    private class R(val q: Derived, val W: Double, val names: List<String>, val use: List<Double>, val found: Boolean) {
        val n = names.size; val ts = q.textSize; val firsts = names.map { initial(it) }
        fun opens(i: Int) = !found && (i == 0 || firsts[i] != firsts[i - 1])
        /** The busiest fifth, for looks that give those more room. */
        val many = use.filter { it > 0 }.sortedDescending().let { it.getOrNull((it.size * .2).toInt()) ?: Double.MAX_VALUE }
        fun busy(i: Int) = !found && use[i] > 0 && use[i] >= many
        fun icon(x: Double, y: Double, s: Double, size: Double, width: Double) = Slot(x - s / 2, y - s / 2, s, s, Box(0.0, 0.0, s, s), Box(s * .24, s * .24, s * .52, s * .52), Label(s / 2, s + 6, size, 'm', width))

        fun words(): List<ListRow> { val f = lerp(24.0, 31.0, q.e) * ts; val h = max(48.0, f * 1.72); val right = q.rand(11, 0) > .62; val m = 30.0; val a = if (right) 'e' else 's'
            return List(n) { i -> ListRow(h, listOf(i to Slot(m, 0.0, W - 2 * m, h, null, null, Label(if (right) W - 2 * m else 0.0, h / 2 - f * .6, f, a, W - 2 * m - 34, big = true))), letter = if (opens(i)) Label(if (right) m else W - m, h / 2 - 8, 13.0, if (right) 's' else 'e') else null, word = firsts[i]) } }

        /** A grid whose rows bend like the horizon on home. */
        fun arcs(): List<ListRow> { val c = 4; val s = 54 * q.iconSize; val g = W - 40; val h = s + 52 * ts
            return (0 until n).chunked(c).map { r -> ListRow(h, r.mapIndexed { k, i -> val o = k - (c - 1) / 2.0; i to icon(20 + g / c * (k + .5), s / 2 + 8 + o * o * 4.5, s, 12.0 * ts, g / c - 8) }, wave = List(9) { t -> val o = (t - 4) / 2.0; W / 2 + o * g / c to s / 2 + 8 + o * o * 4.5 }) } }

        /** Even rows, as on the tidy grid. */
        fun tidy(): List<ListRow> { val c = q.cols.coerceIn(4, 6); val g = (W - 28) / c; val s = min(54 * q.iconSize, g - 12); val h = s + 34 * ts + 8; return (0 until n).chunked(c).map { r -> ListRow(h, r.mapIndexed { k, i -> i to icon(14 + g * (k + .5), s / 2 + 6, s, 11.5 * ts, g - 6) }) } }

        /** Letters as big as a poster's, with the names set beside them. */
        fun poster(): List<ListRow> { val f = lerp(21.0, 26.0, q.e) * ts; val h = max(52.0, f * 1.9); val big = 88.0; val x = if (found) 24.0 else 118.0; val s = 36.0
            return List(n) { i -> val alone = opens(i) && (i == n - 1 || opens(i + 1)); ListRow(if (alone) max(h, big * 1.12) else h, listOf(i to Slot(x, 0.0, W - x - 20, h, Box(W - x - 20 - s, (h - s) / 2, s, s), Box(W - x - 20 - s * .78, (h - s * .56) / 2, s * .56, s * .56), Label(0.0, h / 2 - f * .6, f, 's', W - x - 20 - s - 14, big = true))), letter = if (opens(i)) Label(18.0, h / 2 - f * .6 - big * .08, big, 's', 92.0, big = true) else null, word = firsts[i]) } }

        /** Full-width stripes of colour. */
        fun bands(): List<ListRow> { val h = lerp(60.0, 68.0, q.e); val f = h * .46 * ts
            return List(n) { i -> ListRow(h, listOf(i to Slot(0.0, 0.0, W, h + 1, Box(0.0, 0.0, W, h + 1), Box(W - 24 - f, (h - f) / 2, f, f), Label(22.0, h / 2 - f * .6, f, 's', W - 90, big = true), band = true)), tall = h + 1) } }

        /** Icons on a rail down one side, letters down the other. */
        fun rail(): List<ListRow> { val h = 62.0; val s = 46 * q.iconSize; val left = q.rand(11, 2) > .7; val f = 18 * ts; val ix = if (left) 20 + s / 2 else W - 20 - s / 2; val lx = if (left) W - 24 else 24.0
            val nx = if (left) s + 48 else if (found) 24.0 else 76.0; val nw = W - s - (if (found) 80 else 132)
            return List(n) { i -> val p = Box(ix - s / 2 - 12, (h - s) / 2, s, s); ListRow(h, listOf(i to Slot(12.0, 0.0, W - 24, h, p, Box(p.x + s * .24, p.y + s * .24, s * .52, s * .52), Label(nx - 12, h / 2 - f * .6, f, 's', nw))), letter = if (opens(i)) Label(lx, h / 2 - 34 * .6, 34.0, if (left) 'e' else 's', 44.0, big = true) else null, word = firsts[i], deco = listOf(Deco("line", if (left) s + 34 else W - s - 34, 0.0, h = h))) } }

        /** Icons threaded on a wave, as planets on a path. */
        fun wave(): List<ListRow> { val c = 4; val s = lerp(56.0, 50.0, q.d) * q.iconSize; val h = s + 56 * ts; val g = W / c; fun y(x: Double, j: Int) = s / 2 + 14 + sin(x / W * 2 * PI + j * PI) * 9
            return (0 until n).chunked(c).mapIndexed { j, r -> ListRow(h, r.mapIndexed { k, i -> val x = g * (k + .5); i to icon(x, y(x, j), s, 12.0 * ts, g - 8) }, wave = List(25) { t -> val x = W * t / 24; x to y(x, j) }) } }

        /** Clusters of five stones, the most used of each the biggest that its place allows. */
        fun pebbles(): List<ListRow> { val k = 1 - .24 * (1 - clamp(q.shape.r * 2)); val m = 12.0; val w = W - 2 * m; val sm = w * .245; val bg = w * .46; val h = sm * 2 + 14
            fun stone(i: Int, cx: Double, cy: Double, d: Double): Pair<Int, Slot> { val s = d * k; val big = d > sm * 1.2; val g = if (big) Box(s * .3, s * .2, s * .4, s * .4) else Box(s * .3, s * .19, s * .4, s * .4); return i to Slot(cx - s / 2, cy - s / 2, s, s, Box(0.0, 0.0, s, s), g, Label(s / 2, s * (if (big) .66 else .635), if (big) clamp(s * .1, 12.0, 17.0) * ts else 10.5 * ts, 'm', s * (if (big) .8 else .82), inside = true)) }
            return (0 until n).chunked(5).map { r -> if (r.size < 5) { val c = min(4, r.size).coerceAtLeast(1); ListRow(if (r.size < 5) sm + 14 else h, r.mapIndexed { p, i -> stone(i, m + w / c.coerceAtLeast(4) * (p + .5), sm / 2 + 4, sm) }) } else {
                val top = r.indices.maxByOrNull { use[r[it]] }!!; val a = when { use[r[top]] <= 0 -> r.first() / 5 % 3; top == 0 -> 0; top == 4 -> 2; else -> 1 }; val y1 = sm / 2 + 2; val y2 = sm * 1.5 + 9; val ym = h / 2 - 2; val e = sm / 2
                ListRow(h, when (a) { 0 -> listOf(stone(r[0], m + bg / 2, ym, bg), stone(r[1], m + bg + 8 + e, y1, sm), stone(r[2], m + bg + 12 + sm + e, y1 + 4, sm), stone(r[3], m + bg + 4 + e, y2 + 1, sm), stone(r[4], m + bg + 9 + sm + e, y2 + 3, sm))
                    1 -> listOf(stone(r[0], m + e, y1 + 3, sm), stone(r[1], m + e + 4, y2 + 2, sm), stone(r[2], W / 2, ym, bg), stone(r[3], W - m - e - 4, y1, sm), stone(r[4], W - m - e, y2 + 2, sm))
                    else -> listOf(stone(r[0], m + e, y1 + 2, sm), stone(r[1], m + sm + 4 + e, y1, sm), stone(r[2], m + e + 3, y2 + 3, sm), stone(r[3], m + sm + 8 + e, y2 + 1, sm), stone(r[4], W - m - bg / 2, ym, bg)) }) } } }

        /** Tiles, wide ones for what is used most. */
        fun bento(): List<ListRow> { val m = 16.0; val g = lerp(12.0, 7.0, q.d); val cw = (W - 2 * m - 3 * g) / 4; val ch = cw * 1.04; val out = ArrayList<ListRow>(); var i = 0
            while (i < n) { val r = ArrayList<Pair<Int, Slot>>(); var c = 0; while (c < 4 && i < n) { val left = 4 - c; val wide = left >= 2 && busy(i) && !(left == 3 && i + 1 < n && busy(i + 1)); val x = m + c * (cw + g); val tw = if (wide) cw * 2 + g else cw; val s = min(cw, ch) * .4 * q.iconSize
                r += i to Slot(x, 0.0, tw, ch, Box(0.0, 0.0, tw, ch), if (wide) Box(16.0, ch / 2 - s / 2, s, s) else Box(tw / 2 - s / 2, ch * .42 - s / 2, s, s), if (wide) Label(28 + s, ch / 2 - 15 * ts * .6, 15 * ts, 's', tw - s - 40, inside = true) else Label(tw / 2, ch - 23, 11 * ts, 'm', tw - 10, inside = true), tile = true); c += if (wide) 2 else 1; i++ }
                out += ListRow(ch + g, r) }
            return out }

        fun hive(): List<ListRow> { val across = if (q.d > .8) 5 else 4; val hw = (W - 20) / across; val hh = hw * 1.1547; val out = ArrayList<ListRow>(); var i = 0; var j = 0
            while (i < n) { val c = across - j % 2; val k = min(c, n - i); val w = hw * .93; val h = hh * .93; val s = w * .4 * q.iconSize; val x0 = 10 + (if (j % 2 == 1) hw / 2 else 0.0)
                out += ListRow(hh * .75, List(k) { p -> i + p to Slot(x0 + p * hw + (hw - w) / 2, (hh - h) / 2, w, h, Box(0.0, 0.0, w, h), Box(w / 2 - s / 2, h / 2 - s / 2 - 6, s, s), Label(w / 2, h * .64, 10.5 * ts, 'm', w * .88, inside = true), hex = true) }, tall = hh); i += k; j++ }
            if (out.isNotEmpty()) out += ListRow(hh * .25, emptyList()); return out }

        /** A dense board: every row says which letters it holds, against a ruler. */
        fun cockpit(): List<ListRow> { val m = 16.0; val c = if (q.d > .85) 5 else 4; val pw = (W - 2 * m) / c; val s = min(pw - 16, 52.0) * q.iconSize; val h = s + (if (found) 44 else 60) * ts; val top = if (found) 10.0 else 26.0
            return (0 until n).chunked(c).map { r -> val a = firsts[r.first()]; val b = firsts[r.last()]; ListRow(h, r.mapIndexed { k, i -> i to icon(m + pw * (k + .5), top + s / 2, s, 11.5 * ts, pw - 4) }, letter = if (found) null else Label(m, 0.0, 11.0 * ts, 's', 60.0), word = if (a == b) a else "$a–$b", deco = if (found) emptyList() else listOf(Deco("ticks", m + 34, 6.0, W - 2 * m - 34))) } }

        fun terminal(): List<ListRow> { val f = 16.5 * ts; val h = 42.0; val m = 20.0; return List(n) { i -> ListRow(h, listOf(i to Slot(m, 0.0, W - 2 * m, h, null, null, Label(if (found) 0.0 else 24.0, h / 2 - f * .6, f, 's', W - 2 * m - 130), Label(W - 2 * m, h / 2 - f * .5, f * .82, 'e', 96.0))), letter = if (opens(i)) Label(m, h / 2 - f * .6, f, 's', 20.0) else null, word = firsts[i].lowercase()) } }
    }
}
