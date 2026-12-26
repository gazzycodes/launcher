package com.uruj.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
import com.uruj.launcher.data.Alerts
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** The number on an icon is what waits in the shade: on home, in folders, in every list, in every look, whatever way an app posts and whatever Android does in between. */
@RunWith(AndroidJUnit4::class) class TwelveTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.uruj.launcher.data.Alerts"; private var key = ""
    private fun post(x: String, user: Int = 0) { sh("am broadcast --user $user -n $them/com.uruj.launcher.Poster $x"); Thread.sleep(500) }
    private fun check(ok: Boolean, why: String) { if (!ok) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(40)); say("BAD $why"); wrong += why } else say("good $why") }
    private fun words(n: Int) = "Some tunes" + if (n == 0) "" else if (n == 1) ", 1 notification" else if (n > 99) ", 99+ notifications" else ", $n notifications"
    /** What an icon says, once it says [n] or time is up. */
    private fun says(n: Int, why: String, ms: Long = 5000) { val p = By.desc(Pattern.compile("Some tunes(, .*)?")).pkg(pkg); val end = System.currentTimeMillis() + ms; var x: String?; do { x = look(p, 800)?.contentDescription; if (x == words(n)) { say("good $why: $x"); return }; Thread.sleep(150) } while (System.currentTimeMillis() < end)
        check(false, "$why: it should say ${words(n)} and says $x. Android has: ${inShade()}") }
    /** What Android itself holds for that app, straight from the system. */
    private fun inShade() = sh("dumpsys notification --noredact").lines().filter { "NotificationRecord(" in it && them in it }.map { it.trim().substringAfter("NotificationRecord(").take(150) }.distinct().joinToString(" | ")
    @Before fun begin() { /* a message that slides over the top would cover what is to be tapped */ sh("settings put global heads_up_notifications_enabled 0"); if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("cmd notification allow_listener $listener"); post("--ez front true"); post("--ez clear true"); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 6); val end = System.currentTimeMillis() + 12000; while (app.desk.apps.all.value!!.none { it.name == "Some tunes" } && System.currentTimeMillis() < end) Thread.sleep(300)
        key = app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key; ui { store.update { it.copy(home = listOf(it.home[0], key) + it.home.drop(1).filter { k -> k != key }) } }; Thread.sleep(900); remember() }
    @After fun end() { sh("settings put global heads_up_notifications_enabled 1"); post("--ez clear true"); post("--ez front false"); sh("am force-stop $them"); sh("cmd notification disallow_listener $listener") }

    private val ways = listOf("one" to "--ei plain 1", "the same one again" to "--ei plain 1", "a second" to "--ei plain 2", "all cleared" to "--ez clear true",
        "only the heading of a group" to "--ei plain 1 --es group g --ez heading true", "then what belongs under it" to "--ei plain 2 --ei times 3 --es group g", "one of those goes" to "--ei cancel 2", "all cleared again" to "--ez clear true",
        "a silent one" to "--ei plain 1 --ez quiet true", "a silent group" to "--ei plain 2 --ei times 2 --es group q --ez quiet true", "cleared" to "--ez clear true",
        "one that stands for six" to "--ei plain 1 --ei number 6", "and now for two" to "--ei plain 1 --ei number 2", "cleared, too" to "--ez clear true",
        "one that can't be swiped away" to "--ei plain 1 --ez stuck true", "one that says something runs" to "--ei plain 2 --ez stays true", "a service" to "--ei plain 3 --es cat service", "a missed call" to "--ei plain 7 --es cat call", "it is gone" to "--ei cancel 7", "a download at 40 percent" to "--ei plain 4 --ei part 40", "the download is done" to "--ei plain 4 --ei part 100", "all of that cleared" to "--ez clear true",
        "six loose ones, which Android puts under a heading of its own" to "--ei plain 1 --ei times 6", "one of the six goes" to "--ei cancel 3", "cleared once more" to "--ez clear true", "very many" to "--ei plain 1 --ei times 40 --ei number 3", "and none" to "--ez clear true")
    private val right = listOf(1, 1, 2, 0, 1, 3, 2, 0, 1, 3, 0, 6, 2, 0, 1, 1, 1, 2, 1, 1, 2, 0, 6, 5, 0, 120, 0)
    @Test fun a_everyWayToPost() { for ((i, x) in ways.withIndex()) { post(x.second); says(right[i], x.first); if (right[i] > 1) shot("a-%02d".format(i)) }; clean("after everything was posted") }

    @Test fun c_whatAndroidDoes() { post("--ei plain 1 --ei times 2"); says(2, "two"); if (sdk >= 29) { sh("pm suspend $them"); says(0, "the app is paused", 6000); sh("pm unsuspend $them"); says(2, "and goes on", 6000) }
        for (k in 0..5) { post("--ei cancel 1"); post("--ei plain 1"); says(2, "one goes and comes, $k") } }
}
