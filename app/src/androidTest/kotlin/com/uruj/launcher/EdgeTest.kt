package com.uruj.launcher

import android.content.Intent
import android.graphics.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.uruj.launcher.core.*
import com.uruj.launcher.draw.Lights
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import kotlin.random.Random

/** The lights along the edges, the pages that ask before Android does, and codes read from pictures. */
@RunWith(AndroidJUnit4::class) @FixMethodOrder(MethodSorters.NAME_ASCENDING) class EdgeTest : Walk() {
    private val listener = "$pkg/com.uruj.launcher.data.Alerts"
    private fun drawOver(on: Boolean) { sh("appops set $pkg SYSTEM_ALERT_WINDOW ${if (on) "allow" else "deny"}"); Thread.sleep(400); ui { Above.check(ctx) }; Thread.sleep(500) }
    private fun hear(on: Boolean) { sh("cmd notification ${if (on) "allow" else "disallow"}_listener $listener"); Thread.sleep(1500) }
    private fun post(id: Int, more: String = "") { sh("am broadcast -n $pkg.test/com.uruj.launcher.Poster --ei id $id --ei color ${0xffff7722.toInt()} $more") }
    private fun wait(ms: Long, f: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (f()) return true; Thread.sleep(40) }; return f() }
    private fun set(p: Prefs) { ui { store.update { it.copy(prefs = p) } }; Thread.sleep(500) }
    private fun down(t: String): UiObject2 { repeat(12) { look(By.res(t), 500)?.let { if (it.visibleBounds.height() > 40 && it.visibleBounds.bottom < h * .93f) return it }; Finger(w * .5f, h * .8f).to(w * .5f, h * .52f, 400).hold(80).up() }; return tag(t) }
    private fun along(t: String, near: String): UiObject2 { repeat(4) { look(By.res(t), 500)?.let { if (it.visibleBounds.width() > 60) return it }; val y = tag(near).visibleBounds.exactCenterY(); Finger(w * .8f, y).to(w * .35f, y, 400).hold(80).up() }; return tag(t) }
    private val met = setOf("pay", "ring")
    /** How much of the screen's outermost edge is coloured, in percent, and how much of the middle changed since [was]. */
    private fun screen() = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot()!!.copy(Bitmap.Config.ARGB_8888, false)!!
    private fun differs(a: Int, b: Int) = kotlin.math.abs(Color.red(a) - Color.red(b)) + kotlin.math.abs(Color.green(a) - Color.green(b)) + kotlin.math.abs(Color.blue(a) - Color.blue(b)) > 40
    private fun edge(a: Bitmap, b: Bitmap): Int { var n = 0; var all = 0; for (y in a.height / 6 until a.height * 5 / 6 step 5) for (x in listOf(2, 5, a.width - 6, a.width - 3)) { all++; if (differs(a.getPixel(x, y), b.getPixel(x, y))) n++ }; return n * 100 / all }

    @Test fun a_editor() {
        ready(p = Prefs(met = met)); drawOver(false); hear(false); tag("Apps").click(); tag("Settings").click(); down("Over other apps").click(); down("Edge lights").click(); assertTrue("it says what it needs first", has("Agree")); assertTrue(has("Not now")); shot("a0-asks"); tag("Not now").click(); assertTrue("back where it was asked", has("Edge lights")); assertTrue(store.state.value.prefs.lights)
        drawOver(true); hear(true); down("Change the lights").click(); tag("light stage"); Thread.sleep(700); shot("a1-editor"); for (n in listOf("Ringing", "Charging")) { tag(n).click(); Thread.sleep(700); shot("a2-$n") }
        along("Comets", "Glow").click(); Thread.sleep(300); assertEquals(Lights.COMETS, store.state.value.prefs.lightKind); down("Sides").click(); Thread.sleep(200); assertEquals(1, store.state.value.prefs.lightWhere); down("My own").let { }; along("My own", "White").click(); Thread.sleep(300); assertNotNull(store.state.value.prefs.lightColor); shot("a3-own"); down("Wake the dark screen").click(); Thread.sleep(300); assertTrue(store.state.value.prefs.lightLocked); down("Open display settings"); shot("a4-honest"); down("Start again"); shot("a5-end")
        val was = screen(); down("Play it on the real screen").click(); assertTrue("they show on the real screen", wait(3000) { Above.lit }); Thread.sleep(700); shot("a6-real"); assertTrue("at the edges: ${edge(was, screen())}%", edge(was, screen()) > 10); assertTrue("and go", wait(6000) { !Above.lit }); down("Start again").click(); Thread.sleep(300); assertEquals(Prefs().lightKind, store.state.value.prefs.lightKind); assertFalse(store.state.value.prefs.lightLocked); dev.pressBack(); assertTrue(has("Change the lights")); home()
        for (i in ReadyLooks.ALL.indices) { look(ReadyLooks.ALL[i]); Thread.sleep(900); ui { Above.lights(Lights.NOTE) }; Thread.sleep(700); shot("a7-look-%02d".format(i)); wait(5000) { !Above.lit } }
    }
    @Test fun b_notice() {
        ready(p = Prefs(met = met, lights = true)); drawOver(true); hear(true); sh("pm grant $pkg.test android.permission.POST_NOTIFICATIONS"); post(1, "--ez clear true"); open("plain"); val was = screen()
        post(1); assertTrue("a new notification lights the edges, over another app", wait(6000) { Above.lit }); Thread.sleep(500); shot("b0-over-app"); say("edges ${edge(was, screen())}%")
        // every touch still goes to the app underneath, right through the lights
        ui { Above.lights(Lights.RINGS) }; Thread.sleep(900); assertTrue(Above.lit); home(); assertTrue(Above.lit); Finger(5f, h * .5f).to(w * .8f, h * .5f, 200).up(); Thread.sleep(500); assertFalse("a swipe that begins on the lights moves home's pages", atHome()); assertTrue("they stop by themselves", wait(9000) { !Above.lit }); home()
        post(1); assertFalse("the same one again at once doesn't", wait(2500) { Above.lit }); post(2, "--ez quiet true"); assertFalse("a quiet one doesn't", wait(2500) { Above.lit }); set(Prefs(met = met, lights = true, lightNotes = false)); post(3); assertFalse("switched off, it doesn't", wait(2500) { Above.lit })
        set(Prefs(met = met, lights = true)); sh("cmd notification set_dnd priority"); post(4); assertFalse("Do not disturb is respected", wait(2500) { Above.lit }); sh("cmd notification set_dnd off"); Thread.sleep(500); post(5); assertTrue("and then they're back", wait(6000) { Above.lit }); wait(6000) { !Above.lit }
        for (i in 6..12) post(i); wait(3000) { Above.lit }; assertTrue("many at once don't pile up", wait(9000) { !Above.lit }); post(1, "--ez clear true"); clean("after notifications")
    }
    @Test fun c_chargeAndCalls() {
        ready(p = Prefs(met = met, lights = true)); drawOver(true); sh("dumpsys battery unplug"); Thread.sleep(1500); home(); sh("dumpsys battery set level 60"); Thread.sleep(500); sh("dumpsys battery set ac 1"); assertTrue("the charger lights them", wait(6000) { Above.lit }); Thread.sleep(700); shot("c0-charging"); assertTrue(wait(9000) { !Above.lit }); sh("dumpsys battery reset")
        val sound = ctx.getSystemService(android.media.AudioManager::class.java)!!; runCatching { sound.mode = android.media.AudioManager.MODE_RINGTONE }; Thread.sleep(600); say("sound mode ${sound.mode}"); if (sound.mode == android.media.AudioManager.MODE_RINGTONE) { assertTrue("ringing", wait(4000) { Above.lit }); Thread.sleep(900); shot("c1-ringing"); Thread.sleep(3500); assertTrue("as long as it rings", Above.lit); post(1); sound.mode = android.media.AudioManager.MODE_NORMAL; assertTrue("over when it stops", wait(5000) { !Above.lit }) } else say("this Android doesn't let a test ring")
        // turning the phone and switching the screen off end them at once
        ui { Above.lights(Lights.NOTE) }; assertTrue(wait(2000) { Above.lit }); off(700); assertFalse("dark means dark", Above.lit); on(); clean("after the screen went off")
    }
    @Test fun d_darkPhone() {
        ready(p = Prefs(met = met, lights = true)); drawOver(true); hear(true); sh("pm grant $pkg.test android.permission.POST_NOTIFICATIONS"); val pm = ctx.getSystemService(android.os.PowerManager::class.java)!!; sh("settings put global stay_on_while_plugged_in 0"); DarkLights.fresh()
        off(4000); assertFalse(pm.isInteractive); post(21); assertFalse("off at first: the screen stays dark", wait(4000) { DarkLights.shown }); on(); set(Prefs(met = met, lights = true, lightLocked = true)); off(4000); assertFalse(pm.isInteractive)
        post(22); assertTrue("asked for, the lights come over the lock screen", wait(8000) { DarkLights.shown }); Thread.sleep(1300); shot("d0-dark"); val said = StringBuilder(); runCatching { val f = File(dir, "d0.xml"); dev.dumpWindowHierarchy(f); said.append(f.readText()) }; assertFalse("it never says who or what", "Secret" in said && DarkLights.shown)
        assertTrue("and they go by themselves", wait(8000) { !DarkLights.shown }); val t = System.currentTimeMillis(); val slept = wait(45_000) { !pm.isInteractive }; say("dark again after ${(System.currentTimeMillis() - t) / 1000} s: $slept"); if (!slept) wrong += "the screen stayed on"
        off(1500); post(23); assertFalse("not again at once", wait(3000) { DarkLights.shown }); DarkLights.fresh(); sh("dumpsys battery unplug"); sh("settings put global low_power 1"); Thread.sleep(1200); say("battery saver ${pm.isPowerSaveMode}"); post(24); if (pm.isPowerSaveMode) assertFalse("battery saver keeps it dark", wait(4000) { DarkLights.shown }); sh("settings put global low_power 0"); sh("dumpsys battery reset")
        on(); post(1, "--ez clear true"); clean("after lights in the dark"); say("asleep: ${!pm.isInteractive}")
        // someone who picks the phone up while they shine
        off(3000); DarkLights.fresh(); post(25); if (wait(8000) { DarkLights.shown }) { Thread.sleep(500); dev.click((w / 2).toInt(), (h / 2).toInt()); assertTrue("a touch ends them", wait(3000) { !DarkLights.shown }) }; on(); clean("touched while they shine")
    }
    @Test fun e_seesEveryApp() {
        ready(); val here = app.desk.apps.all.value!!.map { it.pkg }.toSet(); val there = sh("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER").lines().map { it.trim() }.filter { it.matches(Regex("[\\w.]+/[\\w.$]+")) }.map { it.substringBefore('/') }.toSet() - pkg - "$pkg.test"; say("apps ${here.size} here, ${there.size} there"); assertTrue(there.size > 5); assertEquals("every app someone could open is in the list", emptySet<String>(), there - here)
        val mine = android.appwidget.AppWidgetManager.getInstance(ctx).installedProviders.map { it.provider.flattenToString() }.toSet(); val all = Regex("cmp:ComponentInfo\\{([^}]+)\\}").findAll(sh("dumpsys appwidget").substringBefore("Widgets:").substringBefore("Hosts:")).map { it.groupValues[1] }.map { android.content.ComponentName.unflattenFromString(it)!!.flattenToString() }.toSet() - emptySet(); say("widgets ${mine.size} here, ${all.size} there"); val lost = all.filter { it.substringBefore('/') != pkg } - mine; if (lost.isNotEmpty()) say("not offered: $lost"); assertTrue("widgets of other apps are offered", all.isEmpty() || mine.size >= all.size * 3 / 4)
        // things that Android hides from apps that don't say what they look for
        val pm = ctx.packageManager; for (i in listOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")), Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE))) { val n = pm.queryIntentActivities(i, 0).size; say("${i.action} $n"); assertTrue("${i.action} finds someone", n > 0) }
    }
    @Test fun f_asksFirst() {
        ready(); drawOver(true); tag("Apps").click(); tag("Settings").click(); down("Accessibility extras").click(); tag("Turn it on").click(); assertTrue("its own page first", has("Agree")); shot("f0-accessibility"); tag("Not now").click(); assertTrue(has("Turn it on")); assertFalse(Hands.on); tag("Turn it on").click(); tag("Agree"); dev.pressBack(); assertTrue("leaving is a no", has("Turn it on")); tag("Turn it on").click(); down("Agree").click(); assertTrue("only then Android's own list", dev.wait(Until.hasObject(By.pkg("com.android.settings")), 6000) == true); Thread.sleep(800); shot("f1-android"); home()
        tag("Apps").click(); tag("Settings").click(); down("Privacy").click(); tag("privacy"); shot("f2-privacy"); repeat(3) { Finger(w * .5f, h * .85f).to(w * .5f, h * .25f, 300).up() }; shot("f3-privacy-end"); dev.pressBack(); assertTrue(has("Privacy")); home()
        // the three that Android asks for in a window of its own. The run takes them away before it begins
        for ((label, perm) in listOf("Calendar" to android.Manifest.permission.READ_CALENDAR, "Rough location" to android.Manifest.permission.ACCESS_COARSE_LOCATION)) { if (ctx.checkSelfPermission(perm) == 0) { say("$label is allowed already"); continue }
            tag("Apps").click(); tag("Settings").click(); down(label).click(); assertTrue("$label says what it reads", has("Agree")); shot("f4-$label"); tag("Not now").click(); assertTrue(has(label)); down(label).click(); tag("Agree").click(); val no = look(By.res(java.util.regex.Pattern.compile(".*permission_deny_button")), 6000); assertNotNull("then Android asks", no); shot("f5-$label"); no!!.click(); assertTrue("a no is fine", has(label)); down(label).click(); tag("Agree").click(); val yes = look(By.res(java.util.regex.Pattern.compile(".*permission_allow(_foreground_only)?_button")), 6000); if (yes == null) say("Android doesn't ask twice") else { yes.click(); Thread.sleep(900); shot("f6-$label"); assertEquals(0, ctx.checkSelfPermission(perm)) }; home() }
    }
    /** A photograph of a screen: from the side, unsharp, grainy, darker, and with things around it. */
    private fun photo(q: Bitmap, side: Float, soft: Int, grain: Int, dark: Float, turn: Float): Bitmap {
        val b = Bitmap.createBitmap(1500, 2000, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xff6b5a48.toInt()); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); for (i in 0..40) { p.color = Random(i).nextInt() or (0xff shl 24); c.drawRect(i * 37f, (i * 211 % 2000).toFloat(), i * 37f + 60, (i * 211 % 2000) + 90f, p) }; p.color = 0xff101216.toInt(); c.drawRoundRect(230f, 260f, 1270f, 1800f, 60f, 60f, p); p.color = Color.WHITE
        val m = Matrix(); val s = q.width.toFloat(); val d = 860 * side; m.setPolyToPoly(floatArrayOf(0f, 0f, s, 0f, s, s, 0f, s), 0, floatArrayOf(320f + d, 520f + d * .5f, 1180f, 520f, 1180f - d * .2f, 1380f, 320f + d * .4f, 1380f - d * .6f), 0, 4); m.postRotate(turn, 750f, 950f); c.drawBitmap(q, m, p)
        val z = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 1500 / soft, 2000 / soft, true), 1500, 2000, true); val px = IntArray(1500 * 2000); z.getPixels(px, 0, 1500, 0, 0, 1500, 2000); val r = Random(4); for (i in px.indices) { val g = r.nextInt(-grain, grain + 1); val v = { k: Int -> ((k * dark).toInt() + g).coerceIn(0, 255) }; val a = px[i]; px[i] = Color.rgb(v(Color.red(a)), v(Color.green(a)), v(Color.blue(a))) }
        return Bitmap.createBitmap(px, 1500, 2000, Bitmap.Config.ARGB_8888) }
    @Test fun g_codesFromPictures() {
        ready(); val minis = Minis(app.desk); val mine = ReadyLooks.ALL[6]; val theirs = Setup(ReadyLooks.ALL[8], Prefs(edge = true, ringKind = 4, lights = true, lightKind = 3), mapOf(Piece.EDGE to Piece(back = 0x000000)), listOf(Scene("9", "Night", ReadyLooks.ALL[4], from = 1320, to = 360))); val code = Setup.encode(theirs); val big = minis.setup(code)!!; val card = runBlocking { minis.card(mine) }!!; say("setup code ${code.length} letters, picture ${big.width}")
        fun ways(q: Bitmap, what: String, right: (Any?) -> Boolean) { listOf("straight" to floatArrayOf(0f, 1f, 4f, 1f, 0f), "tilted" to floatArrayOf(.06f, 1f, 10f, .8f, 9f), "soft" to floatArrayOf(.03f, 2f, 12f, .7f, -6f), "dark" to floatArrayOf(.04f, 1f, 14f, .35f, 4f), "upside down" to floatArrayOf(.02f, 1f, 8f, .9f, 180f)).forEach { (n, v) -> val f = photo(q, v[0], v[1].toInt(), v[2].toInt(), v[3], v[4]); File(dir, "g-$what-${n.filter { it != ' ' }}.jpg").outputStream().use { f.compress(Bitmap.CompressFormat.JPEG, 82, it) }; val back = BitmapFactory.decodeFile(File(dir, "g-$what-${n.filter { it != ' ' }}.jpg").path); val t = System.currentTimeMillis(); val k = minis.scan(back); say("$what $n: ${right(k)} in ${System.currentTimeMillis() - t} ms"); if (!right(k)) wrong += "$what, $n, isn't read" } }
        ways(big, "setup") { it is Setup && it.look == theirs.look && it.prefs.lightKind == 3 }; ways(minis.setup(ShareCode.encode(mine))!!, "look") { it == mine }; assertEquals("the card with the look on it", mine, minis.scan(card)); assertNull("a picture without a code", minis.scan(photo(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888), 0f, 1, 5, 1f, 0f)))
        assertNull("a code of something else", minis.scan(minis.setup("https://example.com/hello")!!))
        // the whole way: what a camera app opens after it read the picture, then yes, then undo
        val apps = store.state.value.home; val before = store.state.value.look; ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(minis.text(big)!!)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); tag("Load it"); shot("g0-load"); assertEquals("nothing changes before the yes", before, store.state.value.look); down("Load it").click(); Thread.sleep(900); assertEquals(theirs.look, store.state.value.look); assertEquals(apps, store.state.value.home); assertFalse("someone else's setup never switches things on", store.state.value.prefs.lights && !Above.can(ctx)); shot("g1-loaded"); ui { store.undo() }; assertEquals("undo", before, store.state.value.look); home()
        // where someone would do it
        tag("Style").click(); tag("Share").click(); Thread.sleep(900); shot("g2-share"); assertTrue(has("Scan with the camera")); down("Share the whole setup").click(); tag("Copy the code"); Thread.sleep(700); shot("g3-give"); down("Scan with the camera"); shot("g4-ways"); tag("Scan with the camera").click(); Thread.sleep(3500); shot("g5-camera"); say("camera: $front"); if (front != pkg) { dev.pressBack(); Thread.sleep(1200); if (front != pkg) dev.pressBack(); Thread.sleep(900) } else wrong += "no camera opened"; if (!has("Scan with the camera")) { say("after the camera: ${MainActivity.where} $front") }; assertFalse("no picture is left behind", File(ctx.cacheDir, "share/scan.jpg").exists()); home(); clean("after scanning")
    }
}
