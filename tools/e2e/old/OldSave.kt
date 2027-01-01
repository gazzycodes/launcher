package com.uruj.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.uruj.launcher.core.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Put into an older build by the test workflow: sets that build up the way someone would, and lets it save. MoveTest then looks at what the new app makes of it. */
@RunWith(AndroidJUnit4::class) class OldSave {
    @Test fun setUp() {
        val inst = InstrumentationRegistry.getInstrumentation(); val ctx = inst.targetContext; val dev = UiDevice.getInstance(inst); val desk = (ctx.applicationContext as LauncherApp).desk; val store = desk.store
        dev.executeShellCommand("cmd package set-home-activity ${ctx.packageName}/com.uruj.launcher.MainActivity"); dev.executeShellCommand("appwidget grantbind --package ${ctx.packageName} --user 0"); dev.pressHome(); Thread.sleep(6000)
        val apps = desk.apps.all.value!!.filter { it.pkg != ctx.packageName }; val k = apps.map { it.key }
        // two widgets of other apps, held by the old one for real
        val m = AppWidgetManager.getInstance(ctx); val host = AppWidgetHost(ctx, 0x4c55); val theirs = m.installedProviders.filter { it.configure == null }.take(2).map { p -> host.allocateAppWidgetId().also { id -> check(m.bindAppWidgetIdIfAllowed(id, p.provider)) { "not bound" } } }; check(theirs.size == 2)
        // a picture of their own behind home
        File(ctx.filesDir, "photo.jpg").outputStream().use { o -> android.graphics.Bitmap.createBitmap(600, 1300, android.graphics.Bitmap.Config.ARGB_8888).also { b -> android.graphics.Canvas(b).apply { drawColor(0xff205080.toInt()); drawCircle(300f, 400f, 220f, android.graphics.Paint().apply { color = 0xffffb040.toInt() }) } }.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, o) }; desk.loadPhoto()
        inst.runOnMainSync {
            store.update { it.copy(setupDone = true, home = k.take(9), hidden = setOf(k.last())) }
            store.change { it.copy(look = ReadyLooks.ALL[3]) }; store.change { it.group(k[1], k[0], "Daily") }; store.change { it.own(k[2]) { o -> o.copy(label = "Mine") } }; store.change { it.nudge(6, "clock", Nudge(12, -8)) }
            store.update { it.copy(clockColor = 0x33ccaa, saved = listOf(ReadyLooks.ALL[1], ReadyLooks.ALL[5]), scenes = listOf(Scene("night", "Night", ReadyLooks.ALL[4], from = 180, to = 181))) }
            store.update { it.copy(prefs = it.prefs.copy(gestures = it.prefs.gestures + mapOf("right" to "search", "double" to "shuffle"), edge = true, edgeLeft = true, edgeAt = 62, ring = true, ringSize = 44, ringDown = 58, badges = 1, clock24 = true, wallDim = 15)) }
            store.update { it.copy(prefs = it.prefs.copy(edgeItems = listOf(k[3], "tool:torch", k[4]), edgeLine = 80, ringKind = 3, ringColor = 0xff8800, shade = true, lights = true)) }
            store.change { it.copy(look = it.look.pin("layout", 11).pin("seconds", 1).pin("cols", 6).pin("rows", 8).pin("wall", 12)) }; store.change { it.size(k[3], 2, 1) }; store.change { it.size(k[2], 1, 2) }; store.change { it.trim("clock") { t -> t.copy(font = 6) } }; store.change { it.leave(k[5]) }
            store.change { it.copy(look = it.look.pin("dock", 1).pin("date", 1), board = listOf(BoardItem(-3, 86, cols = 2, at = BoardItem.GRID, kind = "battery:battery:bar"), BoardItem(theirs[0], 182, cols = 4, at = BoardItem.GRID), BoardItem(theirs[1], 240, cols = 2), BoardItem(-4, 182, cols = 4, kind = "graph::"))) }
            store.update { it.copy(pieces = mapOf(Piece.CARD to Piece(color = 0xff8800, clear = 30), Piece.PAGES to Piece(shape = 20)), prefs = it.prefs.copy(grow = true, lockHome = true, met = it.prefs.met + setOf("guide", "news0", "pay", "ring", "edge"))) }
        }
        // a slow phone takes its time to save, and a copy of a half finished setup would compare the wrong things
        val f = File(ctx.filesDir, "home.json"); var last = ""; val end = System.currentTimeMillis() + 40_000; while (System.currentTimeMillis() < end) { Thread.sleep(2500); val t = f.readText(); if (t == last && "Daily" in t) break; last = t }
        f.copyTo(File(ctx.getExternalFilesDir(null), "old.json"), overwrite = true)
    }
}
