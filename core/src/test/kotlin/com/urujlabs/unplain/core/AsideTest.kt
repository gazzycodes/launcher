package com.urujlabs.unplain.core

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

/** Pieces that grow make their neighbours step aside, in every look, and nothing leaves the screen. */
class AsideTest {
    private fun box(s: Slot) = s.plate?.let { Box(s.x + it.x, s.y + it.y, it.w, it.h) } ?: Box(s.x, s.y, s.w, s.h)
    private fun deep(a: Box, b: Box) = max(0.0, min(min(a.x + a.w, b.x + b.w) - max(a.x, b.x), min(a.y + a.h, b.y + b.h) - max(a.y, b.y)))
    @Test fun `neighbours make room`() { val W = 411.0; val H = 891.0; val keys = List(12) { "a/$it" }; var tried = 0; val left = ArrayList<String>()
        for (l in listOf(1, 2, 4, 5, 6, 7, 8, 9)) for (seed in 1..4) for (n in listOf(6, 12)) { val q = Engine.derive(ReadyLooks.ALL[seed].pin("layout", l)); val a = Layouts.arrangeWide(q, W, H, n, 48.0, 90.0); val k = keys.take(a.apps.size)
            for (i in a.apps.indices) { if (a.apps[i].let { it.band || !(it.tile || it.hex) }) continue; for ((w, h) in listOf(150 to 100, 100 to 150, 160 to 160)) { val z = mapOf("$l/${k[i]}" to Stretch(w, h, true)); val r = Layouts.moved(a, l, k, emptyMap(), W, H, z, q, 48.0, 90.0); tried++
                val big = box(r.apps[i]); for (j in a.apps.indices) if (j != i) { val x = deep(box(r.apps[j]), big) - deep(box(a.apps[j]), box(a.apps[i])); if (x > 3) left += "$l seed $seed n $n: $i grew to $w $h, $j is ${x.roundToInt()} under it" }
                r.apps.forEachIndexed { j, s -> val b = box(s); assertTrue("$l: $j shrank to $b", b.w >= 20 && b.h >= 20); if (j != i) assertTrue("$l: $j left the screen: $b", b.x >= -30 && b.x + b.w <= W + 30 && b.y >= 0 && b.y + b.h <= H) } } } }
        println("tried $tried, still under: ${left.size}\n" + left.groupingBy { it.substringBefore(' ') }.eachCount() + left.take(12).joinToString("\n", "\n")); assertTrue("too many stay covered: ${left.size} of $tried", left.size <= tried / 12) }
    @Test fun `a larger icon does too`() { val W = 411.0; val H = 891.0; val left = ArrayList<String>(); var tried = 0
        for (l in listOf(1, 2, 4, 5, 6, 9)) for (n in listOf(5, 9, 14)) { val q = Engine.derive(ReadyLooks.ALL[3].pin("layout", l)); val a = Layouts.arrangeWide(q, W, H, n, 48.0, 90.0); val k = List(a.apps.size) { "a/$it" }
            for (i in a.apps.indices) { if (a.apps[i].let { it.band || it.tile || it.hex || it.plate == null }) continue; for (z in listOf(1.5, 2.0)) { tried++; val r = Layouts.moved(a, l, k, emptyMap(), W, H, emptyMap(), q, 48.0, 90.0, mapOf(k[i] to z)); val g = box(r.apps[i]).let { b -> Box(b.x - b.w * (z - 1) / 2, b.y - b.h * (z - 1) / 2, b.w * z, b.h * z) }
                for (j in a.apps.indices) if (j != i) { val x = deep(box(r.apps[j]), g) - deep(box(a.apps[j]), box(a.apps[i])); if (x > 3) left += "$l n $n: $i at $z, $j is ${x.roundToInt()} under it" } } } }
        println("tried $tried, still under: ${left.size}\n" + left.groupingBy { it.substringBefore(' ') }.eachCount() + left.take(12).joinToString("\n", "\n")); assertTrue("too many stay covered: ${left.size} of $tried", left.size <= tried / 10) }
    @Test fun `older homes stay as they were left`() { val q = Engine.derive(ReadyLooks.ALL[6]); val l = q.layout; val a = Layouts.arrangeWide(q, 411.0, 891.0, 9, 48.0, 90.0); val k = List(a.apps.size) { "a/$it" }; val r = Layouts.moved(a, l, k, emptyMap(), 411.0, 891.0, mapOf("$l/a/2" to Stretch(150, 130)), q, 48.0, 90.0); for (i in a.apps.indices) if (i != 2) assertEquals(a.apps[i], r.apps[i]) }
    @Test fun sayingWhenItIsFull() { var full = 0; var n = 0; for (k in ReadyLooks.ALL) { val q = Engine.derive(k); if (q.layout in intArrayOf(0, 3, 10, 11)) continue; val a = Layouts.arrange(q, 412.0, 915.0, 14, 44.0, 92.0); val keys = a.apps.indices.map { "a/$it" }
        assertFalse(Layouts.moved(a, q.layout, keys, emptyMap(), 412.0, 915.0, mapOf("${q.layout}/a/1" to Stretch(101, 101, true)), q, 44.0, 92.0).crowded); for (z in listOf(150, 220, 300, 400)) { n++; if (Layouts.moved(a, q.layout, keys, emptyMap(), 412.0, 915.0, mapOf("${q.layout}/a/1" to Stretch(z, z, true)), q, 44.0, 92.0).crowded) { full++; println("full: ${q.layout} at $z") } } }; println("full in $full of $n"); assertTrue(full in 1 until n) }
}
