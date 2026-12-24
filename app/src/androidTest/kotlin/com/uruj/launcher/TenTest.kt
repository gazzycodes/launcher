package com.uruj.launcher

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
import com.uruj.launcher.data.Diary
import com.uruj.launcher.ui.HomeView
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Two apps made into one, pieces that lie around, and a day turned back. */
@RunWith(AndroidJUnit4::class) class TenTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.uruj.launcher.data.Alerts"
    private fun post(x: String) { sh("am broadcast -n $them/com.uruj.launcher.Poster $x"); Thread.sleep(900) }
    private fun desc(p: String, ms: Long = 4000) = look(By.desc(Pattern.compile(p, Pattern.DOTALL)).pkg(pkg), ms)
    private fun view(): HomeView { var v: HomeView? = null; ui { v = find(act().window.decorView) }; return v!! }
    private fun byPkg(vararg p: String) = app.desk.apps.all.value!!.firstOrNull { a -> a.main && p.any { it == a.pkg } }
    private fun tunes(): String { post("--ez front true"); val end = System.currentTimeMillis() + 9000; while (app.desk.apps.all.value!!.none { it.name == "Some tunes" } && System.currentTimeMillis() < end) Thread.sleep(300); return app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key }
    private fun put(vararg k: String) { ui { store.update { s -> s.copy(home = (k.toList() + s.home.filter { it !in k }).take(9)) } }; Thread.sleep(900) }
    /** Holds [a] over [b] for [ms] and lets go. */
    private fun drop(a: String, b: String, ms: Long, pic: String) { val p = spot(a)!!; val q = spot(b)!!; val f = Finger(p.exactCenterX(), p.exactCenterY()); Thread.sleep(900); f.to((p.exactCenterX() + q.exactCenterX()) / 2, p.exactCenterY() - 40, 200).to(q.exactCenterX(), q.exactCenterY(), 300); Thread.sleep(ms); shot(pic); f.hold(1).up(); Thread.sleep(900) }

    @Test fun a_fuse() {
        try { if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("cmd notification allow_listener $listener"); val tune = tunes(); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 7); val clock = byPkg("com.google.android.deskclock", "com.android.deskclock")!!.key; sh("am start -W -f 0x10008000 -n $them/com.uruj.launcher.Typer --es as player-note"); Thread.sleep(1200); button(); Thread.sleep(700); put(tune, clock)
            val was = s; drop(tune, clock, 150, "a-folder"); assertNull("a quick drop is a folder, as always", s.folders.values.single().fuse); ui { store.undo() }; Thread.sleep(700); assertEquals(was.home, s.home)
            drop(tune, clock, 1300, "a-sleep"); assertEquals("held on, it is a sleep timer", Fuse.SLEEP, s.folders.values.single().fuse); val id = s.folders.keys.single(); shot("a-made"); spot(id)!!.let { tap(it) }; Thread.sleep(600); assertEquals(30, Sleep.left()); assertNotNull("it counts on home", desc("30 min left.*")); shot("a-counts"); desc("30 min left.*")!!.click(); Thread.sleep(500); assertEquals("a tap stops it", 0, Sleep.left())
            assertTrue("it plays", Playing.now(ctx)?.on == true); ui { Sleep.begin(ctx, 1500) }; Thread.sleep(2600); assertFalse("the music stops by itself", Playing.now(ctx)?.on == true); assertEquals(0, Sleep.left())
            holdOn(spot(id)!!); tag("45 minutes").click(); Thread.sleep(500); assertEquals("45", s.folders.getValue(id).with); holdOn(spot(id)!!); Thread.sleep(300); shot("a-menu"); tag("Take apart").click(); Thread.sleep(800); assertTrue(s.folders.isEmpty()); assertTrue(tune in s.home && clock in s.home); shot("a-apart")
            // no one to write to yet
            ui { store.update { it.copy(folders = emptyMap()) } }; fresh(ReadyLooks.ALL[6], 7); val sms = byPkg("com.google.android.apps.messaging", "com.android.messaging"); val dial = byPkg("com.google.android.dialer", "com.android.dialer"); if (sms != null && dial != null) { put(sms.key, dial.key); drop(sms.key, dial.key, 1300, "a-line"); if (s.folders.isEmpty()) { Thread.sleep(900); shot("a-people"); dev.pressBack(); Thread.sleep(500); assertTrue("nothing was made", s.folders.isEmpty() && sms.key in s.home) } else wrong += "no direct line was offered: ${s.folders.values.map { it.fuse }}" }
        } finally { post("--ez clear true"); post("--ez front false"); sh("am force-stop $them"); sh("cmd notification disallow_listener $listener"); ui { Sleep.stop() } }
    }
    /** Only where Android has room for two apps: the same phone, made to believe it is a tablet. */
    @Test fun d_pair() {
        if (sdk < 32) return; try { sh("wm density 180"); Thread.sleep(4000); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 7); val clock = byPkg("com.google.android.deskclock", "com.android.deskclock")!!.key; val set = byPkg("com.android.settings")!!.key; put(clock, set); drop(set, clock, 1300, "d-pair"); assertEquals(Fuse.PAIR, s.folders.values.single().fuse); tap(spot(s.folders.keys.single())!!); Thread.sleep(6000); shot("d-both")
            val on = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).windows.mapNotNull { it.root?.packageName?.toString() }.toSet(); assertTrue("side by side: only $on is on screen", "com.android.settings" in on && on.any { "deskclock" in it }); button(); Thread.sleep(900); clean("after two at once")
        } finally { sh("wm density reset"); Thread.sleep(3000) }
    }
    @Test fun b_loose() {
        for (n in listOf(0, 6, 7, 8)) { fresh(ReadyLooks.ALL[n], 9); if (spots().isEmpty()) continue; val v = view(); val was = spots(); ui { assertTrue("look $n lets go", v.tumble.drop(1f)) }; Thread.sleep(700); shot("b-$n-falling"); val end = System.currentTimeMillis() + 15000; while (v.tumble.moving && System.currentTimeMillis() < end) Thread.sleep(200); assertFalse("look $n comes to rest", v.tumble.moving); shot("b-$n-down"); val low = spots(); val fell = was.keys.count { k -> (low[k]?.exactCenterY() ?: 0f) > was.getValue(k).exactCenterY() + 40 }; assertTrue("look $n: most of them fell, $fell of ${was.size}", fell * 2 >= was.size)
            Thread.sleep(900); val c0 = small(); Thread.sleep(1500); assertTrue("nothing moves any more", small().sameAs(c0))
            tag("Tidy up").click(); Thread.sleep(1100); stay("look $n tidied up", was); tag("Undo tidying").click(); Thread.sleep(600); assertTrue("they lie there again", v.tumble.loose != null); stay("as before", low); tag("Tidy up").click(); Thread.sleep(900) }
        // throwing, opening one that lies there, and leaving in the middle of it
        fresh(ReadyLooks.ALL[0], 9); val v = view(); ui { v.tumble.drop(1f) }; Thread.sleep(6000); val k = s.home[2]; val r = spot(k)!!; val f = Finger(r.exactCenterX(), r.exactCenterY()); Thread.sleep(900); f.to(r.exactCenterX(), r.exactCenterY() - h * .3f, 200); shot("b-held"); f.up(); assertTrue("it flies", v.tumble.moving); shot("b-thrown"); assertEquals("nothing was moved for good", emptyMap<String, Nudge>(), s.nudges); button(); Thread.sleep(300)
        sh("am start -W -a android.settings.SETTINGS"); Thread.sleep(1500); assertFalse("nothing moves for nobody", v.tumble.moving); assertFalse("and it doesn't listen", v.tumble.listening); button(); Thread.sleep(4000); val q = spot(k)!!; tap(q); Thread.sleep(2500); assertNotEquals("a tap still opens it", pkg, front); button(); Thread.sleep(16_500); assertFalse("after a while it stops listening", v.tumble.listening)
        // off is off, and editing tidies first
        assertFalse(s.prefs.loose); edit(); shot("b-edit"); assertNull(v.tumble.loose); done(); ui { store.update { it.copy(prefs = it.prefs.copy(loose = true)) } }; Thread.sleep(700); button(); Thread.sleep(500); assertTrue("it listens for a shake for a moment", v.tumble.listening); Thread.sleep(16_500); assertFalse(v.tumble.listening); clean("after everything lay around")
    }
    private fun small() = android.graphics.Bitmap.createScaledBitmap(inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot()!!.copy(android.graphics.Bitmap.Config.ARGB_8888, false).let { b -> android.graphics.Bitmap.createBitmap(b, 0, (b.height * .3f).toInt(), b.width, (b.height * .6f).toInt()) }, 90, 120, true)
    @Test fun c_rewind() {
        val file = java.io.File(ctx.noBackupFilesDir, "today.jsonl")
        try { if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("cmd notification allow_listener $listener"); tunes(); fresh(ReadyLooks.ALL[2], 8); post("--ez page true"); assertFalse("nothing is written while it is off", file.exists()); post("--ez clear true")
            // switched on from its own page
            list(); tag("Settings").click(); reach("Explore").click(); tag("explore"); reach("open rewind", far = true).click(); tag("rewind page"); Thread.sleep(500); shot("c-page"); tag("Remember today").click(); Thread.sleep(700); assertTrue(s.prefs.rewind); shot("c-page-on"); button(); Thread.sleep(700)
            // a morning, written by hand, and something that comes now
            val day = Diary.today(); val now = System.currentTimeMillis(); val at = { share: Double -> day + ((now - day) * share).toLong() }; val g = byPkg("com.google.android.gm", "com.google.android.calendar", "com.android.settings")!!.pkg
            java.io.FileWriter(file, true).use { w -> for (l in listOf(Rewind.Line("one", at(.2), g, 0, "Early bird", "Breakfast is ready"), Rewind.Line("one", at(.45), gone = true), Rewind.Line("two", at(.5), g, 0, "Asha", "Lunch at one?"), Rewind.Line("two", at(.8), gone = true))) w.write(Rewind.write(l) + "\n") }
            post("--ez page true"); post("--ez secret true"); post("--es say 'Your code is 482913'"); Thread.sleep(500); val text = file.readText(); assertTrue("what comes is written down", "Secret words" in text); assertFalse("a code isn't", "482913" in text); assertFalse("nor what an app marks as secret", "Nobody should" in text)
            val c = look(By.desc(Pattern.compile("\\d+:\\d\\d")).pkg(pkg), 3000)!!.visibleBounds; holdOn(c); tag("rewind"); Thread.sleep(1200); shot("c-now"); assertNotNull(look(By.res(Pattern.compile("waited Secret name")), 3000))
            val line = tag("day line").visibleBounds; Finger(line.left + 5f, line.exactCenterY()).to(line.left + line.width() * .3f, line.exactCenterY(), 400).up(); Thread.sleep(700); shot("c-morning"); assertTrue("what waited then, though it is gone now", has("waited Early bird")); assertFalse(has("waited Asha", 400)); val hour = desc("\\d+:\\d\\d")!!.contentDescription
            // the clock itself, turned with a finger, one round forward
            val m = c.let { var p = 0f to 0f; ui { p = find(act().window.decorView)!!.clockAt() }; p }; val rr = w * .16f; val f = Finger(m.first + rr, m.second); for (i in 1..24) { val a = i * 2 * Math.PI / 24; f.to(m.first + rr * Math.cos(a).toFloat(), m.second + rr * Math.sin(a).toFloat(), 40) }; f.up(); Thread.sleep(500); shot("c-turned"); val hour2 = desc("\\d+:\\d\\d")!!.contentDescription; if (now - day > 3 * 3600_000) assertNotEquals("the clock went on", hour, hour2)
            Finger(line.left + 5f, line.exactCenterY()).to(line.left + line.width() * .6f, line.exactCenterY(), 400).up(); Thread.sleep(500); shot("c-noon"); assertTrue(has("waited Asha")); tag("Now").click(); Thread.sleep(700); assertTrue(atHome()); shot("c-back"); assertNull("the present is back", app.desk.past.value)
            // home button in the middle of it, an app left out, erased, switched off
            holdOn(c); tag("rewind"); button(); Thread.sleep(700); assertNull(app.desk.past.value); clean("home from the past"); ui { store.update { it.copy(prefs = it.prefs.copy(rewindOut = setOf(g))) } }; Thread.sleep(900); assertFalse("an app that is left out goes from the past, too", "Asha" in file.readText()); assertTrue("Secret words" in file.readText())
            holdOn(c); tag("rewind"); tag("Rewind settings").click(); tag("Erase today").click(); Thread.sleep(200); tag("Erase today").click(); Thread.sleep(700); assertFalse("erased", file.exists() && "Secret" in file.readText()); button(); ui { store.update { it.copy(prefs = it.prefs.copy(rewind = false)) } }; Thread.sleep(700); assertFalse("off means gone", file.exists()); holdOn(c); assertTrue("holding the clock styles it again", has("Segments")); done()
        } finally { post("--ez clear true"); post("--ez front false"); sh("cmd notification disallow_listener $listener") }
    }
}
