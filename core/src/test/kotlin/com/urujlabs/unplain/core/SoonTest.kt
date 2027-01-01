package com.urujlabs.unplain.core
import org.junit.Assert.*
import org.junit.Test

class SoonTest {
    private val day = 86_400_000L; private fun at(d: Int, h: Int, m: Int = 0) = d * day + h * 3_600_000L + m * 60_000L
    private fun rank(o: List<Pair<String, Long>>, now: Long) = Soon.rank(o, now, { ((it % day) / 60_000).toInt() }, { ((it / day) % 7).toInt() })
    @Test fun morningAndNightDiffer() { val o = (8..12).flatMap { listOf("mail" to at(it, 8, 10), "news" to at(it, 8, 30), "video" to at(it, 22), "mail" to at(it, 22, 20)) }; assertEquals("mail", rank(o, at(13, 8, 5)).first()); assertFalse("video" in rank(o, at(13, 8, 5))); assertEquals("video", rank(o, at(12, 22, 5) + day).first()) }
    @Test fun onceIsChance() { assertEquals(emptyList<String>(), rank(listOf("a" to at(9, 8), "b" to at(9, 8, 5)), at(10, 8))); assertEquals(emptyList<String>(), rank(emptyList(), 5)) }
    @Test fun aroundMidnight() { val o = listOf("sleep" to at(8, 23, 50), "sleep" to at(9, 23, 55)); assertEquals(listOf("sleep"), rank(o, at(11, 0, 5))) }
    @Test fun lettersInOrder() { assertEquals(listOf('A', 'C', 'E', 'Z', '#'), letters(listOf("Zoom", "camera", "Chrome", "édition", "1Password", "Ähm", "@x"))) }
}
