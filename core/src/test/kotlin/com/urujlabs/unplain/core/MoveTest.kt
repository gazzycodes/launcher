package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test

class MoveTest {
    private val old = "com.uruj.launcher"; private fun app(n: Int) = "com.app$n/.Main#0"
    private val grid = ReadyLooks.ALL[0].pin("layout", Grid.LAYOUT).pin("cols", 5).pin("rows", 7)
    private val was = HomeState(look = grid, home = listOf(app(1), "folder:1", app(2), "$old/.Main#0", "gap:1"), folders = mapOf("folder:1" to Folder("Daily", listOf(app(3), app(4)))), hidden = setOf(app(5), "$old/.Main#0"), own = mapOf(app(1) to Own(label = "Mine")), saved = ReadyLooks.ALL.take(2), setupDone = true,
        board = listOf(BoardItem(12, 182, cols = 4, at = BoardItem.GRID), BoardItem(-3, 86, cols = 2, at = BoardItem.GRID, kind = "battery:battery:bar"), BoardItem(13, 240, cols = 2)), trims = mapOf("board:12" to Trim(font = 3), "clock" to Trim(text = 40)), nudges = mapOf("9/board:12" to Nudge(3, 4)),
        scenes = listOf(Scene("s1", "Work", ReadyLooks.ALL[4], home = listOf(app(2), "$old/.Main#0"))), prefs = Prefs(edgeItems = listOf(app(1), "$old/.Main#0", "tool:torch"), badgeOut = setOf("$old#0", "com.app2#0"), ring = true, lockHome = true)).seated()
    private val now = HomeState.read(HomeState.write(was))!!.arrived({ false }, setOf(old, "com.urujlabs.unplain"))

    @Test fun everythingButForeignWidgetsIsAsItWas() { assertEquals(was.look, now.look); assertEquals(listOf(app(1), "folder:1", app(2)), now.home.filter { !it.startsWith("gap:") }); assertEquals(was.folders, now.folders); assertEquals(was.own, now.own); assertEquals(was.saved, now.saved); assertEquals(was.trims, now.trims); assertTrue(now.prefs.lockHome && now.prefs.ring && now.setupDone)
        assertEquals(was.cells.filterKeys { old !in it }, now.cells.filterKeys { it in was.cells && old !in it }) }
    @Test fun aHomeScreenNeverShowsItself() { assertFalse(old in HomeState.write(now).replace("gap", "")); assertEquals(listOf(app(1), "tool:torch"), now.prefs.edgeItems); assertEquals(setOf("com.app2#0"), now.prefs.badgeOut) }
    @Test fun widgetsOfOtherAppsKeepTheirPlace() { assertEquals(listOf(12, 13), now.spots.map { it.id }); assertEquals(was.cells["board:12"], now.cells["board:12"]); assertEquals(listOf(BoardItem(-3, 86, cols = 2, at = BoardItem.GRID, kind = "battery:battery:bar")), now.board.filter { it.own }) }
    @Test fun aSpotIsFilledRightThere() { val n = now.refill(12, BoardItem(77, 100, cols = 1, from = "com.app1/.W")); val w = n.board.first(); assertEquals(BoardItem(77, 182, cols = 4, at = BoardItem.GRID, from = "com.app1/.W"), w); assertEquals(now.cells["board:12"], n.cells["board:77"]); assertNull(n.cells["board:12"]); assertEquals(Trim(font = 3), n.trims["board:77"]); assertEquals(Nudge(3, 4), n.nudges["9/board:77"]); assertEquals(now.board.map { it.at }, n.board.map { it.at }); assertEquals(n, n.seated())
        assertEquals("only a spot is filled", n, n.refill(77, BoardItem(5, 1))); val mine = now.refill(13, BoardItem(-9, 86, kind = "clock::")); assertTrue(mine.board.last().own) }
    @Test fun aWidgetThatIsHereStays() { val n = was.arrived({ it.id == 12 }, setOf(old)); assertEquals(listOf(13), n.spots.map { it.id }) }
    @Test fun twiceIsTheSame() = assertEquals(now, now.arrived({ false }, setOf(old, "com.urujlabs.unplain")))
    @Test fun aBackupCarriesThePicture() { val p = ByteArray(5000) { (it * 7).toByte() }; val t = Backup.write(was, p); val b = Backup.read(t)!!; assertArrayEquals(p, b.photo); assertEquals(was, b.state); assertEquals("an older build reads it, too", was, HomeState.read(t)); assertNull(Backup.read(HomeState.write(was))!!.photo); assertEquals(was, Backup.read(HomeState.write(was))!!.state) }
    @Test fun otherFilesAreTurnedAway() { for (t in listOf("", "hello", "[]", "{}", "{\"name\":\"x\"}", "{\"home\":5}", "{\"look\":", "null")) assertNull(t, Backup.read(t)); assertNotNull(Backup.read("{\"photo\":5,\"home\":[]}")) }
    @Test fun itSaysWhatCame() { val m = now.carried().toMap(); assertEquals("2 apps, 1 folder", m["Home"]); assertEquals("1 widget of Unplain's own", m["Widgets"]); assertEquals("1 app", m["Hidden"]); assertEquals("1 scene", m["Scenes"]); assertTrue("Ring on" in m.getValue("Ring, lights, panel, shade")) }
}
