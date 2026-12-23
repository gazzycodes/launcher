package com.uruj.launcher

import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
import com.uruj.launcher.data.Note
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/** Walks through the launcher the way a person would, and keeps a picture of every stop. */
@RunWith(AndroidJUnit4::class) @FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TourTest {
    private val inst = InstrumentationRegistry.getInstrumentation(); private val ctx = inst.targetContext; private val dev = run { Configurator.getInstance().uiAutomationFlags = android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES; UiDevice.getInstance(inst) }; private val pkg = ctx.packageName
    private val app get() = ctx.applicationContext as LauncherApp; private val store get() = app.desk.store
    private val dir = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
    private fun shot(n: String) { dev.waitForIdle(1500); Thread.sleep(500); dev.takeScreenshot(File(dir, "$n.png"), .5f, 80) }
    /** Compose only tells real screen readers what changed, so the test's own copy of the screen has to be thrown away before each look. */
    private fun fresh() { runCatching { val a = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); a.serviceInfo = a.serviceInfo } }
    private fun look(b: BySelector, ms: Long): UiObject2? { val end = System.currentTimeMillis() + ms; while (true) { fresh(); dev.findObject(b)?.let { return it }; if (System.currentTimeMillis() > end) return null; Thread.sleep(120) } }
    private fun app(name: String): UiObject2 = look(By.desc(name).pkg(pkg), 4000) ?: run { shot("missing-$name"); throw AssertionError("$name isn't on home") }
    private fun tag(t: String, ms: Long = 5000): UiObject2 = look(By.res(t), ms) ?: run { shot("missing-${t.filter { it.isLetterOrDigit() }.take(20)}"); dev.dumpWindowHierarchy(File(dir, "missing-${t.filter { it.isLetterOrDigit() }.take(20)}.xml")); throw AssertionError("\"$t\" isn't on screen") }
    private fun has(t: String, ms: Long = 3000) = look(By.res(t), ms) != null
    private fun ui(f: () -> Unit) { inst.runOnMainSync(f); inst.waitForIdleSync() }
    private fun home() { dev.pressHome(); dev.wait(Until.hasObject(By.pkg(pkg)), 5000); Thread.sleep(700) }
    private fun ready() { ui { store.update { it.copy(setupDone = true) } }; dev.executeShellCommand("cmd package set-home-activity $pkg/com.uruj.launcher.MainActivity"); home() }
    private fun look(k: Look) = ui { store.change { it.copy(look = k) } }

    @Test fun a_firstRun() {
        dev.executeShellCommand("cmd package set-home-activity $pkg/com.uruj.launcher.MainActivity"); ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        tag("Keep it", 15000); Thread.sleep(2500); shot("01-deck"); assertTrue("home has apps", store.state.value.home.size >= 5)
        tag("Not me").click(); Thread.sleep(700); shot("02-deck"); repeat(7) { i -> tag(if (i % 2 == 0) "Keep it" else "Not me").click(); Thread.sleep(500) }
        tag("Done"); shot("03-setup"); assertEquals(4, store.state.value.taste.n); tag("Done").click(); tag("Shuffle"); shot("04-dials"); assertTrue(store.state.value.setupDone)
    }
    @Test fun b_looks() { ready(); ReadyLooks.ALL.forEachIndexed { i, k -> look(k); Thread.sleep(900); shot("10-look-%02d".format(i)) }; look(ReadyLooks.ALL[0].pin("icon", 7)); Thread.sleep(1500); shot("11-real-icons"); look(ReadyLooks.ALL[6].pin("icon", 3)); Thread.sleep(900); shot("12-invert") }
    @Test fun c_dialsUndoShuffle() {
        ready(); look(ReadyLooks.ALL[0]); tag("Style").click(); tag("Shuffle"); val before = store.state.value.look; val d = tag("dial Minimal"); d.drag(Point(d.visibleCenter.x + d.visibleBounds.width() / 2 - 10, d.visibleCenter.y), 900); Thread.sleep(500); shot("20-dial"); val turned = store.state.value.look
        assertTrue("dial moved: ${before.d} to ${turned.d}", turned.d < before.d - 20); tag("Undo").click(); Thread.sleep(400); assertEquals("one drag is one undo", before, store.state.value.look); tag("Redo").click(); Thread.sleep(300); assertEquals(turned, store.state.value.look)
        tag("Shuffle").click(); Thread.sleep(900); shot("21-shuffle"); assertNotEquals(turned, store.state.value.look); tag("Save this look").click(); Thread.sleep(300); assertEquals(1, store.state.value.saved.size); shot("22-saved"); dev.pressBack(); assertTrue(has("Apps"))
    }
    @Test fun d_edit() {
        ready(); look(ReadyLooks.ALL[0]); tag("Style").click(); tag("Edit").click(); Thread.sleep(600); shot("30-edit"); tag("Clock").click(); tag("Segments").click(); Thread.sleep(500); shot("31-clock"); assertEquals(4, store.state.value.look.pins["clock"]); tag("Back").click()
        listOf("Layout", "Colours", "Font", "Icons", "Wallpaper").forEach { tag(it).click(); Thread.sleep(700); shot("32-$it"); tag("Back").click() }; Thread.sleep(700)
        val key = store.state.value.home[2]; val name = app.desk.app(key)!!.name; app(name).click(); Thread.sleep(500); tag("colour 1").click(); Thread.sleep(400); shot("33-one-icon"); assertEquals(1, store.state.value.own[key]?.color); dev.pressBack(); dev.pressBack(); dev.pressBack()
    }
    @Test fun e_apps() {
        ready(); look(ReadyLooks.ALL[0].pin("palette", 7)); tag("Apps").click(); tag("app list"); Thread.sleep(1500); shot("40-apps"); tag("App or command").click(); tag("App or command").text = "sett"; Thread.sleep(700); shot("41-search"); assertTrue(has("app Settings")); tag("App or command").text = "12*7"; Thread.sleep(500); shot("42-sum"); assertTrue("84 is offered", has("offer 84"))
        tag("App or command").text = "more minimal"; Thread.sleep(500); shot("43-command"); tag("App or command").text = "most used"; Thread.sleep(700); shot("44-most-used"); tag("App or command").text = "settings"; Thread.sleep(500); tag("app Settings").click(); assertTrue("Settings opens", dev.wait(Until.hasObject(By.pkg("com.android.settings")), 8000) == true); home(); tag("Apps"); assertTrue("home comes back clean", gone("app list"))
    }
    @Test fun f_holdAndFolder() {
        ready(); look(ReadyLooks.ALL[0]); Thread.sleep(700); val (a, b) = store.state.value.home.let { it[0] to it[1] }; app(app.desk.app(a)!!.name).longClick(); tag("Style this icon"); shot("50-hold"); dev.pressBack()
        ui { store.change { it.group(b, a, "Folder") } }; Thread.sleep(900); shot("51-folder"); app("Folder").click(); tag("Change").click(); tag("Folder name").text = "Daily"; Thread.sleep(500); shot("52-folder-open"); dev.pressBack(); Thread.sleep(600); assertEquals("Daily", store.state.value.folders.values.first().name); ui { store.undo() }
    }
    @Test fun g_dragToReorder() {
        ready(); look(ReadyLooks.ALL[0]); Thread.sleep(900); val h = store.state.value.home; val from = app(app.desk.app(h[0])!!.name).visibleCenter; val to = app(app.desk.app(h[4])!!.name).visibleBounds
        dev.swipe(arrayOf(from, from, from, from, from, from, Point(from.x + 40, from.y), Point(to.right - 4, to.centerY()), Point(to.right - 4, to.centerY())), 25); Thread.sleep(900); shot("53-dragged"); assertNotEquals("the app moved", h, store.state.value.home); assertEquals(h.toSet(), store.state.value.home.toSet())
    }
    @Test fun h_share() {
        ready(); val mine = ReadyLooks.ALL[2]; look(mine); tag("Style").click(); tag("Share").click(); Thread.sleep(1200); shot("60-share"); val other = ReadyLooks.ALL[5]; tag("Paste a code").text = ShareCode.encode(other).lowercase(); Thread.sleep(900); assertEquals(other, store.state.value.look); shot("61-loaded"); dev.pressBack()
        ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("uruj-look:" + ShareCode.encode(mine))).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); tag("Load it"); shot("62-load"); tag("Load it").click(); Thread.sleep(500); assertEquals(mine, store.state.value.look)
        val b = kotlinx.coroutines.runBlocking { Minis(app.desk).card(mine) }!!; File(dir, "63-card.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; assertEquals("the picture's code reads back", mine, Minis(app.desk).read(b))
    }
    @Test fun i_settings() {
        ready(); look(ReadyLooks.ALL[6]); tag("Apps").click(); tag("Settings").click(); Thread.sleep(700); shot("70-settings"); tag("Gestures").click(); Thread.sleep(400); shot("71-gestures"); tag("Double tap").click(); tag("Shuffle the look").click(); Thread.sleep(400); assertEquals("shuffle", store.state.value.prefs.gestures["double"]); dev.pressBack(); Thread.sleep(300); dev.pressBack(); Thread.sleep(300); gone("Gestures"); tag("Apps"); Thread.sleep(500)
        dev.swipe(dev.displayWidth / 2, dev.displayHeight / 2, dev.displayWidth / 2, dev.displayHeight / 5, 12); assertTrue("swipe up opens the apps", has("app list")); dev.pressBack(); Thread.sleep(400); dev.swipe(dev.displayWidth * 3 / 4, dev.displayHeight / 2, dev.displayWidth / 5, dev.displayHeight / 2, 12); tag("Add"); shot("72-board"); tag("Add").click(); Thread.sleep(1500); shot("73-widgets"); dev.pressBack(); dev.pressBack()
        ui { store.update { it.copy(prefs = it.prefs.copy(navButtons = false)) } }; Thread.sleep(600); shot("74-no-buttons"); ui { store.update { it.copy(prefs = Prefs()) } }
    }
    @Test fun j_keepsItsSetup() { ready(); val k = Look(33, 44, 55, 6666); look(k); Thread.sleep(1200); assertEquals(k, HomeState.read(File(ctx.filesDir, "home.json").readText())!!.look) }
    @Test fun k_scenes() {
        ready(); look(ReadyLooks.ALL[0]); val day = store.state.value.look; tag("Style").click(); tag("Scenes").click(); Thread.sleep(500); shot("80-scenes-empty"); tag("New scene").click(); Thread.sleep(1500); shot("81-ideas"); tag("Night").click(); tag("Change its look"); val c0 = java.util.Calendar.getInstance(); val h0 = (c0.get(java.util.Calendar.HOUR_OF_DAY) + 4) % 24; ui { store.change { h -> h.copy(scenes = h.scenes.map { it.copy(from = h0 * 60, to = (h0 + 3) % 24 * 60) }) } }; tag("Show it now"); Thread.sleep(900); shot("82-night"); val id = store.state.value.scenes.single().id
        tag("Show it now").click(); Thread.sleep(1200); shot("83-night-on"); assertEquals(id, app.desk.worn.value); assertEquals(0, app.desk.derived().palette); assertEquals("the everyday look is untouched", day, store.state.value.look)
        tag("Style").click(); tag("Everyday look"); shot("84-changing-a-scene"); tag("Shuffle").click(); Thread.sleep(500); assertEquals(day, store.state.value.look); assertNotEquals("the scene changed", SceneIdeas.ALL[0].make(day).look, store.state.value.scenes[0].look); tag("Everyday look").click(); Thread.sleep(500); assertNull(app.desk.worn.value); dev.pressBack(); Thread.sleep(600); assertEquals("the scene is still on afterwards", id, app.desk.worn.value)
        ui { app.desk.wear(null) }; Thread.sleep(500); assertNull(app.desk.worn.value)
        // a scene that starts by itself: on now, by the clock
        val c = java.util.Calendar.getInstance(); val m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE); ui { store.change { h -> h.copy(scenes = listOf(Scene("s7", "Now", ReadyLooks.ALL[4], home = h.home.take(3), from = (m + 1430) % 1440, to = (m + 30) % 1440))) } }; Thread.sleep(1200); assertEquals("s7", app.desk.worn.value); shot("85-by-itself")
        tag("Style").click(); tag("Scenes").click(); Thread.sleep(700); shot("86-scenes"); tag("scene Now").click(); Thread.sleep(700); shot("87-editor"); ui { store.change { it.copy(scenes = emptyList()) } }; dev.pressBack(); dev.pressBack(); dev.pressBack()
    }
    @Test fun l_power() {
        ready(); look(ReadyLooks.ALL[0]); tag("Apps").click(); tag("Settings").click(); tag("Power tools").click(); Thread.sleep(500); shot("90-power-without-shizuku"); dev.pressBack(); dev.pressBack(); dev.pressBack()
        // Shizuku isn't on the emulator. The test's own shell has the same rights, so the tools really change this phone.
        val f = File(ctx.getExternalFilesDir(null), "line.sh"); val sh = com.uruj.launcher.power.Shell { l -> f.writeText("($l) 2>&1\necho \"#$?\"\n"); val o = dev.executeShellCommand("sh ${f.path}").trim(); com.uruj.launcher.power.Out(o.substringAfterLast('#').trim().toIntOrNull() ?: -1, o.substringBeforeLast('#').trim()) }
        val p = app.desk.power; p.shell = sh; ui { app.desk.seeShizuku() }; fun run(what: String, b: suspend () -> String?) = android.util.Log.i("Tour", what).let { assertNull(what, kotlinx.coroutines.runBlocking { b() }?.let { "$what: $it" }) }
        fun get(n: String, k: String) = sh.run("settings get $n $k").text
        val before = listOf("global" to "animator_duration_scale", "secure" to "icon_blacklist", "secure" to "theme_customization_overlay_packages", "global" to "heads_up_notifications_enabled").associateWith { get(it.first, it.second) }
        tag("Apps").click(); tag("Settings").click(); tag("Power tools").click(); Thread.sleep(500); tag("Faster animations").click(); Thread.sleep(1500); shot("91-power"); assertEquals(.5f, get("global", "animator_duration_scale").toFloat()); dev.pressBack(); dev.pressBack(); dev.pressBack()
        run("pop-ups") { p.tweak(p.tweaks.first { it.id == "quiet" }, true) }; run("icons") { p.hideIcons(setOf("alarm_clock", "wifi", "mobile")) }; Thread.sleep(800); shot("92-bar-icons"); assertTrue(get("secure", "icon_blacklist").contains("wifi"))
        if (p.canColour) { run("colours") { p.follow(true, app.desk.derived()) }; Thread.sleep(5000); assertTrue(get("secure", "theme_customization_overlay_packages").contains("system_palette")); dev.openQuickSettings(); Thread.sleep(1800); shot("93-phone-colours"); dev.pressBack(); dev.pressBack(); home() }
        val calc = app.desk.apps.all.value!!.first { p.keepOn(it.pkg) == null && it.pkg in listOf("com.google.android.calendar", "com.android.calendar", "com.google.android.deskclock", "com.android.deskclock", "com.android.camera2") }; assertNotNull("home can't be frozen", p.keepOn(ctx.packageName)); assertNotNull(p.keepOn("com.android.systemui"))
        run("freeze") { p.freeze(calc.pkg, calc.name) }; ui { app.desk.apps.load(calc.pkg) }; Thread.sleep(2500); assertEquals("frozen but still listed", true, app.desk.app(calc.key)?.frozen); assertTrue("it stays on home", calc.key in store.state.value.home); assertFalse(ctx.packageManager.getApplicationInfo(calc.pkg, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS).enabled); tag("Apps").click(); Thread.sleep(900); shot("94-frozen"); dev.pressBack()
        run("limit") { p.limit(calc.pkg, calc.name, true) }; run("clear all") { p.clearCaches() }; tag("Apps").click(); tag("App or command").text = "unfreeze ${calc.name.take(4)}"; Thread.sleep(600); shot("95-unfreeze"); tag("offer Unfreeze ${calc.name}").click(); Thread.sleep(3000); assertEquals(false, app.desk.app(calc.key)?.frozen)
        assertEquals("all of it goes back", 0, kotlinx.coroutines.runBlocking { p.undoAll() }); before.forEach { (k, v) -> assertEquals("$k is as it was", v, get(k.first, k.second)) }; assertTrue(p.changes.value.isEmpty()); p.shell = com.uruj.launcher.power.ShizukuShell; Thread.sleep(2500)
    }
    @Test fun m_overOtherApps() {
        ready(); look(ReadyLooks.ALL[0]); fun sh(l: String) = dev.executeShellCommand(l).trim()
        val holes = android.os.Build.VERSION.SDK_INT != 31; if (holes) sh("cmd overlay enable com.android.internal.display.cutout.emulation.hole"); Thread.sleep(2500); home()
        tag("Apps").click(); tag("Settings").click(); tag("Over other apps").click(); Thread.sleep(500); tag("Turn it on").click(); Thread.sleep(500); shot("a0-permit"); dev.pressBack(); shot("a1-over"); dev.pressBack(); dev.pressBack(); dev.pressBack()
        val me = "$pkg/com.uruj.launcher.Hands"; sh("settings put secure enabled_accessibility_services $me"); sh("settings put secure accessibility_enabled 1"); Thread.sleep(1500); ui { store.update { it.copy(prefs = it.prefs.copy(edge = true, ring = true)) } }; Thread.sleep(1200); shot("a2-ring")
        com.uruj.launcher.Over.hole(app)?.let { h -> dev.click(h.centerX().toInt(), h.centerY().toInt()); Thread.sleep(1100); shot("a5-island"); dev.click(dev.displayWidth / 2, dev.displayHeight / 2); Thread.sleep(500) }
        ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); dev.wait(Until.hasObject(By.pkg("com.android.settings")), 8000); Thread.sleep(800); val w = dev.displayWidth; val y = dev.displayHeight * 2 / 5 + 20; val d = ctx.resources.displayMetrics.density.toInt()
        dev.swipe(arrayOf(Point(w - 6, y), Point(w - 40 * d, y), Point(w - 90 * d, y)), 12); Thread.sleep(700); shot("a3-edge"); dev.click(w - 48 * d, y); Thread.sleep(2500); shot("a4-opened"); assertFalse("the edge panel opens an app over another", dev.currentPackageName == "com.android.settings")
        home(); ui { store.update { it.copy(prefs = Prefs()) } }; sh("settings delete secure enabled_accessibility_services"); sh("cmd overlay disable com.android.internal.display.cutout.emulation.hole"); Thread.sleep(1500)
    }
    @Test fun n_movePieces() {
        ready(); look(ReadyLooks.ALL[0]); tag("Style").click(); tag("Edit").click(); Thread.sleep(700); val name = app.desk.app(store.state.value.home[0])!!.name; val from = app(name).visibleCenter
        dev.swipe(from.x, from.y, from.x + 200, from.y + 300, 30); Thread.sleep(600); shot("b0-moved"); assertEquals("one piece moved", 1, store.state.value.nudges.size); val n = store.state.value.nudges.values.single(); assertTrue("moved right and down as far as the finger went: $n", n.x in 180..450 && n.y in 120..320)
        tag("Put it back in its place").click(); Thread.sleep(400); assertTrue(store.state.value.nudges.isEmpty()); tag("Undo").click(); Thread.sleep(300); assertEquals(1, store.state.value.nudges.size); tag("Undo").click(); Thread.sleep(300); assertTrue(store.state.value.nudges.isEmpty()); dev.pressBack(); dev.pressBack(); dev.pressBack()
    }
    /** One finger, moved step by step, so the screen can be looked at while it is still down. */
    private inner class Finger(var x: Float, var y: Float) { private val t0 = android.os.SystemClock.uptimeMillis(); /** The finger's own clock, so a slow emulator doesn't turn a flick into a crawl. */ private var t = t0; private fun send(a: Int) { val e = android.view.MotionEvent.obtain(t0, t, a, x, y, 0); e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(e, true); e.recycle() }
        init { send(android.view.MotionEvent.ACTION_DOWN) }
        fun to(nx: Float, ny: Float, ms: Long = 300): Finger { val n = (ms / 16).toInt().coerceAtLeast(2); val sx = x; val sy = y; for (i in 1..n) { x = sx + (nx - sx) * i / n; y = sy + (ny - sy) * i / n; t += ms / n; val early = t - android.os.SystemClock.uptimeMillis(); if (early > 0) Thread.sleep(early); send(android.view.MotionEvent.ACTION_MOVE) }; return this }
        fun rest(ms: Long): Finger { Thread.sleep(ms); t = android.os.SystemClock.uptimeMillis(); send(android.view.MotionEvent.ACTION_MOVE); Thread.sleep(20); t += 20; send(android.view.MotionEvent.ACTION_MOVE); return this }
        fun up() { t += 2; send(android.view.MotionEvent.ACTION_UP); Thread.sleep(700) } }
    private fun gone(t: String, ms: Long = 3000): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { fresh(); if (dev.findObject(By.res(t)) == null) return true; Thread.sleep(100) }; return false }
    @Test fun o_swipes() {
        ready(); look(ReadyLooks.ALL[5]); Thread.sleep(900); val w = dev.displayWidth.toFloat(); val h = dev.displayHeight.toFloat(); val x = w * .5f
        val f = Finger(x, h * .8f).to(x, h * .55f); shot("c0-pulling-apps"); assertTrue("the list is already there under the finger", has("app list")); f.to(x, h * .78f, 500).rest(200).up(); assertTrue("let go near the bottom, it goes back", gone("app list")); assertTrue(has("Apps"))
        Finger(x, h * .8f).to(x, h * .3f, 500).rest(150).up(); assertTrue("pulled far enough, it opens", has("app list")); shot("c1-apps"); val g = Finger(x, h * .35f).to(x, h * .6f); shot("c2-pushing-back"); g.to(x, h * .85f).up(); assertTrue("pushed down, it closes", gone("app list"))
        Finger(x, h * .8f).to(x, h * .6f, 60).up(); assertTrue("a flick opens it", has("app list")); Finger(x, h * .7f).to(x, h * .2f, 120).up(); Finger(x, h * .3f).to(x, h * .5f, 200).rest(120).up(); assertTrue("scrolling inside doesn't close it", has("app list")); dev.pressBack(); assertTrue(gone("app list"))
        val s = Finger(w * .8f, h * .5f).to(w * .35f, h * .5f); shot("c3-pulling-widgets"); s.up(); assertTrue("widgets come from the side", has("Add")); Finger(w * .3f, h * .6f).to(w * .85f, h * .6f, 200).up(); assertTrue("and go back the other way", gone("Add")); assertTrue(has("Apps"))
        Finger(w * .3f, h * .5f).to(w * .8f, h * .5f).up(); assertTrue("a swipe with nothing on it leaves home as it was", has("Apps")); shot("c4-home-after"); tag("Apps").click(); assertTrue("the button still works", has("app list")); tag("Close").click(); assertTrue(gone("app list"))
        tag("Style").click(); tag("Shuffle"); val t = tag("Shuffle").visibleBounds; Finger(x, t.top - 700f.coerceAtMost(t.top * .3f)).up(); Finger(w * .3f, t.bottom + 60f).to(w * .3f, h - 40, 120).up(); shot("c5-tray-flicked"); dev.pressBack(); dev.pressBack()
        tag("Apps").click(); tag("Settings").click(); tag("Gestures"); Finger(w * .3f, h * .5f).to(w * .9f, h * .5f, 200).up(); assertTrue("a swipe to the right leaves settings", gone("Gestures")); dev.pressHome(); Thread.sleep(500)
    }
    @Test fun p_lists() { ready(); com.uruj.launcher.data.Alerts.live.value = app.desk.apps.all.value!!.filterIndexed { i, _ -> i % 5 == 1 }.mapIndexed { i, a -> a.pkg to (if (i % 2 == 0) 3 else 12) }.toMap()
        ReadyLooks.ALL.forEach { k -> look(k); Thread.sleep(500); tag("Apps").click(); tag("app list"); Thread.sleep(700); shot("d-list-%02d".format(Engine.derive(k).layout)); tag("Close").click(); gone("app list") }
        look(ReadyLooks.ALL[1]); tag("Apps").click(); tag("app list"); val at = tag("app Chrome").visibleCenter; val f = Finger(at.x.toFloat(), at.y.toFloat()); Thread.sleep(900); f.up(); tag("App info"); shot("d-hold"); dev.pressBack(); assertTrue("back to the list, not home", has("app list")); tag("Close").click(); com.uruj.launcher.data.Alerts.live.value = emptyMap() }
    @Test fun q_widgets() {
        ready(); look(ReadyLooks.ALL[6]); ui { store.update { it.copy(board = emptyList()) } }; Thread.sleep(700); val w = dev.displayWidth.toFloat(); val h = dev.displayHeight.toFloat(); val d = ctx.resources.displayMetrics.density
        Finger(w * .8f, h * .5f).to(w * .2f, h * .5f).up(); shot("e0-empty"); tag("Add").click(); Thread.sleep(2500); shot("e1-picker"); tag("own Screen time").click(); tag("Done"); shot("e2-arranging"); assertEquals(1, store.state.value.board.size); val b = tag("widget Screen time").visibleBounds; val h0 = store.state.value.board[0].height
        Finger(b.exactCenterX(), b.bottom - 4f).to(b.exactCenterX(), b.bottom + 80 * d, 500).up(); assertEquals("as tall as the finger went", (h0 + 80).toFloat(), store.state.value.board[0].height.toFloat(), 14f); val c = tag("widget Screen time").visibleBounds; Finger(c.right - 4f, c.exactCenterY()).to(w - 30, c.exactCenterY(), 500).up(); assertEquals("full width", 4, store.state.value.board[0].cols); shot("e3-resized"); tag("Done").click()
        // one from another app
        val host = com.uruj.launcher.ui.Host(app); val pick = host.choices().filter { it.info.configure == null && it.info.provider.packageName != pkg }.let { l -> l.firstOrNull { it.app == "Clock" || it.name.contains("clock", true) } ?: l.first() }; tag("Add").click(); tag("Find a widget").text = pick.name; Thread.sleep(1500); shot("e4-found"); tag(pick.name).click(); tag("Done", 8000); Thread.sleep(1500); shot("e5-theirs"); assertEquals(2, store.state.value.board.size); val theirs = store.state.value.board[1]; assertTrue("starts at a real size: ${theirs.cols} by ${theirs.height}", theirs.height >= 86); tag("Done").click()
        val v = tag("widget Screen time").visibleBounds; val f = Finger(v.exactCenterX(), v.exactCenterY()); Thread.sleep(900); f.up(); tag("Put on home"); shot("e6-held"); tag("Put on home").click(); assertTrue("home shows it", has("widget Screen time")); Thread.sleep(700); shot("e7-on-home"); tag("Done").click(); Thread.sleep(500); shot("e8-home-in-use"); assertEquals(BoardItem.TOP, store.state.value.board[0].at)
        ReadyLooks.ALL.forEachIndexed { i, k -> if (i % 2 == 1) { look(k); Thread.sleep(800); shot("e9-home-%02d".format(i)) } }; val o = tag("widget Screen time").visibleBounds; Finger(o.exactCenterX(), o.bottom - 20f).to(o.exactCenterX(), o.top - 200f, 60).up(); assertTrue("a swipe that starts on a widget still opens the apps", has("app list") || o.top < 400); dev.pressBack(); Thread.sleep(500)
        ui { store.update { s -> s.copy(board = s.board.map { it.copy(at = BoardItem.BOTTOM, height = 130) }) } }; Thread.sleep(1200); shot("ea-bottom"); tag("Style").click(); tag("Shuffle"); Thread.sleep(600); shot("eb-tray-over"); dev.pressBack(); ui { store.update { s -> s.copy(board = emptyList()) } }
    }
    @Test fun r_badgesAndPages() {
        ready(); val h = store.state.value.home; val pk = h.mapNotNull { app.desk.app(it)?.pkg }; com.uruj.launcher.data.Alerts.live.value = mapOf(pk[0] to 3, pk[1] to 128, pk[3] to 1); for (i in listOf(0, 3, 4, 5, 6, 8)) { look(ReadyLooks.ALL[i]); Thread.sleep(700); shot("f0-badges-%02d".format(i)) }; assertNotNull("read out too", look(By.desc(java.util.regex.Pattern.compile(".*3 notifications.*")).pkg(pkg), 3000)); ui { store.update { it.copy(prefs = it.prefs.copy(badges = 0)) } }; Thread.sleep(700); assertTrue(app.desk.items(app.desk.seen).all { it.badge == null })
        look(ReadyLooks.ALL[9]); tag("Apps").click(); tag("Settings").click(); Thread.sleep(600); shot("f1-settings"); tag("Icons and badges").click(); Thread.sleep(500); shot("f2-icons"); tag("Dots").click(); Thread.sleep(500); assertEquals(1, store.state.value.prefs.badges); shot("f3-after-dots"); home(); com.uruj.launcher.data.Alerts.live.value = emptyMap(); look(ReadyLooks.ALL[3]); tag("Apps").click(); tag("Settings").click(); Thread.sleep(500); shot("f4-settings"); tag("Gestures").click(); Thread.sleep(1200); shot("f5-gestures"); tag("Swipe right").click(); Thread.sleep(400); shot("f6-actions"); home(); ui { store.update { it.copy(prefs = Prefs()) } }
    }
    @Test fun s_shade() {
        ready(); val w = dev.displayWidth.toFloat(); val h = dev.displayHeight.toFloat()
        fun sh(l: String) = dev.executeShellCommand(l).trim()
        val listener = "$pkg/com.uruj.launcher.data.Alerts"; sh("cmd notification disallow_listener $listener"); look(ReadyLooks.ALL[3]); ui { store.update { it.copy(prefs = it.prefs.copy(shade = true)) } }; Thread.sleep(800)
        val pk = store.state.value.home.mapNotNull { app.desk.app(it)?.pkg }; val now = System.currentTimeMillis(); val pi = android.app.PendingIntent.getActivity(ctx, 7, Intent().setClassName("com.android.settings", "com.android.settings.Settings"), android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0))
        val quiet = android.app.PendingIntent.getBroadcast(ctx, 8, Intent("com.uruj.launcher.TEST").setPackage(ctx.packageName), android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0))
        fun act(l: String, r: Boolean = false) = Note.Act(l, quiet, if (r) android.app.RemoteInput.Builder("words").setLabel(l).build() else null)
        fun note(i: Int, t: String, x: String, a: List<Note.Act> = emptyList(), stays: Boolean = false, f: Float? = null) = Note("k$i", pk[i % pk.size], t, x, now - i * 1_500_000L, stays, pi, a, f)
        val some = listOf(note(0, "Family", "Asha: Are you coming on Sunday?\nRavi: Bring the speaker\nAsha: And the good one, please", listOf(act("Reply", true), act("Mark as read"))), note(1, "Your parcel is on its way", "It should arrive tomorrow between 10 and 1. Someone has to be home, because it needs a signature at the door."), note(2, "Standup in 10 minutes", "Meeting room 2", listOf(act("Snooze"))), note(3, "Downloading a map", "61 of 90 MB", stays = true, f = .68f))
        fun give() = ui { com.uruj.launcher.data.Alerts.notes.value = some }
        give()
        val f = Finger(w * .5f, h * .35f).to(w * .5f, h * .6f); shot("g0-pulling-shade"); f.to(w * .5f, h * .9f).up(); assertTrue("pulled down on home, it opens", has("shade")); Thread.sleep(600); shot("g1-shade"); assertTrue(has("note Family"))
        val sound = ctx.getSystemService(android.media.AudioManager::class.java)!!; val was = sound.ringerMode; @Suppress("DEPRECATION") if ((ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator).hasVibrator()) { tag("knob sound").click(); Thread.sleep(900); val then = sound.ringerMode; tag("knob sound").click(); Thread.sleep(900); assertNotEquals("the sound switch works", was, then); if (was == android.media.AudioManager.RINGER_MODE_NORMAL) assertEquals(was, sound.ringerMode) }
        tag("more Family").click(); Thread.sleep(400); shot("g2-more"); tag("Reply").click(); tag("Reply").text = "On my way"; Thread.sleep(900); shot("g3-reply"); tag("Send").click(); Thread.sleep(500); if (!has("shade", 800)) home() else { dev.pressBack(); if (has("shade", 800)) dev.pressBack() }; assertTrue("back closes it", gone("shade"))
        Finger(w * .5f, h * .35f).to(w * .5f, h * .9f, 200).up(); assertTrue(has("shade")); Finger(w * .5f, h * .85f).to(w * .5f, h * .3f, 150).up(); assertTrue("pushed up, it closes", gone("shade")); home()
        for (i in listOf(0, 1, 2, 7, 9, 10)) { look(ReadyLooks.ALL[i]); Thread.sleep(600); give(); Finger(w * .5f, h * .35f).to(w * .5f, h * .9f, 200).up(); tag("shade"); Thread.sleep(500); shot("g4-shade-%02d".format(i)); tag("Close").click(); assertTrue(gone("shade")) }
        ui { com.uruj.launcher.data.Alerts.notes.value = emptyList() }; sh("cmd notification allow_listener $listener"); Thread.sleep(1500)
        // over another app, from the corner
        val me = "$pkg/com.uruj.launcher.Hands"; sh("settings put secure enabled_accessibility_services $me"); sh("settings put secure accessibility_enabled 1"); Thread.sleep(2000); val real = android.os.Build.VERSION.SDK_INT >= 29
        if (real) { sh("cmd notification post -t Hello one from-the-shell"); sh("cmd notification post -t Second two another-one"); sh("cmd notification post -t Third three and-another"); Thread.sleep(1500) }
        ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); dev.wait(Until.hasObject(By.pkg("com.android.settings")), 8000); Thread.sleep(1000)
        val g = Finger(w * .15f, 8f).to(w * .15f, h * .35f); shot("g5-over-pulling"); g.to(w * .15f, h * .8f).up(); assertTrue("it comes down over another app", has("shade")); Thread.sleep(700); shot("g6-over"); if (!real) give() else { assertTrue("a real notification shows", has("note Hello")); val b = tag("note Hello").visibleBounds; Finger(b.left + 60f, b.exactCenterY()).to(b.right - 40f, b.exactCenterY(), 200).up(); assertTrue("swiped aside, it is gone", gone("note Hello")); assertFalse("for Android too", sh("dumpsys notification --noredact").lines().any { it.contains("NotificationRecord") && it.contains("tag=one") }); ui { com.uruj.launcher.data.Alerts.notes.value = some + com.uruj.launcher.data.Alerts.notes.value } }
        tag("Reply").click(); tag("Reply").click(); Thread.sleep(1200); shot("g7-over-reply"); dev.pressBack(); if (has("shade", 700)) dev.pressBack(); if (has("shade", 700)) dev.pressBack(); assertTrue("back closes it", gone("shade")); assertEquals("and the app is still there", "com.android.settings", dev.currentPackageName)
        if (real) { Finger(w * .15f, 8f).to(w * .15f, h * .8f, 250).up(); tag("Clear all").click(); assertTrue("all cleared", gone("note Second")); tag("Android's shade").click(); Thread.sleep(1500); shot("g8-androids"); assertTrue(gone("shade")); sh("cmd statusbar collapse") }
        if (android.os.Build.VERSION.SDK_INT >= 30) { home(); ui { store.update { it.copy(prefs = it.prefs.copy(showStatusBar = false)) } }; Thread.sleep(1200); Finger(w * .15f, 8f).up(); Thread.sleep(500)
            fun corner() = sh("dumpsys window windows").let { d -> d.substringAfter("Shade corner}:", "none").substringAfter("fl=").substringBefore("\n") }
            assertTrue("out of the way of a full-screen app: ${corner()}", "NOT_TOUCHABLE" in corner()); ui { store.update { it.copy(prefs = it.prefs.copy(showStatusBar = true)) } }; Thread.sleep(4500); assertFalse("and back again", "NOT_TOUCHABLE" in corner()) }
        home(); ui { store.update { it.copy(prefs = Prefs()) } }; sh("settings delete secure enabled_accessibility_services"); sh("cmd notification disallow_listener $listener"); Thread.sleep(1500)
    }
}
