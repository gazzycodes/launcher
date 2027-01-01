package com.urujlabs.unplain.core

import org.junit.Assert
import org.junit.Assert.assertNull
import org.junit.Test

class GrowTest {
    private fun assertTrue(b: Boolean, m: String = "") = Assert.assertTrue(m, b); private fun assertFalse(b: Boolean, m: String) = Assert.assertFalse(m, b)
    private fun Box.within(w: Double, h: Double) = x >= 0 && y >= 0 && x + this.w <= w + .01 && y + this.h <= h + .01
    private fun hit(a: Box, b: Box) = minOf(a.x + a.w, b.x + b.w) - maxOf(a.x, b.x) > .5 && minOf(a.y + a.h, b.y + b.h) - maxOf(a.y, b.y) > .5
    @Test fun nothingOverlapsAtAnySize() { var n = 0; for (w in 40..400 step 7) for (h in 30..420 step 7) for (ts in listOf(.85, 1.0, 1.3, 1.6)) for (kind in 0..2) for (many in 0..3) for (cover in listOf(false, true)) {
        val W = w.toDouble(); val H = h.toDouble(); val r = Grow.room(W, H, ts, kind, many, cover) ?: continue; n++; val at = "$w x $h, text $ts, kind $kind, $many buttons, cover $cover"
        assertTrue(r.glyph.within(W, H), at); assertTrue(r.words.w > 30, "$at: ${r.words}"); assertTrue(r.words.within(W, H + 6), "$at: ${r.words}"); assertFalse(hit(r.glyph, r.words), at); r.picture?.let { p -> assertTrue(p.within(W, H), at); assertFalse(hit(p, r.words), at) }
        r.acts.forEachIndexed { i, b -> assertTrue(b.within(W, H), at); assertFalse(hit(b, r.words), "$at: $b over ${r.words}"); assertTrue(b.w >= 36 && b.h >= 36, "$at: $b"); r.acts.drop(i + 1).forEach { assertFalse(hit(b, it), at) }; r.picture?.let { assertFalse(hit(b, it), at) } } }
        assertTrue(n > 1000) }
    @Test fun smallOnesSayNothing() { assertNull(Grow.room(100.0, 100.0, 1.0, 0, 0, false)); assertNull(Grow.room(400.0, 36.0, 1.0, 0, 0, false)) }
}
