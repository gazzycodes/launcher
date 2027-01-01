package com.urujlabs.unplain

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.ui.Meet
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Sizing right on home, apps that show their news, and a home for people used to an ordinary one. */
@RunWith(AndroidJUnit4::class) class NineTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.urujlabs.unplain.data.Alerts"
    private fun arrange(k: String) { holdOn(spot(k)!!); tag("Move and resize").click(); tag("arrange bar"); Thread.sleep(700) }
    private fun post(x: String) { sh("am broadcast -n $them/com.urujlabs.unplain.Poster $x"); Thread.sleep(900) }
    private fun desc(p: String, ms: Long = 4000) = look(By.desc(Pattern.compile(p, Pattern.DOTALL)).pkg(pkg), ms)

    /** On the grid: the piece follows the finger while the others make room, before it is let go. */
    @Test fun a_sizing() {
        fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 12); val was = spots(); val cells = s.cells; val a = s.home[6]; arrange(a); shot("a-picked"); val r = spot(a)!!; val c0 = s.cells.getValue(a); val up = r.height() * 1.2f
        val f = Finger(r.right - 3f, r.bottom - 3f).to(r.right + r.width() * .5f, r.bottom + r.height() * .3f, 500); shot("a-between"); f.to(r.right + r.width() * 1.0f, r.bottom + up * .1f, 300); Thread.sleep(500); shot("a-while"); assertEquals("nothing is kept before the finger lifts", cells, s.cells); f.hold(100).up(); Thread.sleep(600); shot("a-wide"); val c1 = s.cells.getValue(a); assertEquals("two wide, one high", 2 to 1, c1.w to c1.h); assertTrue("still there, ready for more", has("arrange bar")); apart("a wider one")
        tag("Undo").click(); Thread.sleep(600); assertEquals("one drag is one undo", cells, s.cells)
        // moving: the place it left and the one it goes to show while it floats
        val z = spot(a)!!; val g = Finger(z.exactCenterX(), z.exactCenterY()).to(z.exactCenterX() + z.width() * .4f, z.exactCenterY() - z.height() * .6f, 400); shot("a-moving"); g.to(z.exactCenterX(), z.exactCenterY() - z.height(), 300).hold(100).up(); Thread.sleep(600); shot("a-moved"); assertEquals(c0.y - 1, s.cells.getValue(a).y); tag("Undo").click(); Thread.sleep(500)
        tap(spot(s.home[2])!!); tag("Remove").click(); Thread.sleep(700); shot("a-removed"); assertTrue(s.home[2].startsWith(HomeState.GAP)); tag("Undo").click(); Thread.sleep(500); tag("Style it").click(); Thread.sleep(700); shot("a-style"); dev.pressBack(); Thread.sleep(500); assertTrue("back is where it came from", has("arrange bar")); tag("Done").click(); Thread.sleep(600); stay("after sizing", was); clean("after sizing")
        // held and dropped at the top: off home
        val k = s.home[1]; val q = spot(k)!!; val d = Finger(q.exactCenterX(), q.exactCenterY()); Thread.sleep(900); d.to(w / 2, h * .3f, 400).to(w / 2, h * .06f, 300); shot("a-bin"); d.hold(150).up(); Thread.sleep(700); assertFalse("dropped at the top", k in s.home); ui { store.undo() }; Thread.sleep(500); stay("undo after the drop", was)
    }
    /** In the messy looks: an icon pulled wide becomes a tile, nothing ends up on something else, and it stops where home is full. */
    @Test fun b_sizingFree() {
        for (n in listOf(0, 1, 5, 6, 7)) { fresh(ReadyLooks.ALL[n], 10); val l = Engine.derive(s.look).layout; val list = spots(); if (list.size < 4) continue; val a = list.keys.elementAt(1); arrange(a); val r = spot(a)!!; val x = Finger(r.right - 3f, r.exactCenterY()); x.to(r.right + r.width() * .5f, r.exactCenterY(), 500); shot("b-$l-while"); x.hold(100).up(); Thread.sleep(700); shot("b-$l-wide"); val st = s.stretch["$l/$a"]
            if (l !in intArrayOf(0, 3, 10)) { assertTrue("$l: pulled wide, it is $st", st != null && st.w > st.h); val y = spot(a)!!; assertTrue("$l: wider on screen", y.width() > r.width() * 1.2f); apart("look $l, one pulled wide"); val e = Finger(y.right - 3f, y.bottom - 3f).to(y.right + w * .6f, y.bottom + h * .3f, 900); shot("b-$l-far"); e.hold(100).up(); Thread.sleep(700); apart("look $l, pulled as far as it goes"); repeat(2) { if (s.stretch["$l/$a"] != null) { tag("Undo").click(); Thread.sleep(400) } }; assertNull("$l: undone", s.stretch["$l/$a"]) }
            tag("Done").click(); Thread.sleep(500); stay("look $l after undo", list) }
    }
    /** A large app says what is new in it, and its buttons work. */
    @Test fun c_grow() {
        try { if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("cmd notification allow_listener $listener"); post("--ez front true"); post("--ez clear true"); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 6); val end = System.currentTimeMillis() + 9000; while (app.desk.apps.all.value!!.none { it.name == "Some tunes" } && System.currentTimeMillis() < end) Thread.sleep(300)
            val key = app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key; ui { store.change { it.add(key, 40)!! } }; Thread.sleep(900); post("--ez page true"); shot("c-small"); assertNull("small ones keep quiet", desc(".*Secret words.*", 700))
            arrange(key); val r = spot(key)!!; val c = s.cells.getValue(key); val dx = if (c.x + 3 <= 5) 1 else -1; if (dx < 0) { ui { store.change { it.place(key, Cell(1, c.y)) } }; Thread.sleep(600) }; val z = spot(key)!!; Finger(z.right - 3f, z.exactCenterY()).to(z.right + z.width() * 2f, z.exactCenterY(), 700).hold(100).up(); Thread.sleep(700); shot("c-asks"); assertEquals(3, s.cells.getValue(key).w)
            tag("news ask"); assertNull("not before the answer", desc(".*Secret words.*", 500)); tag("Show it").click(); Thread.sleep(700); assertTrue(s.prefs.grow); tag("Done").click(); val w1 = desc("Some tunes: .*Secret words.*"); shot("c-says"); assertNotNull("it says what is new", w1); w1!!.click(); assertNotNull("a tap on the words opens that message", look(By.text("page opened").pkg(them), 6000)); button(); clean("after a message was opened"); Thread.sleep(500); assertNull("and it is quiet again", desc("Some tunes: .*Secret words.*", 600)); shot("c-quiet")
            // larger, though it sits at the very bottom, with a button to answer
            ui { store.change { it.size(key, 3, 2) } }; assertEquals(2, s.cells.getValue(key).h); post("--ez reply true"); Thread.sleep(600); shot("c-panel"); val b = desc("Answer, Some tunes"); assertNotNull("a button to answer", b); b!!.click(); tag("Answer"); keysUp("the answer"); shot("c-answer"); tag("Answer").text = "On my way"; Thread.sleep(300); tag("Send").click(); Thread.sleep(1500); shot("c-answered"); assertNotNull("the app got it", desc("Some tunes: .*said On my way.*")); clean("after an answer")
            // a chat with several lines, and three at once
            post("--ez chat true"); Thread.sleep(500); shot("c-chat"); assertNotNull(desc(".*bringing coffee.*")); post("--ez clear true"); for (i in 1..3) post("--ei id $i"); shot("c-three"); post("--ez clear true"); Thread.sleep(500)
            // what plays
            for (how in listOf("page", "note")) { sh("am start -W -f 0x10008000 -n $them/com.urujlabs.unplain.Typer --es as player-$how"); Thread.sleep(1200); button(); Thread.sleep(900); val t = desc("Some tunes: A tune Somebody"); shot("c-song-$how"); assertNotNull("the song is on it", t); assertNotNull("with its buttons", desc("Pause, Some tunes")); desc("Pause, Some tunes")!!.click(); Thread.sleep(900); assertNotNull("paused", desc("Play, Some tunes")); shot("c-paused"); val on = desc("Some tunes: A tune Somebody")!!; val at = on.visibleBounds; ui { say("tapping the song at $at, playing ${app.desk.playing?.title}, home finds ${find(act().window.decorView)!!.find(at.exactCenterX(), at.exactCenterY()).let { h -> h.javaClass.simpleName + ((h as? com.urujlabs.unplain.ui.Hit.NewsHit)?.act ?: "") }}") }; on.click(); Thread.sleep(1500); shot("c-player-$how"); say("in front: $front"); assertNotNull("a tap on the song opens the player, $how", look(By.text(Pattern.compile("page (opened|player.*)") /* the player's own page may still be open, and then that one comes to the front */).pkg(them), 6000)); button() }
            // switched off for this one app
            arrange(key); tag("News on it").click(); Thread.sleep(600); shot("c-off"); tag("Done").click(); assertNull("quiet once it is off", desc("Some tunes: A tune Somebody", 700)); clean("news off")
            // a free look
            ui { store.change { it.own(key) { o -> o.copy(live = null) }.copy(look = ReadyLooks.ALL[1]) } }; val l = Engine.derive(s.look).layout; ui { store.change { it.copy(home = listOf(it.home[0], key) + (it.home - key).drop(1)).stretch(l, key, Stretch(260, 160, true)) } }; Thread.sleep(900); shot("c-free"); assertNotNull("in a free look, too", desc("Some tunes: A tune Somebody"))
        } finally { post("--ez clear true"); post("--ez front false"); sh("am force-stop $them"); sh("cmd notification disallow_listener $listener") }
    }
    /** For someone used to an ordinary home: from the first question to moving things. */
    @Test fun d_familiar() {
        ready(ReadyLooks.ALL[2]); val apps = app.desk.apps.all.value!!.filter { it.main }.map { it.key }.take(16); ui { Meet.quiet = false; store.update { HomeState(home = apps, prefs = Prefs(met = setOf("pay", "ring"))) }; act().recreate() }; Thread.sleep(2500)
        tag("start", 9000); shot("d-start"); tag("What I'm used to").click(); Thread.sleep(1200); shot("d-familiar"); tag("Go on").click(); tag("Done"); shot("d-setup"); tag("Done").click(); tag("guide"); tag("Skip").click(); Thread.sleep(700); dev.pressBack(); Thread.sleep(700); button(); Thread.sleep(700); shot("d-home"); ui { Meet.quiet = true }
        assertTrue(s.setupDone); assertEquals(1, s.look.pins["dock"]); assertEquals("a full dock", 5, s.cells.filterKeys { Grid.isApp(it) }.values.count { it.y == 6 }); assertEquals("all of them are there", 16, s.cells.keys.count { Grid.isApp(it) }); apart("a familiar home"); val was = spots(); assertEquals(16, was.size)
        val e = (2..5).firstNotNullOf { y -> (0..4).map { Cell(it, y) }.firstOrNull { c -> s.cells.values.none { it.hits(c) } } }; val f = Finger(w * (e.x + .5f) / 5, was.values.minOf { it.top } - 30f); Thread.sleep(1000); f.up(); tag("arrange bar"); Thread.sleep(500); shot("d-held"); tag("Add a widget").click(); Thread.sleep(900); shot("d-widgets"); look(By.res(Pattern.compile("own .*")), 4000)!!.click(); Thread.sleep(1500); shot("d-widget"); assertEquals(1, s.board.size); button(); Thread.sleep(600); shot("d-with-widget"); stay("a widget came", was)
        Finger(w / 2, h * .8f).to(w / 2, h * .3f, 140).up(); assertTrue("up for all apps", has("app list")); button(); Thread.sleep(600); assertTrue("home again", atHome())
        // the same from Explore, for someone who has a home already
        fresh(ReadyLooks.ALL[0], 9); val n0 = s.look; list(); tag("Settings").click(); reach("Explore").click(); tag("explore"); reach("open familiar", far = true).click(); Thread.sleep(900); shot("d-from-explore"); assertEquals(1, s.look.pins["dock"]); assertTrue(s.unseated.isEmpty()); ui { store.undo() }; assertEquals("undo brings it all back", n0, s.look)
    }
}
