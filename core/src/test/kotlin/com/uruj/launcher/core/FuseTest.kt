package com.uruj.launcher.core

import org.junit.Assert.*
import org.junit.Test

class FuseTest {
    private val m = setOf(Fuse.Is.MUSIC); private val c = setOf(Fuse.Is.CLOCK); private val t = setOf(Fuse.Is.CHAT, Fuse.Is.PHONE)
    @Test fun aFolderIsAlwaysFirst() { for (a in Fuse.Is.entries) for (b in Fuse.Is.entries) { val l = Fuse.offers(setOf(a), "A", setOf(b), "B", true); assertEquals(Fuse.FOLDER, l[0].kind); assertEquals(l.size, l.map { it.kind }.toSet().size); assertEquals("either way round", l.map { it.kind }, Fuse.offers(setOf(b), "B", setOf(a), "A", true).map { it.kind }) } }
    @Test fun whatFits() { assertEquals(listOf("folder", "sleep"), Fuse.offers(m, "Tunes", c, "Clock", false).map { it.kind }); assertEquals(listOf("folder"), Fuse.offers(m, "Tunes", m, "Radio", false).map { it.kind }); assertEquals("Snap for Chat", Fuse.offers(setOf(Fuse.Is.CAMERA), "Camera", t, "Chat", false).last().name) }
    @Test fun madeAndUndone() { val s = HomeState(home = listOf("a/x", "b/y", "c/z")); val f = s.group("a/x", "c/z", "Sleep timer", Fuse.SLEEP, "30"); val id = f.home.first { it.startsWith(HomeState.FOLDER) }; assertEquals(Fuse.SLEEP, f.folders[id]!!.fuse); assertEquals("30", f.folders[id]!!.with)
        assertEquals("nothing joins it", f, f.group("b/y", id, "x")); assertEquals(f, HomeState.read(HomeState.write(f))); val u = f.unfold(id); assertTrue(u.home.containsAll(listOf("a/x", "b/y", "c/z"))); assertTrue(u.folders.isEmpty())
        val gone = f.without { it == "a/x" }; assertTrue("one of the two is gone, so the other stands alone again", gone.folders.isEmpty() && "c/z" in gone.home) }
}
