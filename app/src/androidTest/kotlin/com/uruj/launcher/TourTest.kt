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
    private val inst = InstrumentationRegistry.getInstrumentation(); private val ctx = inst.targetContext; private val dev = UiDevice.getInstance(inst); private val pkg = ctx.packageName
    private val app get() = ctx.applicationContext as LauncherApp; private val store get() = app.desk.store
    private val dir = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
    private fun shot(n: String) { dev.waitForIdle(1500); Thread.sleep(500); dev.takeScreenshot(File(dir, "$n.png"), .5f, 80) }
    private fun tag(t: String, ms: Long = 5000): UiObject2 = dev.wait(Until.findObject(By.res(t)), ms) ?: run { shot("missing-${t.filter { it.isLetterOrDigit() }.take(20)}"); throw AssertionError("\"$t\" isn't on screen") }
    private fun has(t: String, ms: Long = 3000) = dev.wait(Until.hasObject(By.res(t)), ms) == true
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
        val key = store.state.value.home[2]; val name = app.desk.app(key)!!.name; dev.wait(Until.findObject(By.desc(name).pkg(pkg)), 3000)?.click() ?: fail("$name can't be tapped while editing"); Thread.sleep(500); tag("colour 1").click(); Thread.sleep(400); shot("33-one-icon"); assertEquals(1, store.state.value.own[key]?.color); dev.pressBack(); dev.pressBack(); dev.pressBack()
    }
    @Test fun e_apps() {
        ready(); look(ReadyLooks.ALL[0].pin("palette", 7)); tag("Apps").click(); tag("app list"); Thread.sleep(1500); shot("40-apps"); tag("App or command").click(); tag("App or command").text = "sett"; Thread.sleep(700); shot("41-search"); assertTrue(has("app Settings")); tag("App or command").text = "12*7"; Thread.sleep(500); shot("42-sum"); assertTrue(dev.hasObject(By.textContains("84")))
        tag("App or command").text = "more minimal"; Thread.sleep(500); shot("43-command"); tag("App or command").text = "most used"; Thread.sleep(700); shot("44-most-used"); tag("App or command").text = "settings"; Thread.sleep(500); tag("app Settings").click(); assertTrue("Settings opens", dev.wait(Until.hasObject(By.pkg("com.android.settings")), 8000) == true); home(); assertTrue("home comes back clean", has("Apps"))
    }
    @Test fun f_holdAndFolder() {
        ready(); look(ReadyLooks.ALL[0]); Thread.sleep(700); val (a, b) = store.state.value.home.let { it[0] to it[1] }; dev.findObject(By.desc(app.desk.app(a)!!.name).pkg(pkg)).longClick(); tag("Style this icon"); shot("50-hold"); dev.pressBack()
        ui { store.change { it.group(b, a, "Folder") } }; Thread.sleep(900); shot("51-folder"); dev.findObject(By.desc("Folder").pkg(pkg)).click(); tag("Change").click(); tag("Folder name").text = "Daily"; Thread.sleep(500); shot("52-folder-open"); dev.pressBack(); Thread.sleep(600); assertEquals("Daily", store.state.value.folders.values.first().name); ui { store.undo() }
    }
    @Test fun g_dragToReorder() {
        ready(); look(ReadyLooks.ALL[0]); Thread.sleep(900); val h = store.state.value.home; val from = dev.findObject(By.desc(app.desk.app(h[0])!!.name).pkg(pkg)).visibleCenter; val to = dev.findObject(By.desc(app.desk.app(h[4])!!.name).pkg(pkg)).visibleBounds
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
}
