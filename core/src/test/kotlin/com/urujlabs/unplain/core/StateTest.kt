package com.urujlabs.unplain.core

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
        val spot = Place(22.5726, 88.3639, 20); val there = Scene("p", "P", Look(1, 1, 1, 1), place = spot); fun at(p: Place?) = Moment(1, 1, false, false, true, null, p)
        assertTrue(Scenes.holds(there, at(Place(22.5735, 88.3645, 30)))); assertFalse(Scenes.holds(there, at(Place(22.60, 88.3639, 30)))); assertFalse("unknown is not there", Scenes.holds(there, at(null))); assertEquals(111_195.0, Place(0.0, 0.0).metres(Place(1.0, 0.0)), 50.0)
    }
    @Test fun `state is saved, read back, and survives damage`() {
        val s = HomeState(home = listOf("a", "folder:1"), folders = mapOf("folder:1" to Folder("Games", listOf("b", "c"))), own = mapOf("a" to Own(icon = 2)), saved = ReadyLooks.ALL)
        assertEquals(s, HomeState.read(HomeState.write(s))); assertNull(HomeState.read("{\"look\":")); assertNull(HomeState.read("")); assertNotNull(HomeState.read("{\"new_thing\":1}"))
        val odd = HomeState.read("""{"look":{"d":900,"e":-4,"s":3,"seed":-1,"pins":{"layout":99,"palette":63,"bad":1}}}""")!!; Engine.derive(odd.look); assertEquals(127, odd.look.d)
    }
    @Test fun `moved pieces stay on the screen and in their own layout`() {
        val q = Engine.derive(ReadyLooks.ALL[0]); val a = Layouts.arrange(q, 400.0, 850.0, 8, 40.0, 60.0); val keys = List(8) { "k$it" }; var s = HomeState().nudge(9, "k2", Nudge(100, -50)).nudge(9, "clock", Nudge(5000, 5000)); assertEquals(2, s.nudges.size)
        val m = Layouts.moved(a, 9, keys, s.nudges, 400.0, 850.0); assertEquals(a.apps[2].x + 40, m.apps[2].x, .01); assertEquals(a.apps[2].y - 42.5, m.apps[2].y, .01); assertEquals(a.apps[1], m.apps[1]); assertTrue(m.clock.x <= 360 && m.clock.y <= 810)
        assertEquals("another layout keeps its places", a.apps[2], Layouts.moved(a, 3, keys, s.nudges, 400.0, 850.0).apps[2]); val was = s; s = s.nudge(9, "k2", null); assertEquals(1, s.nudges.size); assertEquals(was, s.with(was.style)); assertEquals(was, HomeState.read(HomeState.write(was)))
    }
    @Test fun `folders and removed apps`() {
        // the way it always was: the others move up
        var s = HomeState(home = listOf("a", "b", "c", "d"), prefs = Prefs(gaps = Prefs.CLOSE)); s = s.group("b", "a", "Folder"); assertEquals(listOf("folder:1", "c", "d"), s.home); s = s.group("c", "folder:1", ""); assertEquals(listOf("a", "b", "c"), s.folders["folder:1"]!!.apps)
        assertEquals(listOf("b", "d"), s.without { it == "a" || it == "c" }.home); assertEquals(listOf("d"), s.without { it in "abc" }.home); assertSame(s, s.without { false })
        assertEquals(listOf("d", "folder:1"), s.move("d", 0).home); assertEquals(s, s.group("d", "d", "")); assertEquals(listOf("a", "d", "b", "c"), s.unfold("folder:1").home); assertTrue(s.unfold("folder:1").folders.isEmpty())
        // the places stay
        s = HomeState(home = listOf("a", "b", "c", "d")); assertEquals(listOf("a", "gap:1", "c", "d"), s.leave("b").home); assertEquals(listOf("a", "gap:1", "gap:2", "d"), s.leave("b").leave("c").home); s = s.group("b", "a", "F"); assertEquals(listOf("folder:1", "gap:1", "c", "d"), s.home)
        assertEquals("a new app takes the free place", listOf("folder:1", "e", "c", "d"), s.add("e")!!.home); assertEquals(listOf("folder:1", "e", "c", "d", "f"), s.add("e")!!.add("f")!!.home); assertNull("home is full", s.add("e")!!.add("f", 4)); assertEquals(s, s.add("c"))
        assertEquals("from its old place into the gap", listOf("folder:1", "d", "c", "gap:2"), s.fill("gap:1", "d").home); assertEquals(listOf("folder:1", "gap:1", "gap:2", "d"), s.without { it == "c" }.home); assertEquals(listOf("gap:2", "gap:1", "c", "d"), s.without { it in "ab" }.home); assertEquals(listOf("b", "gap:1", "c", "d"), s.without { it == "a" }.home)
        assertEquals(listOf("folder:1", "c", "d"), s.leave("gap:1").home); assertEquals(listOf("d", "gap:1", "c", "folder:1"), s.swap("d", "folder:1").home); assertEquals(s, s.with(s.style)); assertEquals(listOf("folder:1", "c", "d"), s.arranged().home)
        val n = s.nudge(9, "c", Nudge(5, 6)); assertEquals("a moved place stays moved for whoever comes next", Nudge(5, 6), n.leave("c").nudges["9/gap:2"]); assertEquals(Nudge(5, 6), n.leave("c").fill("gap:2", "z").nudges["9/z"]); assertNull(n.leave("c").fill("gap:2", "z").nudges["9/gap:2"])
        assertEquals(listOf("gap:1", "b"), HomeState(home = listOf("a", "b")).hide("a", true).home)
    }
    @Test fun `changes made while a scene is on stay in the scene`() {
        val day = Look(9, 9, 9, 9); val dark = Look(1, 1, 1, 1); val s = HomeState(look = day, home = listOf("a", "b", "c"), scenes = listOf(Scene("n", "Night", dark), Scene("w", "Work", dark, home = listOf("c", "b"))))
        val n = s.edit("n") { it.copy(look = it.look.dial('d', 50)) }; assertEquals(day, n.look); assertEquals(50, n.scenes[0].look.d); assertEquals(1, n.scenes[1].look.d); assertEquals("without its own apps, home is shared", listOf("b", "c"), s.edit("n") { it.copy(home = it.home - "a") }.home)
        val w = s.edit("w") { it.group("b", "c", "F") }; assertEquals(listOf("folder:1", "gap:1"), w.scenes[1].home); assertEquals(s.home, w.home); assertEquals("a folder only a scene shows is kept", setOf("folder:1"), w.folders.keys); assertEquals(listOf("c", "gap:1", "gap:2"), w.without { it == "b" }.let { x -> x.scenes[1].home!! + x.home.filter { it.startsWith("gap") } }); assertTrue(w.without { it == "b" }.folders.isEmpty())
        assertEquals(s, s.edit("n") { it }); assertEquals(s.copy(home = listOf("a")), s.edit("gone") { it.copy(home = listOf("a")) }); assertEquals(dark, s.seen("w").look); assertSame(s, s.seen(null)); assertEquals(listOf("c", "gap:1"), s.hide("b", true).scenes[1].home); assertEquals(listOf("a", "gap:1", "c"), s.hide("b", true).home); assertEquals(s, n.with(s.style))
        assertEquals(listOf("10:00 PM to 6:00 AM", "6:00 AM to 9:00 AM", "10:00 AM to 6:00 PM, Monday to Friday", "Weekends", "While charging", "With headphones"), SceneIdeas.ALL.map { Scenes.words(it.make(day), false) }); assertEquals("00:05", Scenes.clock(5, true)); assertEquals("12:05 AM", Scenes.clock(5, false))
        SceneIdeas.ALL.forEach { val c = it.make(ReadyLooks.ALL[0]); assertTrue(it.name, c.hasTrigger); Engine.derive(c.look); assertEquals(c.look, ShareCode.decode(ShareCode.encode(c.look))) }
    }
}
