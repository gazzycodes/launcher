package com.uruj.launcher

import android.app.Notification
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
import com.uruj.launcher.data.Alerts
import org.junit.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** What Android keeps although nobody can see it: a chat that is or was in a bubble. And every number that has to say what it is. */
@RunWith(AndroidJUnit4::class) class ThirteenTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.uruj.launcher.data.Alerts"; private var key = ""
    private fun post(x: String) { sh("am broadcast -n $them/com.uruj.launcher.Poster $x"); Thread.sleep(500) }
    private fun check(ok: Boolean, why: String) { if (!ok) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(40)); say("BAD $why"); wrong += why } else say("good $why") }
    private fun words(n: Int) = "Some tunes" + if (n == 0) "" else if (n == 1) ", 1 notification" else ", $n notifications"
    private fun says(n: Int, why: String, ms: Long = 6000) { val p = By.desc(Pattern.compile("Some tunes(, .*)?")).pkg(pkg); val end = System.currentTimeMillis() + ms; var x: String?; do { x = look(p, 800)?.contentDescription; if (x == words(n)) { say("good $why: $x"); return }; Thread.sleep(150) } while (System.currentTimeMillis() < end); check(false, "$why: it should say ${words(n)} and says $x") }
    /** What Android tells us about that app, bubbles and all. */
    private fun told(): String { val me = Alerts::class.java.getDeclaredField("me").apply { isAccessible = true }.get(null) as? android.service.notification.NotificationListenerService ?: return "not connected"; val r = me.currentRanking
        return me.activeNotifications.filter { it.packageName == them }.joinToString(" | ") { s -> val x = android.service.notification.NotificationListenerService.Ranking(); r.getRanking(s.key, x); "${s.tag} flags 0x${Integer.toHexString(s.notification.flags)}" + if (sdk >= 29) " bubble ${s.notification.flags and Notification.FLAG_BUBBLE != 0} can ${x.canBubble()} hidden ${s.notification.bubbleMetadata?.isNotificationSuppressed} clearable ${s.isClearable}" else "" }.ifEmpty { "nothing" } }
    private fun state(at: String) { say("$at: ${told()}") }
    private fun shade() { sh("cmd statusbar expand-notifications"); Thread.sleep(1500) }
    private fun fold() { sh("cmd statusbar collapse"); Thread.sleep(900) }
    /** Whether the open shade shows a line with these words. */
    private fun shown(t: String) = look(By.text(Pattern.compile(".*$t.*")).pkg("com.android.systemui"), 1500)
    private fun away(t: String) { val o = shown(t) ?: return check(false, "$t isn't in the shade"); val r: Rect = o.visibleBounds; Finger(w * .3f, r.exactCenterY()).to(w * .98f, r.exactCenterY(), 180).up(); Thread.sleep(1500) }
    @Before fun begin() { sh("settings put global heads_up_notifications_enabled 0"); sh("settings put secure notification_bubbles 1"); if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); say("bubbles: ${sh("cmd notification set_bubbles $them 1 0")}"); sh("cmd notification allow_listener $listener"); post("--ez front true"); post("--ez clear true"); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 6); val end = System.currentTimeMillis() + 12000; while (app.desk.apps.all.value!!.none { it.name == "Some tunes" } && System.currentTimeMillis() < end) Thread.sleep(300)
        key = app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key; ui { store.update { it.copy(home = listOf(it.home[0], key) + it.home.drop(1).filter { k -> k != key }) } }; Thread.sleep(900); remember() }
    @After fun end() { fold(); sh("settings put global heads_up_notifications_enabled 1"); post("--ez clear true"); post("--ez front false"); sh("cmd notification set_bubbles $them 0 0"); sh("am force-stop $them"); sh("cmd notification disallow_listener $listener") }

    /** The bubble floats at the edge of the screen. */
    private fun bubble() = look(By.desc(Pattern.compile(".*Asha.*")).pkg("com.android.systemui"), 4000)
    @Test fun a_bubbles() { if (sdk < 30) return
        post("--es bubble Asha"); Thread.sleep(1500); state("posted"); shot("a-bubble"); says(1, "a chat in a bubble, still in the shade"); say("a bubble: ${bubble()?.let { "${it.contentDescription} ${it.visibleBounds}" }}")
        // swiped away in the shade, the bubble stays: Android keeps the notification and hides it
        shade(); shot("a-shade"); away("Words 1"); shot("a-shade-swiped"); check(shown("Words 1") == null, "it is still in the shade"); fold(); state("swiped away while the bubble stays"); shot("a-swiped"); says(0, "swiped away while the bubble stays")
        // a new message shows it again
        post("--es bubble Asha --ei say 2"); Thread.sleep(900); state("a new message"); shade(); say("in the shade: ${shown("Words 2") != null}"); fold(); says(1, "a new message")
        // the bubble is thrown away first, then the notification: nothing of it can be seen any more
        /* the first touch only closes what Android has to say about bubbles */ dev.click((w * .5f).toInt(), (h * .55f).toInt()); Thread.sleep(1200); button(); Thread.sleep(600); val b = bubble(); if (b != null) { val r = b.visibleBounds; Finger(r.exactCenterX(), r.exactCenterY()).to(w * .5f, h * .6f, 500).to(w * .5f, h * .93f, 500).hold(500).up(); Thread.sleep(1800) }; shot("a-thrown"); state("the bubble was thrown away"); says(1, "the bubble is gone, the notification isn't"); shade(); shot("a-thrown-shade"); away("Words 2"); shot("a-thrown-swiped"); check(shown("Words 2") == null, "it is still in the shade, too"); fold(); state("and swiped away"); shot("a-both"); says(0, "neither a bubble nor in the shade")
        button(); clean("after the bubbles") }

    private fun counts() { list(); tag("Settings").click(); tag("Icons and badges").click(); Thread.sleep(600); reach("What it counts right now").click(); tag("counts"); Thread.sleep(900) }
    private fun clears() = look(By.res("counts Some tunes"), 3000)?.findObjects(By.res("Clear")) ?: emptyList()
    private fun reads(t: String, ms: Long = 3000) = look(By.text(Pattern.compile(t)).pkg(pkg), ms)

    /** The page behind the numbers: each notification by itself, and a way to clear what nobody can find. */
    @Test fun b_clearsWhatIsStuck() {
        post("--ei plain 1"); post("--ei plain 2 --ez quiet true"); post("--ei plain 3 --ez stays true"); says(2, "two that wait and one that runs"); counts(); shot("b-counts"); check(reads("2 notifications wait") != null, "the page doesn't say two"); check(reads("Today, .*") != null, "no time"); check(reads("Not counted: it only says that something is running.*") != null, "no reason"); check(reads("(?i).*silent.*") != null, "it doesn't say silent")
        check(clears().size == 2, "what runs can't be cleared, the others can: ${clears().size}"); tag("details").click(); Thread.sleep(600); shot("b-details"); check(reads("app .*flags 0x.*") != null, "no details"); check(reads(".*Words [12].*", 400) == null, "the details give words away"); tag("details").click(); Thread.sleep(400); clears().first().click(); check(reads("1 notification waits", 5000) != null, "clearing one"); shot("b-one"); clears().first().click(); check(reads("No badge", 5000) != null, "clearing both"); shot("b-none"); button(); says(0, "all cleared")
        post("--ez clear true"); post("--ei plain 1 --ei times 7"); counts(); look(By.res(Pattern.compile("Show . more")), 3000)!!.click(); Thread.sleep(500); shot("b-seven"); button(); post("--ez clear true")
        // answered from Android's own shade, and taken away by its app: since Android 15 it stays, and nobody but a person may clear it
        post("--ez reply true --ez deaf true"); says(1, "one that can be answered"); shade(); shot("b-answer"); val a = look(By.text(Pattern.compile("(?i)answer")).pkg("com.android.systemui"), 2500); if (a != null) { a.click(); Thread.sleep(1200); sh("input text hello"); Thread.sleep(600); shot("b-answering"); (look(By.res("com.android.systemui:id/remote_input_send"), 1500))?.click(); Thread.sleep(2500); shot("b-answered"); fold(); button(); state("answered"); shade(); val seen = shown("Asha") != null; fold(); say("Android's own shade shows it: $seen"); says(if (seen) 1 else 0, "the badge goes by the shade"); counts(); shot("b-answered-page"); val c = clears().firstOrNull(); say("still there: ${c != null}"); if (c != null) { c.click(); Thread.sleep(300); shot("b-clearing"); Thread.sleep(3000); check(clears().isEmpty(), "an answered one can't be cleared"); say("Android kept it: ${reads("Not counted: you cleared it.*", 1000) != null}"); shot("b-answered-cleared"); state("cleared here"); button(); says(0, "answered and cleared"); post("--ez reply true --ez deaf true"); says(1, "and its app says something new") } } else { say("no way to answer in the shade"); fold() }
        button(); post("--ez clear true"); remember(); clean("after clearing") }

    /** Whoever wonders about a mark holds the icon, and every number has its word. */
    @Test fun c_saysWhatItIs() {
        post("--ei plain 1"); says(1, "one"); val u = com.uruj.launcher.data.Usage(mapOf(them to 42 * 60_000L), mapOf(them to System.currentTimeMillis()), emptyMap(), FloatArray(24), 5, 7_200_000L); ui { app.desk.usage.value = u; app.desk.growth.value = 5 to mapOf(them to 200 * 1024L); store.update { it.copy(prefs = it.prefs.copy(growth = true, levels = true)) } }; Thread.sleep(900); shot("c-home")
        holdOn(spots().getValue(key)); Thread.sleep(700); shot("c-hold"); for (t in listOf("1 notification waits", "Used 42m today\\.", "Grew .* in 5 days\\.")) check(reads(t) != null, "holding it doesn't say $t"); tag("why").click(); Thread.sleep(900); shot("c-why"); check(reads("Today, .*") != null, "Why doesn't lead to the page"); dev.pressBack(); Thread.sleep(700); shot("c-back"); check(reads("1 notification waits") != null, "back doesn't lead to the menu"); button()
        list(); Thread.sleep(500); shot("c-list"); check(look(By.text(Pattern.compile("\\d+ apps")).pkg(pkg), 2000) != null, "the list doesn't say how many apps"); tag("App or command").click(); keysUp("list"); tag("App or command").text = "tunes"; Thread.sleep(700); check(reads("\\d+ found") != null, "a search doesn't say found"); shot("c-found"); button()
        for (k in listOf(2, 3, 8)) for (l in listOf(1, 3, 6)) { look(ReadyLooks.ALL[l].pin("layout", k)); Thread.sleep(700); shot("c-battery-$k-$l") }; button(); remember(); clean("after the words") }

    /** Not a check but a question to Android: what it says about how each one went. The answers are in the steps. */
    @Test fun d_whyItWent() { val w = "$them/com.uruj.launcher.Watcher"; sh("cmd notification allow_listener $w"); Thread.sleep(1500); fun round(t: String, n: String, act: () -> Unit) { post(n); Thread.sleep(700); say("NOW $t"); act(); Thread.sleep(2500); fold() }
        round("swiped away in the shade", "--ei plain 1") { shade(); away("Words 1") }; round("clear all", "--ei plain 2 --ei times 2") { shade(); val b = shown("(?i)clear all") ?: look(By.desc(Pattern.compile("(?i)clear all.*")).pkg("com.android.systemui"), 1500); say("the button: ${b != null}"); b?.click() }
        round("tapped", "--ei id 6 --es say Tapped --ez page true") { shade(); shown("Tapped")?.click(); Thread.sleep(1500); button() }; round("taken away by its app", "--ei plain 3") { post("--ei cancel 3") }; round("all taken away by its app", "--ei plain 4") { post("--ez clear true") }
        post("--ei plain 11 --es group g --ez heading true"); round("a whole group swiped away", "--ei plain 12 --ei times 3 --es group g") { shade(); shot("d-group"); (shown("Message 11") ?: shown("Words 11") ?: shown("Message 1[234]") ?: shown("Words 1[234]"))?.let { val r = it.visibleBounds; Finger(w0(), r.exactCenterY()).to(w1(), r.exactCenterY(), 180).up() }; Thread.sleep(1200); shot("d-group-after") }
        round("cleared by the launcher", "--ei plain 5") { val me = Alerts::class.java.getDeclaredField("me").apply { isAccessible = true }.get(null) as android.service.notification.NotificationListenerService; me.activeNotifications.filter { it.packageName == them }.forEach { me.cancelNotification(it.key) } }
        sh("cmd notification disallow_listener $w"); button() }
    private fun w0() = w * .3f; private fun w1() = w * .98f
}
