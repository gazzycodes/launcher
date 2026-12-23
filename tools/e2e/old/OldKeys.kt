package com.uruj.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class) class OldKeys {
    private val inst = InstrumentationRegistry.getInstrumentation(); private val ctx = inst.targetContext; private val dev = UiDevice.getInstance(inst); private val pkg = ctx.packageName; private val bad = mutableListOf<String>()
    private fun sh(c: String) = dev.executeShellCommand(c); private fun keys() = "mInputShown=true" in sh("dumpsys input_method")
    private fun see(w: String) { Thread.sleep(2600); val k = keys(); val f = dev.currentPackageName; val m = "${android.os.Build.VERSION.SDK_INT} $w: ${if (k) "KEYBOARD UP" else "clean"} front=$f"; android.util.Log.i("Tour", m); if (k) { bad += m; dev.takeScreenshot(java.io.File(ctx.getExternalFilesDir(null), "keys-" + w.filter { it.isLetterOrDigit() } + ".png"), .5f, 80); if (f == pkg) { dev.pressBack(); Thread.sleep(900); if (keys()) android.util.Log.i("Tour", "   back doesn't clear it") } } }
    private fun swipe() { dev.swipe(dev.displayWidth / 2, dev.displayHeight - 4, dev.displayWidth / 2, (dev.displayHeight * .35f).toInt(), 12); Thread.sleep(1500) }
    private fun chat() { sh("am start -W -f 0x10008000 -n $pkg.test/com.uruj.launcher.Typer --es as chat"); Thread.sleep(2200); android.util.Log.i("Tour", "chat keys=${keys()}") }
    private fun list(): UiObject2? { dev.findObject(By.res("Apps"))?.click(); Thread.sleep(1200); val f = dev.wait(Until.findObject(By.res("App or command")), 3000); f?.click(); Thread.sleep(1800); android.util.Log.i("Tour", "list keys=${keys()}"); return f }
    @Test fun walk() {
        val desk = (ctx.applicationContext as LauncherApp).desk; sh("cmd package set-home-activity $pkg/com.uruj.launcher.MainActivity"); inst.runOnMainSync { desk.store.update { it.copy(setupDone = true) } }; dev.pressHome(); Thread.sleep(5000)
        runCatching { Class.forName("com.uruj.launcher.ui.Meet").let { c -> c.getDeclaredMethod("setQuiet", Boolean::class.java).invoke(c.getField("INSTANCE").get(null), true) } }
        for (g in listOf(false, true)) { if (android.os.Build.VERSION.SDK_INT < 29 && g) break
            sh("cmd overlay enable-exclusive --category com.android.internal.systemui.navbar." + if (g) "gestural" else "threebutton"); Thread.sleep(4500); dev.pressHome(); Thread.sleep(1500); val go = { if (g) swipe() else dev.pressHome(); Unit }; val n = if (g) "swipe" else "button"
            chat(); go(); see("$n, first chat"); chat(); go(); go(); see("$n, first chat, twice")
            list(); go(); see("$n, typing in the list"); go(); see("$n, and once more")
            list()?.text = "clock"; Thread.sleep(900); dev.pressBack(); Thread.sleep(400); go(); see("$n, back then home from the list")
            for (r in 1..2) { list()?.text = "clock"; Thread.sleep(900); dev.findObject(By.res(java.util.regex.Pattern.compile("app .*")))?.click(); Thread.sleep(2500); go(); see("$n, searched app $r"); go(); see("$n, searched app $r, once more") }
            sh("am start -W -f 0x10008000 -n $pkg.test/com.uruj.launcher.Typer --es as plain"); Thread.sleep(1000); go(); see("$n, plain app after that"); chat(); go(); see("$n, chat after that"); chat(); dev.pressBack(); Thread.sleep(700); go(); see("$n, chat, keyboard closed")
            dev.findObject(By.res("Apps"))?.click(); Thread.sleep(1200); go(); see("$n, list without typing"); chat(); sh("input keyevent 26"); Thread.sleep(1500); sh("input keyevent 224"); sh("wm dismiss-keyguard"); Thread.sleep(1500); go(); see("$n, chat, screen off and on")
        }
        if (bad.isNotEmpty()) fail(bad.joinToString("\n", "\n"))
    }
}
