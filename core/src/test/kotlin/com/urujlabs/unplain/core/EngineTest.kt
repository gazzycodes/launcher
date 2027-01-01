package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class EngineTest {
    private val rows = javaClass.getResource("/golden.tsv")!!.readText().trim().lines().map { it.split('\t') }
    private fun near(a: Double, b: String, what: String, tol: Double = .021) = assertTrue("$what: $a vs $b", abs(a - b.toDouble()) <= tol)
    private fun box(b: Box, t: String, what: String) = t.split(',').let { listOf(b.x, b.y, b.w, b.h).forEachIndexed { i, v -> near(v, it[i], what) } }

    @Test fun `the same look as the mockup, for hundreds of looks`() {
        rows.forEachIndexed { n, r ->
            val pins = if (r[4] == "-") emptyMap() else r[4].split(',').associate { it.substringBefore('=') to it.substringAfter('=').toInt() }
            val k = Look(r[0].toInt(), r[1].toInt(), r[2].toInt(), r[3].toInt(), pins); val q = Engine.derive(k)
            assertEquals("code $n", r[5], ShareCode.encode(k)); assertEquals("back $n", k, ShareCode.decode(r[5]))
            assertEquals("choices $n", r[6], listOf(q.layout, q.palette, q.font, q.wall, q.icon, q.clock).joinToString(","))
            r[7].split(',').zip(listOf(q.bg, q.ink, q.accent, q.second, q.muted, q.surface, q.wash) + q.spectrum.toList()).forEachIndexed { i, (h, c) ->
                val a = h.toInt(16); for (s in listOf(16, 8, 0)) assertTrue("colour $i of $n: $h vs ${c.toString(16)}", abs(((a shr s) and 255) - ((c shr s) and 255)) <= 1)
            }
            r[8].split(',').zip(listOf(q.shape.r, q.shape.c, q.shape.round, q.stroke, q.living, q.ms.toDouble(), q.bounce)).forEach { (t, v) -> near(v, t, "shape $n", .011) }
            val a = Layouts.arrange(q, 412.0, 892.0 - (n % 3) * 70, 6 + n % 20, 48.0, 40.0)
            box(a.clock.run { Box(x, y, w, h) }, r[9], "clock $n")
            val ws = r[10].split(';'); assertEquals(ws.size, a.widgets.size)
            ws.zip(a.widgets).forEach { (t, w) -> assertEquals(t.substringBefore(':'), w.type); box(Box(w.x, w.y, w.w, w.h), t.substringAfter(':'), "widget $n") }
            val sl = r[11].split(';'); assertEquals("apps $n", sl.size, a.apps.size)
            sl.zip(a.apps).forEach { (t, s) -> val p = t.split('/'); box(Box(s.x, s.y, s.w, s.h), p[0], "app $n"); assertEquals(p[1] == "1", s.plate != null); if (p[2] == "-") assertNull(s.glyph) else near(s.glyph!!.w, p[2], "glyph $n"); if (p[3] == "-") assertNull(s.name) }
        }
    }

    @Test fun `text always reads on its background`() {
        val r = Random(4)
        repeat(20000) {
            val q = Engine.derive(Look(r.nextInt(128), r.nextInt(128), r.nextInt(128), r.nextInt(65536)))
            fun reads(a: Int, b: Int, min: Double, what: String) = assertTrue("$what on ${q.name}: ${Engine.contrast(a, b)}", Engine.contrast(a, b) >= min)
            reads(q.ink, q.bg, 4.4, "ink"); reads(q.muted, q.bg, 4.2, "muted"); reads(q.ink, q.wash, 4.4, "wash"); reads(q.ink, q.surface, 4.3, "surface")
            assertTrue("accent ${q.name}", Engine.contrast(q.accent, q.bg) >= 2.0)
            q.spectrum.forEach { c -> assertTrue(Engine.contrast(Engine.textOn(c, q), c) >= 3) }
        }
    }

    @Test fun `nothing leaves the screen or overlaps another app`() {
        val r = Random(9); val g = Random(5)
        for (layout in Engine.LAYOUTS.indices) repeat(120) {
            val W = r.nextInt(320, 600).toDouble(); val H = r.nextInt(560, 1000).toDouble(); val q = Engine.derive(Look(r.nextInt(128), r.nextInt(128), r.nextInt(128), r.nextInt(65536), mapOf("layout" to layout, "cols" to g.nextInt(3, 11), "rows" to g.nextInt(3, 13))))
            val n = r.nextInt(0, 30); val a = Layouts.arrange(q, W, H, n, 40.0, 40.0); val what = "${q.name} ${W}x$H n=$n"
            assertTrue(a.apps.size <= n)
            a.apps.forEach { s -> assertTrue("$what $s", s.x >= -1 && s.y >= -1 && s.x + s.w <= W + 1 && s.y + s.h <= H + 2 && s.w > 0 && s.h > 0) }
            for (i in a.apps.indices) for (j in 0 until i) { val p = a.apps[i]; val o = a.apps[j]; val ox = minOf(p.x + p.w, o.x + o.w) - maxOf(p.x, o.x); val oy = minOf(p.y + p.h, o.y + o.h) - maxOf(p.y, o.y); if (!p.hex && layout != 6) assertTrue("$what overlap $p $o", ox <= 1.5 || oy <= 1.5) }
            a.widgets.forEach { w -> assertTrue("$what widget $w", w.w > 0 && w.h >= 0 && w.x >= -1 && w.x + w.w <= W + 1) }
        }
    }

    @Test fun `codes survive how people type them, and bad ones are refused`() {
        val k = Look(12, 100, 64, 40000, mapOf("palette" to 3, "clock" to 2)); val c = ShareCode.encode(k)
        assertEquals(k, ShareCode.decode(c.lowercase().replace("-", " "))); assertEquals(k, ShareCode.find("try this look: $c on your phone"))
        assertNull(ShareCode.decode("")); assertNull(ShareCode.decode("hello")); assertNull(ShareCode.decode("ZZZZ-ZZZZ")); assertNull(ShareCode.decode(c.dropLast(1)))
        val r = Random(1); repeat(5000) { val s = String(CharArray(r.nextInt(0, 30)) { (32 + r.nextInt(95)).toChar() }); ShareCode.decode(s)?.let { Engine.derive(it) }; ShareCode.find(s) }
    }

    @Test fun `taste pulls the shuffle towards what was kept`() {
        var t = Taste(); val loud = Look(20, 120, 110, 5); repeat(6) { t = t.learn(loud.copy(seed = it * 77), true) }; repeat(3) { t = t.learn(Look(120, 10, 60, it), false) }
        val r = Random(2); val e = List(300) { t.shuffle(null, r) }; assertTrue(e.map { it.e }.average() > 85); assertTrue(e.map { it.d }.average() < 55)
        assertEquals(3, t.shuffle(loud.pin("palette", 3), r).pins["palette"])
    }
}
