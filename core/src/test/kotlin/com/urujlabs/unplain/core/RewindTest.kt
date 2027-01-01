package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test

class RewindTest {
    private fun on(k: String, t: Long, x: String = k) = Rewind.Line(k, t, "p.$k", 0, "Head", x); private fun off(k: String, t: Long) = Rewind.Line(k, t, gone = true)
    @Test fun whatWaitedWhen() { val r = Rewind(listOf(on("a", 100), on("b", 200), off("a", 300), on("b", 400, "new words"), on("b", 450, "new words"), off("x", 460))); assertTrue(r.at(50).isEmpty()); assertEquals(listOf("a"), r.at(150).map { it.key }); assertEquals(listOf("b", "a"), r.at(250).map { it.key }); assertEquals(listOf("b"), r.at(350).map { it.key }); assertEquals("b", r.at(350)[0].text); assertEquals("new words", r.at(500)[0].text); assertEquals(3, r.all.size); assertArrayEquals(intArrayOf(1, 1, 0, 1), r.bars(100, 500, 4)) }
    @Test fun keptAndRead() { val l = listOf(on("a", 10, "line one\nline \"two\" শুভ"), on("b", 2000), off("a", 3000)); val t = l.joinToString("\n") { Rewind.write(it) } + "\n{\"k\":\"cut o"; val r = Rewind.read(t, 0); assertEquals(2, r.all.size); assertEquals("line one\nline \"two\" শুভ", r.at(20)[0].text); assertEquals("yesterday is gone", 1, Rewind.read(t, 1000).all.size) }
    @Test fun codesAreNotKept() { for (x in listOf("Your code is 482913", "482 913 is your verification code", "OTP: 4829. Don't share it", "Use 48-29-13 as your one-time password", "code:482913")) assertFalse(x, Rewind.safe(x).any { it.isDigit() }); for (x in listOf("Train leaves at 9:40", "Paid 2,499.00 at the shop", "Call me on 12", "Meet at gate code red", "The code review is at 15:30")) assertEquals(x, Rewind.safe(x)) }
    @Test fun turning() { assertEquals(540, Rewind.turned(600, -1f, 700)); assertEquals(700, Rewind.turned(690, 2f, 700)); assertEquals(0, Rewind.turned(20, -1f, 700)) }
}
