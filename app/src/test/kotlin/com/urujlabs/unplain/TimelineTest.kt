package com.urujlabs.unplain

import com.urujlabs.unplain.data.Timeline
import org.junit.Assert.*
import org.junit.Test

/** Screen time comes from Android's list of events: 1 = in front, 2 = left, 16 = screen off, 18 = unlocked, 23 = stopped. */
class TimelineTest {
    private val m = 60_000L; private fun add(vararg e: Triple<String, Int, Long>, now: Long) = Timeline.add(e.toList(), 0, now)
    @Test fun `adds up what was in front`() { val (a, h, u) = add(Triple("x", 18, 0), Triple("a", 1, 10 * m), Triple("a", 2, 20 * m), Triple("b", 1, 20 * m), Triple("", 16, 50 * m), now = 300 * m); assertEquals(mapOf("a" to 10 * m, "b" to 30 * m), a); assertEquals(1, u); assertEquals(40 / 60f, h[0], .001f) }
    @Test fun `two screens of one app count once`() { val (a) = add(Triple("a", 1, 0), Triple("a", 1, 5 * m), Triple("a", 23, 5 * m), Triple("a", 1, 5 * m), Triple("a", 2, 9 * m), now = 60 * m); assertEquals(9 * m, a["a"]) }
    @Test fun `an app that is still open counts until now, across hours`() { val (a, h) = add(Triple("a", 1, 50 * m), now = 130 * m); assertEquals(80 * m, a["a"]); assertEquals(listOf(10 / 60f, 1f, 10 / 60f), h.take(3)) }
    @Test fun `nothing counts while the screen is off`() { val (a) = add(Triple("a", 1, 0), Triple("", 16, 2 * m), Triple("a", 2, 90 * m), now = 100 * m); assertEquals(2 * m, a["a"]) }
}
