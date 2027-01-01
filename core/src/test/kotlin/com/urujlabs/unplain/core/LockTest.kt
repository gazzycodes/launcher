package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class LockTest {
    private val apps = (1..12).map { "a$it/M" }
    private fun home(layout: Int, lock: Boolean = true) = HomeState(look = Look(60, 60, 60, 3).pin("layout", layout).pin("cols", 5).pin("rows", 7), home = apps, prefs = Prefs(lockHome = lock), scenes = listOf(Scene("s1", "Night", Look(10, 10, 10, 4).pin("layout", 0))), setupDone = true).seated()

    @Test fun secondsStayWithEveryLook() {
        val s = home(7).let { it.copy(look = it.look.pin("seconds", 1)) }
        for (k in ReadyLooks.ALL) assertEquals(1 as Any?, s.dress(k).look.pins["seconds"])
        for (t in Theme.ALL) assertEquals(1 as Any?, t.wear(s).look.pins["seconds"])
        assertEquals(1 as Any?, Setup.wear(s, Setup(ReadyLooks.ALL[1])).look.pins["seconds"])
        assertEquals(1 as Any?, s.taste.shuffle(s.look, Random(4)).pins["seconds"])
        assertNull(home(7).dress(ReadyLooks.ALL[1]).look.pins["seconds"])
    }
    @Test fun secondsAreTheSameInEveryScene() {
        val s = home(7); val on = s.edit("s1") { it.copy(look = it.look.pin("seconds", 1)) }
        assertEquals(1 as Any?, on.look.pins["seconds"]); assertEquals(1 as Any?, on.scenes[0].look.pins["seconds"]); assertEquals(s.look.pin("seconds", 1), on.look)
        val off = on.edit(null) { it.copy(look = it.look.pin("seconds", null)) }; assertNull(off.look.pins["seconds"]); assertNull(off.scenes[0].look.pins["seconds"])
    }
    @Test fun nothingMovesWhileLocked() {
        for (l in Engine.LAYOUTS.indices) { val s = home(l); fun held(f: (HomeState) -> HomeState) = assertNull("layout $l", s.locked(null, f))
            held { it.leave("a3/M") }; held { it.swap("a1/M", "a2/M") }; held { it.group("a1/M", "a2/M", "Two") }; held { it.trim("clock") { t -> t.copy(off = true) } }; held { it.copy(look = it.look.pin("layout", (l + 1) % 12)) }; held { it.copy(look = it.look.pin("date", if (it.look.pins["date"] == 0) 1 else 0)) }
            held { it.copy(board = it.board + BoardItem(-1, 120, at = if (l == Grid.LAYOUT) BoardItem.GRID else BoardItem.TOP, kind = "steps:x:")) }
            if (l == Grid.LAYOUT) { held { it.size("a1/M", 2, 2) }; held { it.copy(look = it.look.pin("cols", 6)) }; held { it.copy(look = it.look.pin("dock", 1)) }; held { it.arranged().place("a1/M", Cell(0, 2)) } } else { held { it.nudge(l, "a1/M", Nudge(40, 10)) }; held { it.stretch(l, "clock", Stretch(150, 100)) } } }
    }
    @Test fun styleStillChangesWhileLocked() {
        for (l in Engine.LAYOUTS.indices) { val s = home(l); val was = Engine.derive(s.look).layout
            for (f in listOf<(HomeState) -> HomeState>({ it.copy(look = it.look.dial('d', 120).dial('e', 3)) }, { it.dress(ReadyLooks.ALL[(l + 3) % 11]) }, { it.copy(look = it.taste.shuffle(it.look, Random(l))) }, { Theme.ALL[l].wear(it) }, { it.own("a1/M") { o -> o.copy(color = 2, size = 40) } }, { it.copy(look = it.look.pin("palette", 5).pin("seconds", 1)) }, { it.trim("clock") { t -> t.copy(font = 4) } })) {
                val n = s.locked(null, f)!!; assertNotEquals(s, n); assertEquals(was, Engine.derive(n.look).layout); assertFalse(s.moves(n)) } }
    }
    @Test fun aWholeSetupKeepsThePlacesOfALockedHome() {
        val s = home(Grid.LAYOUT).trim("batterybar") { it.copy(off = true) }; val give = Setup.of(HomeState(look = ReadyLooks.ALL[4].pin("seconds", 1), trims = mapOf("date" to Trim(font = 3, off = true)), nudges = mapOf("0/clock" to Nudge(50, 50))))
        val n = Setup.wear(s, give); assertFalse(s.moves(n)); assertEquals(3, n.trims["date"]?.font); assertTrue(n.prefs.lockHome); assertTrue(s.copy(prefs = Prefs()).moves(Setup.wear(s.copy(prefs = Prefs()), give)))
    }
    @Test fun aSceneKeepsItsOwnLock() { val s = home(7); assertNull(s.locked("s1") { it.leave("a1/M") }); val n = s.locked("s1") { it.copy(look = it.look.dial('e', 100)) }!!; assertEquals(0, Engine.derive(n.scenes[0].look).layout); assertEquals(s.look, n.look) }
}
