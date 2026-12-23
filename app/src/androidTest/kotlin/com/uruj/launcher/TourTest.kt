package com.uruj.launcher

import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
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
        listOf("Layout", "Colours", "Font", "Icons", "Wallpaper").forEach { tag(it).click(); Thread.sleep(700); shot("32-$it"); tag("Back").click() }
        val key = store.state.value.home[2]; val name = app.desk.app(key)!!.name; app(name).click(); Thread.sleep(500); tag("colour 1").click(); Thread.sleep(400); shot("33-one-icon"); assertEquals(1, store.state.value.own[key]?.color); dev.pressBack(); dev.pressBack(); dev.pressBack()
    }
    @Test fun e_apps() {
        ready(); look(ReadyLooks.ALL[0].pin("palette", 7)); tag("Apps").click(); tag("app list"); Thread.sleep(1500); shot("40-apps"); tag("App or command").click(); tag("App or command").text = "sett"; Thread.sleep(700); shot("41-search"); assertTrue(has("app Settings")); tag("App or command").text = "12*7"; Thread.sleep(500); shot("42-sum"); assertTrue("84 is offered", has("offer 84"))
        tag("App or command").text = "more minimal"; Thread.sleep(500); shot("43-command"); tag("App or command").text = "most used"; Thread.sleep(700); shot("44-most-used"); tag("App or command").text = "settings"; Thread.sleep(500); tag("app Settings").click(); assertTrue("Settings opens", dev.wait(Until.hasObject(By.pkg("com.android.settings")), 8000) == true); home(); assertTrue("home comes back clean", has("Apps"))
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
        ready(); look(ReadyLooks.ALL[6]); tag("Apps").click(); tag("Settings").click(); Thread.sleep(700); shot("70-settings"); tag("Gestures").click(); Thread.sleep(400); shot("71-gestures"); tag("Double tap").click(); tag("Shuffle the look").click(); Thread.sleep(400); assertEquals("shuffle", store.state.value.prefs.gestures["double"]); dev.pressBack(); Thread.sleep(300); dev.pressBack(); Thread.sleep(300)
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
        run("limit") { p.limit(calc.pkg, calc.name, true) }; if (p.oneCache) android.util.Log.i("Tour", "clear one app: " + kotlinx.coroutines.runBlocking { p.clearCache("com.android.chrome") } + " / " + sh.run("logcat -d -t 300 | grep -i cache_files | tail -2").text); run("clear all") { p.clearCaches() }; tag("Apps").click(); tag("App or command").text = "unfreeze ${calc.name.take(4)}"; Thread.sleep(600); shot("95-unfreeze"); tag("offer Unfreeze ${calc.name}").click(); Thread.sleep(3000); assertEquals(false, app.desk.app(calc.key)?.frozen)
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
}
