package com.urujlabs.unplain

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.data.Alerts
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Seconds that stay, a home that can be locked, a panel that waits for a tap, a card on which everything opens, and settings that can be found. */
@RunWith(AndroidJUnit4::class) class ElevenTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.urujlabs.unplain.data.Alerts"
    private fun post(x: String) { sh("am broadcast -n $them/com.urujlabs.unplain.Poster $x"); Thread.sleep(900) }
    private fun desc(p: String, ms: Long = 4000) = look(By.desc(Pattern.compile(p, Pattern.DOTALL)).pkg(pkg), ms)
    private val secs get() = s.look.pins["seconds"]
    private fun check(ok: Boolean, why: String) { if (!ok) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(40)); wrong += why } }
    private fun drawn(ms: Long): Int { sh("dumpsys gfxinfo $pkg reset"); Thread.sleep(ms); return sh("dumpsys gfxinfo $pkg").lines().first { "Total frames rendered" in it }.filter { it.isDigit() }.toInt() }

    @Test fun a_secondsStay() {
        fresh(ReadyLooks.ALL[6]); edit("Clock"); reach("Seconds").click(); Thread.sleep(400); assertEquals(1, secs); done()
        // by every way to another look
        tag("Style").click(); Thread.sleep(900); for (n in 1..3) { row("Ready look $n", "Ready look 1").click(); Thread.sleep(900); check(secs == 1, "seconds are gone after ready look $n") }; shot("a-look"); tag("Shuffle").click(); Thread.sleep(700); check(secs == 1, "seconds are gone after a shuffle"); tag("Finished sets").click(); tag("gallery"); Thread.sleep(900); tag("set Carbon").click(); Thread.sleep(900); check(secs == 1, "seconds are gone after a finished set"); done()
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Minis.SCHEME + ShareCode.encode(ReadyLooks.ALL[7]))).setPackage(pkg).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); tag("Load it").click(); Thread.sleep(900); assertEquals(ReadyLooks.ALL[7].pins["layout"], s.look.pins["layout"]); check(secs == 1, "seconds are gone after a code"); home()
        // in battery saver, too, and once a second at most
        look(ReadyLooks.ALL[4].pin("seconds", 1)); Thread.sleep(1500); sh("dumpsys battery unplug"); sh("cmd power set-mode 1"); sh("settings put global low_power 1"); Thread.sleep(2500); val saves = (ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode; val n = (1..2).minOf { drawn(6000) }; say("battery saver $saves: $n pictures in 6 s"); check(n in 3..14, "seconds in battery saver: $n pictures in 6 s"); shot("a-saver"); sh("cmd power set-mode 0"); sh("settings put global low_power 0"); sh("dumpsys battery reset"); Thread.sleep(1200)
        // switched off while a scene is on, it is off afterwards as well, and the page says whose look this is
        ui { store.change { it.copy(scenes = listOf(Scene("s1", "Evening", ReadyLooks.ALL[0].pin("seconds", 1)))) }; app.desk.wear("s1") }; Thread.sleep(1200); edit("Clock"); Thread.sleep(500); shot("a-scene"); check(look(By.text(Pattern.compile(".*the scene Evening")), 2000) != null, "the clock's page doesn't say that a scene is on"); reach("Seconds").click(); Thread.sleep(500); done(); ui { app.desk.wear(null) }; Thread.sleep(900); check(secs == null, "seconds switched off in a scene come back after it")
        // and from the search in settings
        list(); tag("Settings").click(); tag("Find a setting").click(); keysUp("settings"); tag("Find a setting").text = "seconds"; Thread.sleep(700); shot("a-search"); tag("Seconds in the clock").click(); Thread.sleep(500); check(secs == 1, "the switch in the search doesn't work"); dev.pressBack(); Thread.sleep(500); if (!has("Explore", 800)) dev.pressBack(); check(has("Explore"), "back doesn't leave the search"); done(); shot("a-on"); button(); remember(); clean("after the seconds")
    }

    /** The bar that says home is locked, and that nothing happened. */
    private fun asked(why: String, was: HomeState) { val b = has("lock ask", 2500); if (!b) { check(false, "$why: nothing says that home is locked"); return }; if (was.moves(s)) wrong += "$why: something moved on a locked home" }
    private fun no() { look(By.res("Keep it locked"), 1500)?.click(); Thread.sleep(500) }
    private fun lockOn() { ui { store.update { it.copy(prefs = it.prefs.copy(lockHome = true)) } }; Thread.sleep(500) }
    private fun drag(k: String, dx: Float, dy: Float, hold: Boolean) { val r = spot(k)!!; val f = Finger(r.exactCenterX(), r.exactCenterY()); if (hold) Thread.sleep(900); f.to(r.exactCenterX() + dx, r.exactCenterY() + dy, 400).up() }
    @Test fun b_lock() {
        for (tidy in listOf(true, false)) { val k = if (tidy) ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1) else ReadyLooks.ALL[6]; val n = if (tidy) "grid" else "free"; fresh(k, 8)
            // switched on beside the grid sizes
            edit("Layout"); Thread.sleep(900); reach("Lock home").click(); Thread.sleep(600); shot("b-$n-layout"); assertTrue(s.prefs.lockHome); done(); val was = s; val at = spots(); val a = was.home[1]
            drag(a, 0f, -h * .2f, true); asked("$n: a drag", was); shot("b-$n-drag"); no(); assertTrue(atHome())
            holdOn(at.getValue(a)); Thread.sleep(300); shot("b-$n-menu"); tag("Take off home").click(); asked("$n: take off", was); no()
            holdOn(at.getValue(a)); tag("Move and resize").click(); asked("$n: move and resize", was); no(); check(atHome(), "$n: move and resize opened on a locked home")
            // while styling: a piece can be picked and coloured, not moved
            edit(); drag(a, 60f, -90f, false); asked("$n: a drag while styling", was); no(); tap(spot(a)!!); check(has("Undo", 1500), "$n: a piece can't be styled on a locked home"); done()
            edit("Layout"); Thread.sleep(700); if (tidy) { row("grid 6 x 6", "Dock").click(); asked("a finer grid", was); shot("b-size"); no(); row("Dock", "grid 6 x 6"); tag("Dock").click(); asked("the dock", was); no() } else { tag("Tidy grid").click(); asked("another layout", was); no() }; done()
            // looks still change, and keep everything where it is
            tag("Style").click(); Thread.sleep(700); tag("Shuffle").click(); Thread.sleep(700); check(!was.moves(s) && s.look != was.look, "$n: a shuffle on a locked home"); row("Ready look 3", "Ready look 1").click(); Thread.sleep(900); check(!was.moves(s), "$n: another look moves a locked home"); shot("b-$n-look"); done(); stay("$n: after other looks", if (tidy) at else spots())
            // from the list of apps
            val new = app.desk.apps.all.value!!.first { it.main && it.key !in s.home && it.key !in s.hidden }; list(); tag("App or command").click(); keysUp("list"); tag("App or command").text = new.name; Thread.sleep(1800); holdOn(tag("app ${new.name}").visibleBounds); tag("Put on home").click(); asked("$n: a new app", was); tag("Just this once").click(); Thread.sleep(900); home(); check(new.key in s.home, "$n: just this once doesn't put it there"); check(s.prefs.lockHome && !app.desk.once.value, "$n: just this once leaves it unlocked")
            holdOn(spot(a)!!); tag("Take off home").click(); asked("$n: locked again", s); shot("b-$n-ask"); tag("Unlock").click(); Thread.sleep(900); check(!s.prefs.lockHome && a !in s.home, "$n: unlock goes on with what was asked: ${s.prefs.lockHome}")
            // undo, and a gap that is pressed
            ui { store.undo() }; lockOn(); if (tidy) { ui { store.update { it.leave(it.home[3]) } }; Thread.sleep(700); val c = s; box()?.click() ?: check(false, "no box to press"); Thread.sleep(500); asked("a + box", c); no() }
            // the lock in the hold menu
            val b = s.home.first { !it.startsWith(HomeState.GAP) }; holdOn(spot(b)!!); tag("Unlock home").click(); Thread.sleep(600); assertFalse(s.prefs.lockHome); val x = s; val to = spot(s.home.filter { !it.startsWith(HomeState.GAP) }[2])!!.let { r -> spot(b)!!.let { o -> r.exactCenterX() - o.exactCenterX() to r.exactCenterY() - o.exactCenterY() } }; drag(b, to.first, to.second, true); Thread.sleep(700); check(x.moves(s), "$n: unlocked, a drag moves it"); home() }
        // move and resize, with its own lock, and just this once for a whole go
        fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT), 8); val a = s.home[0]; holdOn(spot(a)!!); tag("Move and resize").click(); tag("arrange bar"); Thread.sleep(500); dev.pressBack(); Thread.sleep(400); ui { store.update { it.copy(prefs = it.prefs.copy(gestures = it.prefs.gestures + ("hold" to "arrange"))) } }; val free = Rect((w * .4f).toInt(), (h * .42f).toInt(), (w * .6f).toInt(), (h * .46f).toInt()); holdOn(free); tag("arrange bar"); shot("b-bar"); tag("Lock home").click(); Thread.sleep(700); assertTrue("the lock ends it", s.prefs.lockHome && atHome()); holdOn(free); asked("holding an empty spot", s); tag("Just this once").click(); tag("arrange bar"); val was = s; drag(a, 0f, -h * .2f, false); Thread.sleep(600); check(was.moves(s), "just this once lets things move"); tag("Done").click(); Thread.sleep(700); check(s.prefs.lockHome && !app.desk.once.value, "locked again once it is done"); shot("b-end")
        // a widget, a whole other setup and the guide
        ui { store.update { it.copy(board = it.board + BoardItem(-1, 120, 2 == 3, 2, BoardItem.GRID, "battery:battery:bar")) } }; Thread.sleep(600); val c = s; ui { store.change { Setup.wear(it, Setup.of(HomeState(look = ReadyLooks.ALL[4], prefs = Prefs(ring = false)))) } }; Thread.sleep(700); check(!c.moves(s), "a whole setup moves a locked home"); ui { store.undo() }
        list(); tag("Settings").click(); Thread.sleep(500); shot("b-settings"); tag("Lock home").click(); Thread.sleep(500); assertFalse(s.prefs.lockHome); reach("Guide").click(); tag("guide"); repeat(4) { tag("Next").click(); Thread.sleep(900) }; tag("Lock home").click(); Thread.sleep(500); shot("b-guide"); assertTrue(s.prefs.lockHome); button(); Thread.sleep(600)
        list(); tag("App or command").click(); keysUp("list"); tag("App or command").text = "lock home"; Thread.sleep(800); shot("b-command"); tag("offer Lock home").click(); Thread.sleep(700); check(!s.prefs.lockHome, "the command bar's lock"); button(); remember(); clean("after the lock")
    }

    private fun over(on: Boolean) { sh("appops set $pkg SYSTEM_ALERT_WINDOW ${if (on) "allow" else "deny"}"); Thread.sleep(500); ui { Above.check(ctx) }; Thread.sleep(900) }
    @Test fun c_edgePanel() {
        try { fresh(ReadyLooks.ALL[6]); val tools = listOf("tool:torch", "tool:sound", "tool:home"); val some = app.desk.apps.all.value!!.filter { it.main && it.pkg != pkg && it.pkg != them && !it.frozen }.sortedBy { if ("settings" in it.pkg || "deskclock" in it.pkg || "contacts" in it.pkg) 0 else 1 }.take(4); ui { store.update { it.copy(prefs = it.prefs.copy(edge = true, edgeAt = 50, edgeItems = some.map { x -> x.key } + tools)) } }; over(true)
            val y = h / 2
            fun pull(dy: Float, to: Float = 120f): Finger { return Finger(w - 5, y - 40).to(w - 40 * d, y - 40, 120).to(w - to * d, y + dy, 260) }
            fun open(): Boolean { return "edge panel" in left() }
            // pulled out at any slant, it stays and opens nothing
            for (dy in listOf(-40f, 90f, -260f, 320f)) { pull(dy).up(); Thread.sleep(500); check(open() && atHome() && front == pkg, "pulled out at a slant of $dy it doesn't stay: ${left()} $front"); if (dy == 90f) shot("c-open"); Finger(w * .2f, h * .8f).up(); Thread.sleep(500); check(!open(), "a tap beside it doesn't close it") }
            // a push back closes it, and so does home
            pull(0f).up(); Thread.sleep(400); Finger(w - 60 * d, y).to(w - 4, y + 10, 200).up(); check(!open() && front == pkg, "a push back to the edge doesn't close it"); pull(0f).up(); Thread.sleep(300); button(); check(!open(), "home doesn't close it")
            // each item says its name, and a tap opens that one
            for (a in some.take(3)) { pull(60f).up(); Thread.sleep(500); val name = app.desk.app(a.key)!!.name; look(By.desc(name).pkg(pkg), 2500); val at = dev.findObjects(By.desc(name).pkg(pkg)).map { it.visibleBounds }.filter { it.left > w * .7f }.maxByOrNull { it.left }; if (at == null) { check(false, "$name isn't in the panel for those who can't see it"); button(); continue }; dev.click(at.centerX(), at.centerY()); val end = System.currentTimeMillis() + 6000; while (front == pkg && System.currentTimeMillis() < end) Thread.sleep(150); check(front == a.pkg || front != pkg, "a tap on $name opens it: $front"); check(!open(), "the panel stays behind $name"); button(); Thread.sleep(1500) }
            // starting on one and leaving it opens nothing
            pull(60f).up(); Thread.sleep(400); val b = left(); Finger(w - 60 * d, y).to(w - 60 * d, y - 130 * d, 300).up(); check(front == pkg && open(), "sliding over the open panel opens something: $front $b"); button()
            // the quick way, for those who like it
            list(); tag("Settings").click(); tag("Over other apps").click(); reach("Apps, tools and place").click(); Thread.sleep(500); reach("Slide, let go").click(); Thread.sleep(400); shot("c-page"); assertTrue(s.prefs.edgeSlide); button(); Thread.sleep(500); pull(0f, 60f).up(); check(open() && front == pkg, "a plain pull still leaves it open"); button()
            val g = Finger(w - 5, y).to(w - 60 * d, y, 200); Thread.sleep(400); g.to(w - 60 * d, y - 110 * d, 400); Thread.sleep(200); shot("c-slide"); g.up(); val end = System.currentTimeMillis() + 5000; while (front == pkg && System.currentTimeMillis() < end) Thread.sleep(150); check(front != pkg, "sliding to an app and letting go opens it"); button(); button(); remember(); clean("after the edge panel")
        } finally { over(false) }
    }

    /** Whether something else came to the front. */
    private fun leaves(why: String, f: () -> Unit) { f(); val end = System.currentTimeMillis() + 7000; while (front == pkg && System.currentTimeMillis() < end) Thread.sleep(150); Thread.sleep(700); shot("d-" + why.filter { it.isLetterOrDigit() }); say("$why: $front"); check(front != pkg && front?.contains("systemui") != true, "$why opens nothing: $front"); if ("ring card" in left()) check(false, "$why: the card stays open"); button(); Thread.sleep(600) }
    @Test fun d_theCard() { Assume.assumeTrue(sdk >= 34); val hole = "com.android.internal.display.cutout.emulation.hole"
        try { post("--ez front true"); sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("cmd notification allow_listener $listener"); sh("cmd overlay enable $hole"); Thread.sleep(2500); fresh(ReadyLooks.ALL[6]); ui { store.update { it.copy(prefs = it.prefs.copy(ring = true)) } }; over(true); Thread.sleep(1200)
            fun open() { val u = Over.spotAt(app, Over.hole(app)!!); dev.click(u.centerX(), u.centerY()); Thread.sleep(900) }
            post("--ez clear true"); sh("cmd notification cancel_all"); ctx.startActivity(android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM).putExtra(android.provider.AlarmClock.EXTRA_HOUR, 6).putExtra(android.provider.AlarmClock.EXTRA_MINUTES, 45).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(2500); button()
            open(); shot("d-quiet"); check(desc("Battery \\d+%.*") != null, "the battery isn't on the card"); leaves("the battery") { desc("Battery \\d+%.*")!!.click() }
            if (ctx.getSystemService(android.app.AlarmManager::class.java)!!.nextAlarmClock != null) { open(); val a = desc("Next alarm .*"); if (a == null) check(false, "the alarm isn't on the card") else leaves("the alarm") { a.click() } } else say("no alarm could be set here")
            // what waits comes in while it is open, and opens itself
            open(); post("--ez page true --ez quiet true"); sh("cmd notification post -t 'Another' other 'Something else'"); Thread.sleep(1500); shot("d-waits"); val m = desc("(?!Playing|Nothing).*, \\d+ waiting", 5000); if (m == null) { check(false, "a new notification doesn't come in on the open card"); button() } else { check(look(By.desc(Pattern.compile(".*Secret.*")).pkg(pkg), 600) == null, "the card says what it wasn't asked to say"); button()
                val mine = app.desk.apps.all.value!!.firstOrNull { it.pkg == them }?.name ?: ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(them, 0)).toString(); open(); val o = desc(Pattern.quote(mine) + ", \\d+ waiting"); if (o == null) check(false, "$mine isn't on the card") else { leaves("a notification") { o.click() }; check(Alerts.waiting(false).none { it.pkg == them }, "an opened notification still waits") } }
            // with words, for those who want them
            list(); tag("Settings").click(); tag("Over other apps").click(); reach("Change the ring").click(); Thread.sleep(500); reach("What notifications say").click(); Thread.sleep(500); shot("d-page"); assertTrue(s.prefs.ringWords); button(); post("--ez page true --ez quiet true"); for (n in 1..3) sh("cmd notification post -t 'Title $n' t$n 'Words $n'"); Thread.sleep(700); open(); shot("d-words"); check(desc("Secret name, Secret words, 1 waiting") != null, "the words aren't there though they were asked for"); button(); post("--ez clear true")
            // long words, large text and the other looks
            for ((i, l) in listOf(0, 3, 4, 8, 10).withIndex()) { look(ReadyLooks.ALL[l]); post("--ez quiet true --es say ${if (i % 2 == 0) "short" else "a_very_long_line_that_goes_on_and_on_and_would_never_fit_on_one_line_of_a_phone"}"); Thread.sleep(400); open(); shot("d-look-$l"); button() }
            // over an app, a tap beside it closes it, a pull down brings the notifications
            open("other"); open(); check("ring card" in left(), "it opens over an app"); dev.click(dev.displayWidth / 2, dev.displayHeight * 3 / 4); Thread.sleep(600); check(left().isEmpty(), "a tap beside it closes it"); button()
        } finally { post("--ez clear true"); post("--ez front false"); sh("cmd notification disallow_listener $listener"); over(false); sh("cmd overlay disable $hole"); Thread.sleep(2000) }
    }
    @Test fun e_everythingOpensSomething() {
        fresh(ReadyLooks.ALL[0]); for (what in listOf("battery", "storage", "memory", "net", "temp", "alarms", "alarm")) { ui { check(app.desk.visit(what), "$what has nothing to open") }; val end = System.currentTimeMillis() + 7000; while (front == pkg && System.currentTimeMillis() < end) Thread.sleep(150); say("$what opens $front"); check(front != pkg, "$what opens nothing"); button(); Thread.sleep(500) }
        // every piece of every look answers a tap on home
        for (l in listOf(0, 2, 6, 8, 4)) { look(ReadyLooks.ALL[l]); Thread.sleep(700); val ids = ArrayList<Pair<String, Rect>>(); ui { val v = find(act().window.decorView)!!; for (x in v.hits()) if (x is com.urujlabs.unplain.ui.Hit.WidgetHit) { val r = Rect(); x.box.roundOut(r); ids += (x.slot.type + ":" + x.what) to r } }
            for ((id, r) in ids.distinctBy { it.first }) { val b = small(); dev.click(r.centerX(), r.centerY()); Thread.sleep(1600); if (front == pkg && atHome() && small().sameAs(b) && !id.endsWith("steps")) { check(false, "look $l: a tap on $id does nothing") }; if (front != pkg || !atHome()) { button(); Thread.sleep(300) } } }
        // the search in settings: every result leads somewhere
        for (f in Finds.ALL.filter { !it.flip && it.page !in setOf("power", "loose") }) { if (atHome()) { list(); tag("Settings").click() }; tag("Find a setting").text = f.title; Thread.sleep(500); val o = look(By.res(f.title), 2500); if (o == null) { check(false, "${f.title} isn't found by its own name"); button(); continue }; val was = MainActivity.where; o.click(); Thread.sleep(700); check(MainActivity.where != was, "${f.title} leads nowhere"); button(); Thread.sleep(250) }
        list(); tag("Settings").click(); tag("Find a setting").text = "zzqx"; Thread.sleep(500); shot("e-none"); button(); button(); remember(); clean("after the search")
    }
    /** A widget on home takes only the touches on itself. Apps beside it still open, open their menu, and let home be swiped. */
    @Test fun f_widgetsLeaveRoom() {
        for ((what, l, at) in listOf(Triple("grid", ReadyLooks.ALL[3].pin("layout", Grid.LAYOUT), BoardItem.TOP), Triple("grid with a dock", ReadyLooks.ALL[4].pin("layout", Grid.LAYOUT).pin("dock", 1), BoardItem.BOTTOM), Triple("list", ReadyLooks.ALL[4], BoardItem.TOP), Triple("tiles", ReadyLooks.ALL[6], BoardItem.BOTTOM), Triple("bubbles", ReadyLooks.ALL[3], BoardItem.TOP))) {
            fresh(l, 6); ui { store.update { it.copy(board = listOf(BoardItem(-3, 86, cols = 2, at = at, kind = "battery:battery:bar")), prefs = it.prefs.copy(gestures = it.prefs.gestures + ("double" to "search"))) } }; Thread.sleep(1200); shot("f-${what.replace(" ", "")}")
            val shown = s.home.filter { spot(it) != null }; for (k in listOf(shown.first(), shown.last())) { val r = spot(k)!!; holdOn(r); check(has("Move and resize", 2500), "$what: holding an app beside a widget does nothing"); button(); Thread.sleep(400)
                val f = Finger(r.exactCenterX(), r.exactCenterY()); f.to(r.exactCenterX(), r.exactCenterY() - h * .3f, 200).up(); check(has("app list", 2500), "$what: a swipe up from an app doesn't open the list"); button(); Thread.sleep(700)
                dev.click(r.centerX(), r.centerY()); val end = System.currentTimeMillis() + 6000; while (front == pkg && System.currentTimeMillis() < end) Thread.sleep(150); check(front != pkg, "$what: an app beside a widget doesn't open"); button(); Thread.sleep(700) }
            // and the widget itself
            val w = look(By.res("widget Battery"), 2500)?.visibleBounds; if (w == null) { check(false, "$what: the widget isn't there"); continue }
            val g = Finger(w.exactCenterX(), w.exactCenterY()); g.to(w.exactCenterX(), w.exactCenterY() - h * .1f, 120).up(); Thread.sleep(600); check(!atHome(), "$what: a swipe up from the widget does nothing"); button(); Thread.sleep(700)
            dev.click(w.centerX(), w.centerY()); val end = System.currentTimeMillis() + 6000; while (front == pkg && System.currentTimeMillis() < end) Thread.sleep(150); check(front != pkg, "$what: the battery widget opens nothing"); button(); Thread.sleep(700)
            holdOn(w); Thread.sleep(600); check(!atHome() || has("Done", 1500), "$what: holding the widget does nothing"); shot("f-held-${what.replace(" ", "")}"); if (at == BoardItem.BOTTOM && !Grid.on(s.look)) { val e = look(By.res("widget Battery"), 1500)?.visibleBounds; val o = look(By.res("Done"), 1500)?.visibleBounds; check(e != null && o != null && e.bottom < o.top && e.height() >= w.height() - 4, "$what: the bar covers the widget's edge: $e, bar at $o, was $w") }; button(); Thread.sleep(500) }
        ui { store.update { it.copy(board = emptyList()) } }; Thread.sleep(400); button(); remember(); clean("after the widgets")
    }
    private fun small() = android.graphics.Bitmap.createScaledBitmap(inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot()!!.copy(android.graphics.Bitmap.Config.ARGB_8888, false).let { b -> android.graphics.Bitmap.createBitmap(b, 0, (b.height * .3f).toInt(), b.width, (b.height * .6f).toInt()) }, 90, 120, true)
}
