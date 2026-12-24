package com.uruj.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.uruj.launcher.core.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Put into an older build by the test workflow: sets that build up the way someone would, and lets it save. UpdateTest then looks at what the new build makes of it. */
@RunWith(AndroidJUnit4::class) class OldSave {
    @Test fun setUp() {
        val inst = InstrumentationRegistry.getInstrumentation(); val ctx = inst.targetContext; val dev = UiDevice.getInstance(inst); val desk = (ctx.applicationContext as LauncherApp).desk; val store = desk.store
        dev.executeShellCommand("cmd package set-home-activity ${ctx.packageName}/com.uruj.launcher.MainActivity"); dev.pressHome(); Thread.sleep(6000)
        val apps = desk.apps.all.value!!.filter { it.pkg != ctx.packageName }; val k = apps.map { it.key }
        inst.runOnMainSync {
            store.update { it.copy(setupDone = true, home = k.take(9), hidden = setOf(k.last())) }
            store.change { it.copy(look = ReadyLooks.ALL[3]) }; store.change { it.group(k[1], k[0], "Daily") }; store.change { it.own(k[2]) { o -> o.copy(label = "Mine") } }; store.change { it.nudge(6, "clock", Nudge(12, -8)) }
            store.update { it.copy(clockColor = 0x33ccaa, saved = listOf(ReadyLooks.ALL[1], ReadyLooks.ALL[5]), scenes = listOf(Scene("night", "Night", ReadyLooks.ALL[4], from = 1320, to = 360)), board = listOf(BoardItem(-3, 86, cols = 2, at = BoardItem.TOP, kind = "battery:battery:bar"), BoardItem(-4, 182, cols = 4, kind = "graph::"))) }
            store.update { it.copy(prefs = it.prefs.copy(gestures = it.prefs.gestures + mapOf("right" to "search", "double" to "shuffle"), edge = true, edgeLeft = true, edgeAt = 62, ring = true, ringSize = 44, ringDown = 58, badges = 1, clock24 = true, wallDim = 15)) }
            /*MORE*/
            /*GRID*/
            /*NINE*/
        }
        // a slow phone takes its time to save, and a copy of a half finished setup would compare the wrong things
        val f = File(ctx.filesDir, "home.json"); var last = ""; val end = System.currentTimeMillis() + 40_000; while (System.currentTimeMillis() < end) { Thread.sleep(2500); val t = f.readText(); if (t == last && "Daily" in t) break; last = t }
        f.copyTo(File(ctx.getExternalFilesDir(null), "old.json"), overwrite = true)
    }
}
