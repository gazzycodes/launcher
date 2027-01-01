package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test

class ListsTest {
    private val names = ("1xBet Aadhaar AccuBattery Ampère Basecamp Blinkit Calculator Calendar Camera Chrome Clock Contacts Drive Files Gmail Keep Maps Messages Phone Photos Play Settings Spotify WhatsApp YouTube Zoom").split(' ')
    @Test fun everyLookShowsEveryAppOnceInOrder() {
        for (l in 0..10) for (d in listOf(10, 70, 125)) for (n in listOf(0, 1, 4, 7, names.size)) for (w in listOf(320.0, 411.0, 840.0)) { val q = Engine.derive(Look(d, 60, 60, 7, mapOf("layout" to l)))
            val r = Lists.rows(q, w, names.take(n), List(n) { (it % 5).toDouble() }); assertEquals("layout $l", (0 until n).toList(), r.flatMap { x -> x.apps.map { it.first } })
            for (x in r) { assertTrue(x.h > 0); for ((_, s) in x.apps) { assertTrue("layout $l fits: $s", s.x >= -.5 && s.x + s.w <= w + .5 && s.y >= -.5 && s.y + s.h <= x.tall + 24); assertNotNull("layout $l names every app", s.name) } } }
    }
    @Test fun appsAreBigEnoughToPress() { for (l in 0..10) { val q = Engine.derive(Look(126, 60, 60, 7, mapOf("layout" to l))); Lists.rows(q, 360.0, names, names.map { 0.0 }).flatMap { it.apps }.forEach { (_, s) -> assertTrue("layout $l: ${s.w} by ${s.h}", s.w >= 40 && s.h >= 40) } } }
    @Test fun widgetsPackWithoutTouching() {
        val a = listOf(BoardItem(1, 100, cols = 2), BoardItem(2, 200, cols = 2), BoardItem(3, 80, cols = 2), BoardItem(4, 60), BoardItem(5, 90, cols = 1)); val s = Shelf.place(a); assertEquals(listOf(0, 2, 0, 0, 0), s.map { it.col }); assertEquals(110, s[2].y); assertEquals(210, s[3].y)
        for (x in s) for (y in s) if (x !== y) assertFalse(x.col < y.col + y.item.cols && y.col < x.col + x.item.cols && x.y < y.y + y.item.height && y.y < x.y + x.item.height)
    }
    @Test fun firstSizes() { assertEquals(4 to 182, Shelf.size(4, 1, 250, 40, true)); assertEquals(2 to 182, Shelf.size(2, 2, 110, 110, true)); assertEquals(4 to 182, Shelf.size(0, 0, 250, 110, true)); assertEquals(1 to 86, Shelf.size(0, 0, 40, 40, false)) }
    @Test fun oldSetupsStillLoad() { val s = HomeState.read("""{"board":[{"id":7,"height":120}],"prefs":{"navButtons":false}}""")!!; assertEquals(BoardItem(7, 120), s.board[0]); assertEquals(4, s.board[0].cols); assertEquals(2, s.prefs.badges); assertEquals(false, s.prefs.navButtons) }
}
