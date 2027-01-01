package com.urujlabs.unplain

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import org.junit.*
import org.junit.Assert.*
import java.io.File
import kotlin.math.abs

/** Hands and eyes for the walks through an ordinary day. */
abstract class Walk {
    protected val inst = InstrumentationRegistry.getInstrumentation(); protected val ctx = inst.targetContext; protected val dev = run { Configurator.getInstance().uiAutomationFlags = android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES; UiDevice.getInstance(inst) }; protected val pkg = ctx.packageName
    protected val app get() = ctx.applicationContext as LauncherApp; protected val store get() = app.desk.store; protected val dir = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
    @get:Rule val seen = object : org.junit.rules.TestWatcher() { override fun failed(e: Throwable, d: org.junit.runner.Description) { val n = "fail-" + d.methodName; runCatching { shot(n) }; runCatching { dev.dumpWindowHierarchy(File(dir, "$n.xml")) }; runCatching { File(dir, "$n.txt").writeText("$e\npage ${MainActivity.where}\n" + sh("dumpsys window windows").lines().filter { "Window #" in it || "mFrame" in it || "fl=" in it || "isVisible" in it }.joinToString("\n") + "\n" + sh("dumpsys input_method").lines().take(90).joinToString("\n")) } } }
    protected fun shot(n: String) { dev.waitForIdle(1500); Thread.sleep(400); dev.takeScreenshot(File(dir, "$n.png"), .5f, 80) }
    protected fun say(t: String) = android.util.Log.i("Tour", t)
    protected fun sh(l: String) = dev.executeShellCommand(l).trim()
    private fun fresh() { runCatching { val a = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); a.serviceInfo = a.serviceInfo } }
    protected fun look(b: BySelector, ms: Long): UiObject2? { val end = System.currentTimeMillis() + ms; while (true) { fresh(); dev.findObject(b)?.let { return it }; if (System.currentTimeMillis() > end) return null; Thread.sleep(120) } }
    protected fun tag(t: String, ms: Long = 6000): UiObject2 = look(By.res(t), ms) ?: throw AssertionError("\"$t\" isn't on screen")
    protected fun has(t: String, ms: Long = 3000) = look(By.res(t), ms) != null
    protected fun gone(t: String, ms: Long = 3000): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { fresh(); if (dev.findObject(By.res(t)) == null) return true; Thread.sleep(100) }; return false }
    protected fun ui(f: () -> Unit) { inst.runOnMainSync(f); inst.waitForIdleSync() }
    protected fun look(k: Look) = ui { store.change { it.copy(look = k) } }
    protected val w get() = dev.displayWidth.toFloat(); protected val h get() = dev.displayHeight.toFloat(); protected val sdk = Build.VERSION.SDK_INT
    protected val front get() = dev.currentPackageName

    /** One finger with a clock of its own, so a slow emulator doesn't turn a flick into a crawl. */
    protected inner class Finger(var x: Float, var y: Float, private val t0: Long = android.os.SystemClock.uptimeMillis()) { private var t = t0
        private fun send(a: Int) { val e = android.view.MotionEvent.obtain(t0, t, a, x, y, 0); e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(e, true); e.recycle() }
        init { send(android.view.MotionEvent.ACTION_DOWN) }
        fun to(nx: Float, ny: Float, ms: Long = 300): Finger { val n = (ms / 16).toInt().coerceAtLeast(2); val sx = x; val sy = y; for (i in 1..n) { x = sx + (nx - sx) * i / n; y = sy + (ny - sy) * i / n; t += ms / n; val early = t - android.os.SystemClock.uptimeMillis(); if (early > 0) Thread.sleep(early); send(android.view.MotionEvent.ACTION_MOVE) }; return this }
        /** Android takes the finger away, as it does for its own swipes. */
        fun gone() { t += 2; send(android.view.MotionEvent.ACTION_CANCEL); Thread.sleep(120) }
        fun lift() { t += 2; send(android.view.MotionEvent.ACTION_UP) }
        /** A second finger comes down, both move by ([dx], [dy]), and one after the other leaves. */
        fun second(ox: Float, oy: Float, dx: Float, dy: Float, firstLeaves: Boolean) { val sx = x; val sy = y; fun both(a: Int, k: Float) { t += 16; val pp = Array(2) { i -> android.view.MotionEvent.PointerProperties().apply { id = i; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER } }; val pc = Array(2) { i -> android.view.MotionEvent.PointerCoords().apply { this.x = (if (i == 0) sx else ox) + dx * k; this.y = (if (i == 0) sy else oy) + dy * k; pressure = 1f; size = 1f } }; val e = android.view.MotionEvent.obtain(t0, t, a, 2, pp, pc, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0); inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(e, true); e.recycle() }
            val at = 1 shl android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT; both(android.view.MotionEvent.ACTION_POINTER_DOWN or at, 0f); for (i in 1..8) both(android.view.MotionEvent.ACTION_MOVE, i / 8f); both(android.view.MotionEvent.ACTION_POINTER_UP or (if (firstLeaves) 0 else at), 1f); if (!firstLeaves) { x = sx + dx; y = sy + dy; lift() } else { t += 8; val pp = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 1; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER }); val pc = arrayOf(android.view.MotionEvent.PointerCoords().apply { this.x = ox + dx; this.y = oy + dy; pressure = 1f; size = 1f }); val e = android.view.MotionEvent.obtain(t0, t, android.view.MotionEvent.ACTION_UP, 1, pp, pc, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0); inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).injectInputEvent(e, true); e.recycle() } }
        fun up() { t += 2; send(android.view.MotionEvent.ACTION_UP); Thread.sleep(500) }
        fun hold(ms: Long = 900): Finger { Thread.sleep(ms); t = android.os.SystemClock.uptimeMillis(); return this }
    }

    // ---- what is really on screen ----
    private val typist by lazy { sh("settings get secure default_input_method").substringBefore('/') }
    /** Whether a keyboard is on screen. Android's own record and the windows a person would see both count. */
    protected fun keys(): Boolean { fresh(); val said = sh("dumpsys input_method").let { "mInputShown=true" in it }; val seen = runCatching { inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD && android.graphics.Rect().also { r -> it.getBoundsInScreen(r) }.height() > dev.displayHeight / 6 } }.getOrDefault(false); return said || seen }
    protected fun keysUp(why: String) { val end = System.currentTimeMillis() + 7000; while (!keys()) { if (System.currentTimeMillis() > end) fail("$why: the keyboard should be up"); Thread.sleep(150) }; Thread.sleep(500) }
    private var calm: Bitmap? = null
    private fun small(): Bitmap { val b = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot()!!; return Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), 45, 100, true) }
    /** How home looks when all is well. Every later visit has to look like it. */
    protected fun remember() { Thread.sleep(1200); calm = small() }
    /** The part of the screen that looks different from [remember], in percent. The status bar and the clock may change. */
    private fun off(): Int { val a = calm ?: return 0; val b = small(); var n = 0; for (y in 4 until 97) for (x in 0 until 45) { val p = a.getPixel(x, y); val q = b.getPixel(x, y); if (abs(Color.red(p) - Color.red(q)) + abs(Color.green(p) - Color.green(q)) + abs(Color.blue(p) - Color.blue(q)) > 60) n++ }; return n * 100 / (93 * 45) }
    /** Home, and nothing but home: in front, no keyboard, no page, sheet, card or panel left over, and the same picture as before. It has to stay so, too. */
    protected fun clean(why: String) {
        val end = System.currentTimeMillis() + 9000; var bad: String; while (true) { fresh()
            bad = when { front != pkg -> "$front is in front"; keys() -> "the keyboard is up"; !atHome() || " over null" !in MainActivity.where -> "still open: ${MainActivity.where}"; dev.findObject(By.res("Apps")) == null -> "home's buttons aren't there"; left().isNotEmpty() -> "left over: ${left()}"; off() > 14 -> "home looks different: ${off()}%"; else -> "" }
            if (bad.isEmpty()) break; if (System.currentTimeMillis() > end) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(40)); say("BAD $why: $bad"); wrong += "$why: $bad"; return }; Thread.sleep(200) }
        Thread.sleep(1100); if (keys() || front != pkg) { shot("bad-later-" + why.filter { it.isLetterOrDigit() }.take(40)); say("BAD $why: later"); wrong += "$why: clean at first, then ${if (keys()) "the keyboard came up" else front}" } else say("good $why") }
    protected fun atHome() = MainActivity.where.matches(Regex("^\\S*None@\\S* over .*"))
    /** Everything that went wrong, so one fault doesn't hide the next. */
    protected val wrong = mutableListOf<String>()
    @After open fun all() { ui { store.update { it.copy(prefs = Prefs(met = setOf("guide", "news13")), board = emptyList()) } }; if (wrong.isNotEmpty()) fail(wrong.joinToString("\n", "\n")) }
    /** What the launcher still draws over everything, apart from the ring and the thin line at the edge. */
    protected fun left(): List<String> = com.urujlabs.unplain.Above.open()

    // ---- ways to go home ----
    protected val swipes get() = sh("settings get secure navigation_mode") == "2"
    protected fun nav(gestures: Boolean) { if (sdk < 29 || swipes == gestures) return; sh("cmd overlay enable-exclusive --category com.android.internal.systemui.navbar." + if (gestures) "gestural" else "threebutton"); Thread.sleep(4500); settle(); remember() }
    protected fun button() { dev.pressHome(); Thread.sleep(500) }
    protected fun swipe() { fun go() { dev.swipe((w / 2).toInt(), h.toInt() - 4, (w / 2).toInt(), (h * .4f).toInt(), 14); Thread.sleep(1500) }; go(); var n = 0; while (n++ < 3 && (front != pkg && front?.contains("nexuslauncher") == false || front == pkg && !atHome())) { say("Android let that swipe pass, so once more"); go() }; if (front != pkg && front?.contains("nexuslauncher") != false) { say("that swipe ended in the recent apps"); button() } else if (sdk >= 29 && atHome() && dev.findObject(By.text("Screenshot")) != null) { say("that swipe ended in the recent apps, seen"); button() } }
    protected fun home() { button(); dev.wait(Until.hasObject(By.pkg(pkg)), 5000); Thread.sleep(600) }
    protected fun settle() { home(); if (keys()) { dev.pressBack(); Thread.sleep(600) }; home() }
    protected fun ready(k: Look = ReadyLooks.ALL[3], p: Prefs = Prefs(met = setOf("pay", "ring"))) { com.urujlabs.unplain.ui.Meet.quiet = true; sh("settings delete secure enabled_accessibility_services"); sh("settings put secure immersive_mode_confirmations confirmed"); ui { store.update { it.copy(setupDone = true, prefs = p, board = emptyList()) } }; sh("cmd package set-home-activity $pkg/com.urujlabs.unplain.MainActivity"); look(k); settle(); remember() }
    protected fun open(a: String) { sh("am start -W -f 0x10008000 -n $pkg.test/com.urujlabs.unplain.Typer --es as $a"); dev.wait(Until.hasObject(By.pkg("$pkg.test")), 6000); Thread.sleep(700); if ("chat" in a) keysUp("in the other app") }
    /** Android 12's test phone now and then sends one Back press more than there were swipes, seconds late, and that closes the list again. */
    protected fun list() { tag("Apps").click(); if (look(By.res("app list"), 4000) == null && atHome()) { say("the list was closed again by a late Back press, so once more"); tag("Apps").click() }; tag("app list"); Thread.sleep(500) }
    protected fun typing() { list(); tag("App or command").click(); keysUp("in the list") }
    protected fun off(ms: Long = 1500) { sh("input keyevent 223"); Thread.sleep(ms) }
    protected fun on() { sh("input keyevent 224"); Thread.sleep(600); sh("wm dismiss-keyguard"); Thread.sleep(1200) }
}
