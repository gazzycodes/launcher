package com.uruj.launcher.core

import org.junit.Assert.*
import org.junit.Test

class StateTest {
    @Test fun `commands are understood`() {
        assertEquals(Command.Freeze("games", true), Commands.parse(" Freeze  Games ")); assertEquals(Command.Freeze("games", false), Commands.parse("unfreeze games"))
        assertEquals(Command.ClearCache("chrome"), Commands.parse("clear cache of chrome")); assertEquals(Command.Dial('d', 40), Commands.parse("more geek")); assertEquals(Command.Dial('e', -40), Commands.parse("less loud"))
        assertEquals(Command.Timer(300), Commands.parse("timer 5")); assertEquals(Command.Timer(90), Commands.parse("timer 1:30")); assertEquals(Command.Timer(5400), Commands.parse("timer 1h 30m")); assertEquals(Command.Timer(45), Commands.parse("timer 45 sec")); assertNull(Commands.parse("timer soon"))
        assertEquals(Command.Settings("wifi"), Commands.parse("wifi settings")); assertSame(Command.Grew, Commands.parse("what grew")); assertNull(Commands.parse("whatsapp")); assertNull(Commands.parse("freeze")); assertNull(Commands.parse(""))
        val k = Look(1, 2, 3, 4); assertEquals(Command.LoadCode(k), Commands.parse(ShareCode.encode(k)))
    }
    @Test fun `sums`() {
        mapOf("2+3*4" to "14", "(2+3)*4" to "20", "10/4" to "2.5", "12 x 7" to "84", "200*15%" to "30", "-3+5" to "2", "1,000/8" to "125", "0.1+0.2" to "0.3").forEach { (q, a) -> assertEquals(q, Command.Answer(a), Commands.parse(q)) }
        listOf("5/0", "2+", "(2", "42", "-", "+", "1..2+1", "((((((", "5%").forEach { assertTrue(it, Commands.parse(it) !is Command.Answer || it == "5%") }
        Commands.calc("(".repeat(5000) + "1+1"); Commands.calc("-".repeat(5000) + "1")
    }
    @Test fun `search finds what people mean`() {
        val a = listOf("WhatsApp", "Maps", "Google Maps", "YouTube Music", "Música", "Settings", "Google Play Store")
        assertEquals("WhatsApp", Search.rank(a, "wha", { it }).first()); assertEquals("Maps", Search.rank(a, "maps", { it }).first()); assertEquals("YouTube Music", Search.rank(a, "ym", { it }).first()); assertEquals("Música", Search.rank(a, "musi", { it }).first())
        assertEquals("Google Play Store", Search.rank(a, "gps", { it }).first()); assertEquals("WhatsApp", Search.rank(a, "whtsap", { it }).first()); assertTrue(Search.rank(a, "zzz", { it }).isEmpty()); assertEquals(a.size, Search.rank(a, " ", { it }).size)
    }
    @Test fun `scenes by time, day and state`() {
        val night = Scene("n", "Night", Look(1, 1, 1, 1), from = 22 * 60, to = 6 * 60, days = setOf(5)); fun m(min: Int, day: Int, c: Boolean = false) = Moment(min, day, c, false, true, null)
        assertTrue(Scenes.holds(night, m(23 * 60, 5))); assertTrue("Saturday 2 AM is still Friday night", Scenes.holds(night, m(120, 6))); assertFalse(Scenes.holds(night, m(120, 5))); assertFalse(Scenes.holds(night, m(12 * 60, 5)))
        val desk = Scene("d", "Desk", Look(1, 1, 1, 1), charging = true); val both = night.copy(id = "b", charging = true)
        assertEquals("b", Scenes.pick(listOf(night, desk, both), m(23 * 60, 5, true))!!.id); assertEquals("d", Scenes.pick(listOf(night, desk), m(12 * 60, 2, true))!!.id); assertNull(Scenes.pick(listOf(night, desk), m(12 * 60, 2)))
        assertFalse("a scene with no condition never starts itself", Scenes.holds(Scene("x", "X", Look(1, 1, 1, 1)), m(1, 1))); assertEquals(60, Scenes.nextCheck(listOf(night.copy(days = emptySet())), 21 * 60))
        assertTrue(Scenes.holds(night.copy(days = setOf(7)), m(60, 1)))
    }
    @Test fun `state is saved, read back, and survives damage`() {
        val s = HomeState(home = listOf("a", "folder:1"), folders = mapOf("folder:1" to Folder("Games", listOf("b", "c"))), own = mapOf("a" to Own(icon = 2)), saved = ReadyLooks.ALL)
        assertEquals(s, HomeState.read(HomeState.write(s))); assertNull(HomeState.read("{\"look\":")); assertNull(HomeState.read("")); assertNotNull(HomeState.read("{\"new_thing\":1}"))
        val odd = HomeState.read("""{"look":{"d":900,"e":-4,"s":3,"seed":-1,"pins":{"layout":99,"palette":63,"bad":1}}}""")!!; Engine.derive(odd.look); assertEquals(127, odd.look.d)
    }
    @Test fun `folders and removed apps`() {
        var s = HomeState(home = listOf("a", "b", "c", "d")); s = s.group("b", "a", "Folder"); assertEquals(listOf("folder:1", "c", "d"), s.home); s = s.group("c", "folder:1", ""); assertEquals(listOf("a", "b", "c"), s.folders["folder:1"]!!.apps)
        assertEquals(listOf("b", "d"), s.without { it == "a" || it == "c" }.home); assertEquals(listOf("d"), s.without { it in "abc" }.home); assertSame(s, s.without { false })
        assertEquals(listOf("d", "folder:1"), s.move("d", 0).home); assertEquals(s, s.group("d", "d", ""))
    }
}
