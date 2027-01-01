package com.urujlabs.unplain

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import kotlin.random.Random

/** Someone in a hurry: everything is pressed and swiped before the last thing has finished. Whatever happens, a moment later nothing may be halfway. */
@RunWith(AndroidJUnit4::class) @FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RushTest : Walk() {
    private fun act(a: Int) = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).performGlobalAction(a)
    private val every = Prefs(met = setOf("pay", "ring"), gestures = Prefs.DEFAULT_GESTURES + mapOf("right" to "search", "down" to "notifications"), shade = true)
    /** In its place within about two seconds of the last touch, on a slow test phone, and staying there. */
    private fun rested(why: String): Boolean { Thread.sleep(900); val end = System.currentTimeMillis() + 1400; var s = MainActivity.astray(); while (s.isNotEmpty() && System.currentTimeMillis() < end) { Thread.sleep(100); s = MainActivity.astray() }; if (s.isEmpty()) { Thread.sleep(400); s = MainActivity.astray() }; 
        // an app came to the front after all, so home stands still behind it. Whether it is whole again when it's back is asked right after this
        if (s.isNotEmpty() && front != pkg) { say("$why: an app is in front, home waits behind it"); return true }
        if (s.isNotEmpty()) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(50)); say("BAD $why: $s"); wrong += "$why: $s" }; return s.isEmpty() }
    private fun page(k: String) { when (k) { "list" -> list(); "board" -> { Finger(w * .85f, h * .5f).to(w * .15f, h * .5f, 200).up(); tag("Add") }; else -> { Finger(w * .5f, h * .35f).to(w * .5f, h * .9f, 200).up(); tag("shade") } }; Thread.sleep(500) }

    /** The very thing that was seen on a real phone: the list hung halfway, because the finger was still down when home was asked for. */
    @Test fun a_fingerOutlivesHome() {
        ready(p = every); for (k in listOf("list", "board", "shade")) for (end in listOf("taken", "lifted")) for (by in listOf("home", "back")) { page(k); val up = k == "shade"
            val f = if (up) Finger(w * .5f, h * .8f).to(w * .5f, h * .55f, 160) else if (k == "board") Finger(w * .3f, h * .6f).to(w * .6f, h * .6f, 160) else Finger(w * .5f, h * .4f).to(w * .5f, h * .6f, 160)
            act(if (by == "home") AccessibilityService.GLOBAL_ACTION_HOME else AccessibilityService.GLOBAL_ACTION_BACK); Thread.sleep(90); if (up) f.to(w * .5f, h * .5f, 100) else if (k == "board") f.to(w * .68f, h * .6f, 100) else f.to(w * .5f, h * .66f, 100); if (end == "taken") f.gone() else f.lift()
            rested("$k, $by with a finger down that is $end"); button(); clean("home after $k, $by, $end") }
        // from home: half a pull, and then everything at once
        for (end in listOf("taken", "lifted")) { val f = Finger(w * .5f, h * .75f).to(w * .5f, h * .5f, 160); act(AccessibilityService.GLOBAL_ACTION_HOME); Thread.sleep(90); f.to(w * .5f, h * .42f, 90); if (end == "taken") f.gone() else f.lift(); rested("half a pull, home, then $end"); button(); clean("home after half a pull, $end") }
    }
    /** Android 12 and later can photograph a page while it scrolls, and a page that closed meanwhile stopped the whole launcher. */
    @Test fun aa_longScreenshots() { if (sdk < 31) return; ready(p = every)
        fun offered(): Int { var n = 0; ui { n = LongShots.offered(w.toInt(), h.toInt()) }; Thread.sleep(300); return n }
        list(); assertEquals("a page that may close can't be photographed while it scrolls", 0, offered()); tag("Settings").click(); tag("Gestures"); assertEquals(0, offered()); home()
        // as someone would: a screenshot on the way home
        for (i in 0..5) { Finger(w * .8f, h * .7f).to(w * .8f, h * .25f, 220).up() /* the little preview of the last one may lie over the Apps button */; assertTrue("the list is there", has("app list")); sh("input keyevent 120"); Thread.sleep(150L * i); button(); Thread.sleep(700) }; Thread.sleep(8000); clean("home after screenshots on the way") }
    /** Sheets and pages that follow a finger come back when it is taken away. */
    @Test fun b_sheets() {
        ready(p = every); fun hold(what: String, tag: String, open: () -> Unit, x: Float, y: Float, dx: Float, dy: Float) { open(); val was = tag(tag).visibleBounds; Thread.sleep(500); val at = tag(tag).visibleBounds; for (n in 1..2) { val f = Finger(x, y).to(x + dx, y + dy, 200); f.gone(); Thread.sleep(1300); val now = look(By.res(tag), 1500)?.visibleBounds; if (now == null || kotlin.math.abs(now.top - at.top) > 6 || kotlin.math.abs(now.left - at.left) > 6) { shot("bad-sheet-$n-" + what.filter { it.isLetter() }); wrong += "$what hangs at $now, was $at ($was)" } }; button(); clean("home after $what") }
        val icon = look(By.desc(java.util.regex.Pattern.compile(app.desk.app(store.state.value.home[0])!!.name + ".*")).pkg(pkg), 4000)!!.visibleCenter
        hold("the sheet of a held app", "Style this icon", { Finger(icon.x.toFloat(), icon.y.toFloat()).hold().up(); tag("Style this icon") }, w * .5f, h * .8f, 0f, h * .08f)
        hold("the dials", "Shuffle", { tag("Style").click(); tag("Shuffle") }, w * .5f, h * .5f, 0f, h * .08f)
        hold("a settings page", "Gestures", { list(); tag("Settings").click(); tag("Gestures") }, w * .3f, h * .5f, w * .2f, 0f)
    }
    private fun rush(seed: Int, times: Int) {
        val r = Random(seed * 1000 + sdk)
        fun any(a: Float, b: Float) = a + r.nextFloat() * (b - a)
        fun wait() { Thread.sleep(r.nextLong(0, 260)) }
        ready(p = every); if (sdk >= 29) nav(seed % 2 == 0); val names = app.desk.apps.all.value!!.filter { it.pkg != pkg }
        repeat(times) { n -> val log = StringBuilder(); repeat(r.nextInt(3, 8)) { val op = r.nextInt(14); log.append(op).append(' ')
            when (op) {
                0, 1 -> act(AccessibilityService.GLOBAL_ACTION_HOME)
                2 -> act(AccessibilityService.GLOBAL_ACTION_BACK)
                3 -> Finger(w / 2, h - 5).to(w / 2 + any(-60f, 60f), any(h * .3f, h * .7f), r.nextLong(60, 220)).lift() // Android's own way home
                4 -> Finger(w * .5f, h * .75f).to(w * .5f, h * .2f, r.nextLong(50, 200)).lift()
                5 -> { val f = Finger(any(w * .2f, w * .8f), any(h * .3f, h * .8f)); f.to(f.x + any(-w * .15f, w * .15f), any(h * .1f, h * .9f), r.nextLong(50, 260)); if (r.nextBoolean()) f.gone() else f.lift() }
                6 -> { val f = Finger(any(w * .2f, w * .8f), any(h * .3f, h * .8f)); f.to(any(w * .05f, w * .95f), f.y + any(-60f, 60f), r.nextLong(50, 260)); if (r.nextBoolean()) f.gone() else f.lift() }
                7 -> Finger(w * .5f, h * .35f).to(w * .5f, h * .85f, r.nextLong(50, 200)).lift()
                8 -> { val f = Finger(any(w * .2f, w * .5f), any(h * .4f, h * .7f)); f.to(f.x, f.y + any(-300f, 300f), 80); f.second(any(w * .5f, w * .9f), any(h * .4f, h * .7f), any(-200f, 200f), any(-400f, 400f), r.nextBoolean()) }
                9 -> { val f = Finger(w * .5f, h * .7f).to(w * .5f, any(h * .4f, h * .6f), 90); act(if (r.nextBoolean()) AccessibilityService.GLOBAL_ACTION_HOME else AccessibilityService.GLOBAL_ACTION_BACK); wait(); f.to(w * .5f, any(h * .2f, h * .8f), 90); if (r.nextBoolean()) f.gone() else f.lift() }
                10 -> dev.click((w * any(.1f, .9f)).toInt(), (h * any(.15f, .85f)).toInt())
                11 -> { val a = names[r.nextInt(names.size)]; ui { app.desk.apps.open(a, null) } }
                12 -> ctx.startActivity(android.content.Intent().setClassName("$pkg.test", "com.urujlabs.unplain.Typer").putExtra("as", if (r.nextBoolean()) "chat" else "plain").addFlags(0x10008000))
                else -> dev.click((w * .4f).toInt(), (h * .9f).toInt()) // where the Apps button is
            }; wait() }
            // where it ended up, whatever that is, is whole
            if (front == pkg) rested("rush $seed.$n [$log]"); button(); Thread.sleep(300); if (front != pkg) button(); if (MainActivity.where.startsWith("Setup") || MainActivity.where.startsWith("Deck")) button()
            clean("home after rush $seed.$n [$log]"); if (store.state.value.look != ReadyLooks.ALL[3] || store.state.value.board.isNotEmpty()) { ui { store.update { it.copy(look = ReadyLooks.ALL[3], board = emptyList()) } }; button(); Thread.sleep(700); remember() } }
        nav(false)
    }
    @Test fun c_rushOne() = rush(1, 26)
    @Test fun d_rushTwo() = rush(2, 26)
    /** One tap is enough, at whatever moment it comes. Around a second after home is back the list is laid out unseen, so most taps come then. */
    @Test fun f_everyTap() {
        ready(p = every); val r = Random(5 + sdk); var lost = 0; if (sdk >= 29) nav(true)
        repeat(70) { n -> val b = tag("Apps").visibleCenter; act(AccessibilityService.GLOBAL_ACTION_HOME); val ms = r.nextLong(300, 1900); Thread.sleep(ms); val f = Finger(b.x.toFloat(), b.y.toFloat()); Thread.sleep(r.nextLong(20, 120)); f.lift()
            val end = System.currentTimeMillis() + 3000; while (MainActivity.where.let { !it.startsWith("All") } && System.currentTimeMillis() < end) Thread.sleep(50)
            if (!MainActivity.where.startsWith("All")) { lost++; shot("bad-tap-$n"); say("BAD tap $n after $ms ms: ${MainActivity.where} ${MainActivity.astray()}") } else { Thread.sleep(r.nextLong(100, 700)); if (r.nextBoolean()) act(AccessibilityService.GLOBAL_ACTION_BACK) else act(AccessibilityService.GLOBAL_ACTION_HOME); val e2 = System.currentTimeMillis() + 3000; while (!atHome() && System.currentTimeMillis() < e2) Thread.sleep(50); Thread.sleep(500) } }
        say("$lost of 70 taps were lost"); nav(false); // the test phone itself drops about one touch in three hundred before it gets here
        if (lost > 1) wrong += "$lost of 70 taps on Apps were lost"
    }
    /** The same hurry with what lies over other apps. */
    @Test fun e_overAnApp() {
        ready(p = every.copy(edge = true, edgeAt = 50, ring = sdk >= 34, edgeItems = listOf("tool:torch", "tool:sound"))); sh("appops set $pkg SYSTEM_ALERT_WINDOW allow"); Thread.sleep(400); ui { Above.check(ctx) }; button(); Thread.sleep(800); remember(); val r = Random(77 + sdk); val u = Over.spotAt(app, Over.hole(app)); val d = ctx.resources.displayMetrics.density; fun wait() { Thread.sleep(r.nextLong(0, 260)) }
        repeat(16) { n -> open("plain"); val log = StringBuilder(); repeat(r.nextInt(2, 6)) { val op = r.nextInt(7); log.append(op).append(' ')
            when (op) {
                0 -> { val f = Finger(u.exactCenterX(), u.exactCenterY()).to(u.exactCenterX(), h * (.2f + r.nextFloat() * .7f), r.nextLong(60, 240)); if (r.nextBoolean()) f.gone() else f.lift() }
                1 -> { val f = Finger(w - 5, h * .5f).to(w - (20 + r.nextInt(120)) * d, h * .5f, r.nextLong(60, 200)); if (r.nextBoolean()) f.gone() else f.lift() }
                2 -> dev.click(u.centerX(), u.centerY())
                3 -> { val f = Finger(w * .5f, h * .8f).to(w * .5f, h * (.3f + r.nextFloat() * .4f), r.nextLong(60, 240)); if (r.nextBoolean()) f.gone() else f.lift() }
                4 -> act(AccessibilityService.GLOBAL_ACTION_BACK)
                5 -> { val f = Finger(u.exactCenterX(), u.exactCenterY()).to(u.exactCenterX(), h * .5f, 120); act(AccessibilityService.GLOBAL_ACTION_HOME); wait(); f.to(u.exactCenterX(), h * .7f, 80); f.lift() }
                else -> { val f = Finger(w - 5, h * .5f).to(w - 60 * d, h * .5f, 100); act(AccessibilityService.GLOBAL_ACTION_HOME); wait(); f.lift() }
            }; wait() }
            Thread.sleep(1500); left().firstOrNull { "half" in it }?.let { shot("bad-over-$n"); wrong += "over an app $n [$log]: $it" }; button(); clean("home after over an app $n [$log]") }
        sh("appops set $pkg SYSTEM_ALERT_WINDOW deny"); ui { Above.check(ctx) }
    }
}

/** In a class of its own, because Android 9 doesn't know these and would refuse the whole test. */
@android.annotation.TargetApi(31)
private object LongShots { fun offered(w: Int, h: Int): Int { var n = 0; for (v in android.view.inspector.WindowInspector.getGlobalWindowViews().filter { it.width > w / 2 && it.height > h / 2 }) v.dispatchScrollCaptureSearch(Rect(0, 0, v.width, v.height), android.graphics.Point(0, 0), java.util.function.Consumer { _: android.view.ScrollCaptureTarget -> n++ }); return n } }
