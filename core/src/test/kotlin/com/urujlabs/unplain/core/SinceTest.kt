package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test

class SinceTest {
    private val w = "chat#0"; private val h = 3_600_000L; private val t = 1_800_000_000_000L
    private fun Since.come(k: String, at: Long, quiet: Boolean = false) = here(k, w, at, at, quiet)
    private fun Since.of() = left()[w]

    /** The four steps the guide tells. */
    @Test fun fourSteps() { var s = Since().come("a", t); assertEquals("in the shade: no ring", Left(1, t, 0), s.of()); assertNull(s.of()!!.ring(t))
        s = s.missed("a", t + 60); assertEquals(1f, s.of()!!.ring(t + 60)!!, 0f)
        s = s.come("b", t + h).come("c", t + 2 * h); assertEquals(Left(3, t + 2 * h, t + 60), s.of()); s = s.missed("b", t + 3 * h).missed("c", t + 3 * h); assertEquals("the ring stays, and knows how many", Left(3, t + 2 * h, t + 3 * h), s.of())
        s = s.opened(w, t + 4 * h); assertNull("opening it takes everything away", s.of()); assertTrue(s.trim(t + 4 * h).came.isEmpty()) }
    /** What stays in the shade after its app was opened is known, and only something new counts again. */
    @Test fun stillThereAfterOpening() { var s = Since().come("a", t).opened(w, t + 5); assertTrue(s.known("a")); assertNull(s.of()); s = s.missed("a", t + 9); assertNull("clearing it leaves no ring", s.of())
        s = Since().come("a", t).opened(w, t + 5).come("a", t + 50); assertFalse(s.known("a")); assertEquals(Left(1, t + 50, 0), s.of()) }
    @Test fun severalInOneConversation() { var s = Since().come("a", t).come("a", t + 10).come("a", t + 20); assertEquals(3, s.of()!!.times); s = s.come("a", t + 30, quiet = true); assertEquals("a change that isn't news", Left(3, t + 20, 0), s.of()); s = s.here("a", w, t + 40, t + 20, false); assertEquals("shown again by Android, not written again", 3, s.of()!!.times) }
    @Test fun readElsewhere() { val s = Since().come("a", t).come("b", t + 5).settled("a"); assertEquals(Left(1, t + 5, 0), s.of()); assertNull(s.settled("b").of()) }
    @Test fun oldAndNewMixed() { val s = Since().come("night", t).come("late", t + 11 * h).missed("late", t + 12 * h); assertEquals("one still there, one missed", Left(2, t + 11 * h, t + 12 * h), s.of()) }
    @Test fun fadesOverADay() { val l = Left(1, t, t); assertEquals(1f, l.ring(t)!!, 0f); assertTrue(l.ring(t + 12 * h)!! in .6f..(.8f)); assertTrue(l.ring(t + 23 * h)!! >= .4f); assertNull(l.ring(t + 24 * h)); assertEquals("a clock that was set back", 1f, l.ring(t - h)!!, 0f)
        val s = Since().come("a", t).missed("a", t).come("b", t + 20 * h).missed("b", t + 20 * h); assertEquals("a newer one keeps the ring and the count", 2, s.trim(t + 30 * h).of()!!.times); assertTrue(s.trim(t + 45 * h).came.isEmpty()) }
    @Test fun aRestart() { val s = Since().come("a", t).come("b", t).missed("b", t + 1); val r = Since.read(s.text()); assertEquals(s, r); assertEquals("what Android lost at the restart was missed", Left(2, t, t + h), r.only(emptySet(), t + h).of()); assertEquals(r, r.only(setOf("a"), t + h)) }
    @Test fun opensOnlyItself() { val s = Since().come("a", t).here("m", "mail#0", t, t, false).missed("a", t).missed("m", t).opened(w, t + 1); assertNull(s.of()); assertNotNull(s.left()["mail#0"]); assertSame("nothing to forget", s, s.opened("other#0", t + 9)) }
    @Test fun openedBeforeItCame() { val s = Since().come("a", t).opened(w, t - 5); assertEquals(Left(1, t, 0), s.of()) }
    @Test fun whyItWent() { assertEquals(Since.Went.MISSED, Since.went(2)); assertEquals(Since.Went.MISSED, Since.went(3)); assertEquals(Since.Went.TAPPED, Since.went(1)); assertEquals(Since.Went.SETTLED, Since.went(8)); assertEquals("a group that was swiped away", Since.Went.MISSED, Since.went(12, 2)); assertEquals("a group its app took back", Since.Went.SETTLED, Since.went(12, 8)); assertEquals("a group that was tapped", Since.Went.TAPPED, Since.went(12, 1)); assertEquals("its time was up", Since.Went.MISSED, Since.went(19)); assertEquals("its app was updated", Since.Went.MISSED, Since.went(5)) }
    @Test fun brokenNotes() { assertEquals(Since(), Since.read("nonsense\n! x\na b c d e f")); assertEquals(Since(), Since.read(null)); assertEquals(Since(), Since.read("")) }
    @Test fun iconsOfOthers() { val apps = setOf("a#0", "dial#0"); assertEquals("a#0", Waits.icon("a#10", apps, null)); assertEquals("dial#0", Waits.icon("com.android.server.telecom#0", apps, "dial")) }
    @Test fun knownDoesntCount() { val p = Posted("1", "a", known = true); assertEquals(Waits.Why.KNOWN, Waits.why(p, listOf(p))) }
    /** The clock was hours ahead when something came and its app was opened, and then it was put right. */
    @Test fun clockPutBack() { var s = Since().come("a", t + 5 * h).opened(w, t + 5 * h + 9).missed("a", t + 5 * h + 20).trim(t); s = s.come("b", t + 1); assertFalse("what comes now is new", s.known("b")); assertEquals(1, s.of()!!.times); s = s.missed("b", t + 2); assertEquals(1f, s.of()!!.ring(t + 2)!!, 0f); assertNull(s.opened(w, t + 3).trim(t + 3).of()) }
}
