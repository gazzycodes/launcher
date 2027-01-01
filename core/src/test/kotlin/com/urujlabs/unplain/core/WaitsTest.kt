package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test

class WaitsTest {
    private fun p(k: String, pkg: String = "a", user: Long = 0, group: String = k, heading: Boolean = false, made: Boolean = false, number: Int = 0, runs: Boolean = false, plays: Boolean = false, least: Boolean = false, held: Boolean = false) = Posted(k, pkg, user, group, heading, made, number, runs, plays, least, held)
    private fun n(vararg l: Posted) = Waits.live(l.toList())["a#0"] ?: 0

    @Test fun single() { assertEquals(1, n(p("1"))); assertEquals(3, n(p("1"), p("2"), p("3"))); assertEquals(0, n()); assertEquals(7, n(p("1", number = 7))) }
    @Test fun aGroupCountsWhatIsInIt() { assertEquals(2, n(p("h", group = "g", heading = true), p("1", group = "g"), p("2", group = "g"))) }
    /** The fault people saw: some apps send only the heading. */
    @Test fun aHeadingAloneIsTheMessage() { assertEquals(1, n(p("h", group = "g", heading = true))); assertEquals(4, n(p("h", group = "g", heading = true, number = 4))); assertEquals(2, n(p("h", group = "g", heading = true), p("x"))) }
    /** Android puts a heading over loose ones. They keep their own group names, so it looks alone and isn't. */
    @Test fun androidsOwnHeadingNeverCounts() { assertEquals(4, n(p("h", group = "auto", heading = true, made = true), p("1"), p("2"), p("3"), p("4"))); assertEquals(0, n(p("h", group = "auto", heading = true, made = true))) }
    @Test fun aHeadingOfAnotherAppIsNoHelp() = assertEquals(1, Waits.live(listOf(p("h", group = "g", heading = true), p("1", pkg = "b", group = "g")))["a#0"])
    @Test fun whatRunsDoesntWait() { assertEquals(0, n(p("1", runs = true))); assertEquals(0, n(p("1", plays = true))); assertEquals(0, n(p("1", least = true))); assertEquals(0, n(p("1", held = true))); assertEquals(1, n(p("1", runs = true), p("2"))) }
    /** A group in which only something that runs is left still has its heading, and that says nothing new. */
    @Test fun aHeadingOverWhatRuns() = assertEquals(0, n(p("h", group = "g", heading = true), p("1", group = "g", runs = true)))
    /** Chats in bubbles: swiped away in the shade, but Android keeps them. */
    @Test fun whatIsOnlyKeptForABubble() { assertEquals(0, n(p("1").copy(tucked = true))); assertEquals(1, n(p("1").copy(tucked = true), p("2"))); assertEquals("its heading says nothing by itself", 0, n(p("h", group = "g", heading = true), p("1", group = "g").copy(tucked = true)))
        assertEquals(mapOf(Waits.Why.TUCKED to 1), Waits.rows(listOf(p("1").copy(tucked = true))).single().rest); assertEquals("cleared, and kept by Android", 0, n(p("1").copy(passed = true))); assertEquals(Waits.Why.PASSED, Waits.why(p("1").copy(passed = true), emptyList())) }
    @Test fun oneTotalOnEachCountsOnce() { assertEquals(5, n(p("h", group = "g", heading = true, number = 5), p("1", group = "g", number = 5), p("2", group = "g", number = 5))); assertEquals(3, n(p("1", group = "g", number = 3), p("2", group = "g", number = 3), p("3", group = "g", number = 3))); assertEquals("two that each say two", 2, n(p("1", group = "g", number = 2), p("2", group = "g", number = 2))) }
    @Test fun silly() { assertEquals(1, n(p("1", number = -4))); assertEquals(Waits.MOST, n(p("1", number = Int.MAX_VALUE), p("2", number = Int.MAX_VALUE))) }
    @Test fun profilesAreApart() { val l = Waits.live(listOf(p("1"), p("2", user = 10), p("3", user = 10))); assertEquals(mapOf("a#0" to 1, "a#10" to 2), l)
        assertEquals("both have an icon", l, Waits.forApps(l, setOf("a#0", "a#10"), null)); assertEquals("a twin without its own icon", mapOf("a#0" to 3), Waits.forApps(l, setOf("a#0"), null)) }
    @Test fun callsGoToThePhone() { val l = mapOf("com.android.server.telecom#0" to 2, "dial#0" to 1); assertEquals(mapOf("dial#0" to 3), Waits.forApps(l, setOf("dial#0"), "dial")); assertEquals(l, Waits.forApps(l, setOf("dial#0"), null)) }
    @Test fun saysWhy() { val r = Waits.rows(listOf(p("h", group = "g", heading = true), p("1", group = "g"), p("2", runs = true), p("3", runs = true), p("4", plays = true))).single(); assertEquals(1, r.n); assertEquals(mapOf(Waits.Why.RUNS to 2, Waits.Why.PLAYS to 1), r.rest) }
    @Test fun text() { assertNull(Waits.text(0, 2)); assertNull(Waits.text(3, 0)); assertEquals("", Waits.text(3, 1)); assertEquals("99", Waits.text(99, 2)); assertEquals("99+", Waits.text(100, 2)) }
}
