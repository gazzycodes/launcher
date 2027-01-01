package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class LooseTest {
    private fun home(k: Look): Loose { val q = Engine.derive(k); val a = Layouts.arrange(q, 412.0, 915.0, 16, 44.0, 92.0); return Loose(412f, 40f, 830f, a.apps.mapIndexedNotNull { i, s -> s.plate?.takeIf { !s.band }?.let { Loose.Body("$i", (s.x + it.x + it.w / 2).toFloat(), (s.y + it.y + it.h / 2).toFloat(), it.w.toFloat(), it.h.toFloat()) } }) }
    private fun Loose.run(s: Float, dt: Float = 1 / 60f): Float { var t = 0f; while (t < s && !still) { step(dt); t += dt }; return t }
    private fun Loose.inside() = all.all { it.x.isFinite() && it.y.isFinite() && it.x in -2f..w + 2 && it.y in top - 2..floor + 2 }
    /** How deep the worst two lie in each other, as a share of the smaller one's width, going by discs. */
    private fun Loose.deepest(): Float { var d = 0f; for (p in all) for (q in all) if (p !== q && p.bw < p.bh * 1.15f && p.bh < p.bw * 1.15f && q.bw < q.bh * 1.15f && q.bh < q.bw * 1.15f) d = max(d, (p.r + q.r - hypot(p.x - q.x, p.y - q.y)) / min(p.bw, q.bw)); return d }
    @Test fun everyLookFallsAndComesToRest() { for (k in ReadyLooks.ALL) { val l = home(k); if (l.all.isEmpty()) continue; l.kick(1f); val t = l.run(30f); println("${Engine.derive(k).name}: ${l.all.size} pieces, still after $t s, deepest ${l.deepest()}"); assertTrue("they come to rest: $t", l.still); assertTrue(l.inside()); assertTrue("${l.deepest()}", l.deepest() < .12f); assertTrue("they fell", l.all.map { it.y }.average() > 500)
        val was = l.all.map { it.x to it.y }; repeat(100) { l.step(1 / 60f) }; assertEquals("still means still", was, l.all.map { it.x to it.y }) } }
    @Test fun tiltedAndThrown() { val l = home(ReadyLooks.ALL[0]); l.run(20f); l.tilt(-1f, .1f); assertFalse("tilting wakes them", l.still); l.run(20f); println("left: " + l.all.map { it.x.toInt() to it.y.toInt() }); assertTrue(l.inside()); assertTrue("they slid left: ${l.all.map { it.x }.average()}", l.all.map { it.x }.average() < 170); l.tilt(0f, -1f); l.run(20f); assertTrue("upside down they are at the top", l.all.map { it.y }.average() < 450); val b = l.all[0]; l.tilt(0f, 1f); b.vx = 2400f; b.vy = -2400f; l.run(20f); assertTrue(l.inside()); assertTrue(l.still) }
    @Test fun heldOnesPushAndStay() { val l = home(ReadyLooks.ALL[0]); l.run(20f); val b = l.all[3]; b.held = true; l.wake(); for (i in 0..60) { b.x = 206f; b.y = 800f - i * 5; l.step(1 / 60f) }; assertEquals(500f, b.y, 12f); assertFalse("never at rest while someone holds one", l.still); b.held = false; l.run(20f); assertTrue(b.y > 550) }
    @Test fun slowPhones() { val l = home(ReadyLooks.ALL[1]); l.kick(1.5f); l.run(40f, .12f); assertTrue(l.inside()) }
}
