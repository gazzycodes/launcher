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
        val b = bubble(); if (b != null) { val r = b.visibleBounds; Finger(r.exactCenterX(), r.exactCenterY()).to(w * .5f, h * .6f, 500).to(w * .5f, h * .93f, 500).hold(500).up(); Thread.sleep(1800) }; shot("a-thrown"); state("the bubble was thrown away"); says(1, "the bubble is gone, the notification isn't"); shade(); shot("a-thrown-shade"); away("Words 2"); shot("a-thrown-swiped"); check(shown("Words 2") == null, "it is still in the shade, too"); fold(); state("and swiped away"); shot("a-both"); says(0, "neither a bubble nor in the shade")
        button(); clean("after the bubbles") }
}
