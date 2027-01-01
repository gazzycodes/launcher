package com.urujlabs.unplain

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.data.Alerts
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** The number on an icon is what waits in the shade: on home, in folders, in every list, in every look, whatever way an app posts and whatever Android does in between. */
@RunWith(AndroidJUnit4::class) class TwelveTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.urujlabs.unplain.data.Alerts"; private var key = ""
    private fun post(x: String, user: Int = 0) { sh("am broadcast --user $user -n $them/com.urujlabs.unplain.Poster $x"); Thread.sleep(500) }
    private fun check(ok: Boolean, why: String) { if (!ok) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(40)); say("BAD $why"); wrong += why } else say("good $why") }
    private val RING = -1
    private fun words(n: Int) = "Some tunes" + if (n == RING) ", missed notifications" else if (n == 0) "" else if (n == 1) ", 1 notification" else if (n > 99) ", 99+ notifications" else ", $n notifications"
    /** What an icon says, once it says [n] or time is up. */
    private fun says(n: Int, why: String, ms: Long = 5000) { val p = By.desc(Pattern.compile("Some tunes(, .*)?")).pkg(pkg); val end = System.currentTimeMillis() + ms; var x: String?; do { x = look(p, 800)?.contentDescription; if (x == words(n)) { say("good $why: $x"); return }; Thread.sleep(150) } while (System.currentTimeMillis() < end)
        check(false, "$why: it should say ${words(n)} and says $x. Android has: ${inShade()}") }
    /** What Android itself holds for that app, straight from the system. */
    private fun inShade() = sh("dumpsys notification --noredact").lines().filter { "NotificationRecord(" in it && them in it }.map { it.trim().substringAfter("NotificationRecord(").take(150) }.distinct().joinToString(" | ")
    @Before fun begin() { /* a message that slides over the top would cover what is to be tapped */ sh("settings put global heads_up_notifications_enabled 0"); if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("cmd notification allow_listener $listener"); post("--ez front true"); post("--ez clear true"); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 6); val end = System.currentTimeMillis() + 12000; while (app.desk.apps.all.value!!.none { it.name == "Some tunes" } && System.currentTimeMillis() < end) Thread.sleep(300)
        key = app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key; ui { store.update { it.copy(home = listOf(it.home[0], key) + it.home.drop(1).filter { k -> k != key }) } }; ui { Alerts.forget(app.desk.app(key)!!.whose) }; Thread.sleep(900); remember() }
    @After fun end() { sh("settings put global heads_up_notifications_enabled 1"); post("--ez clear true"); post("--ez front false"); sh("am force-stop $them"); sh("cmd notification disallow_listener $listener") }

    private val ways = listOf("one" to "--ei plain 1", "the same one again" to "--ei plain 1", "a second" to "--ei plain 2", "all cleared" to "--ez clear true",
        "only the heading of a group" to "--ei plain 1 --es group g --ez heading true", "then what belongs under it" to "--ei plain 2 --ei times 3 --es group g", "one of those goes" to "--ei cancel 2", "all cleared again" to "--ez clear true",
        "a silent one" to "--ei plain 1 --ez quiet true", "a silent group" to "--ei plain 2 --ei times 2 --es group q --ez quiet true", "cleared" to "--ez clear true",
        "one that stands for six" to "--ei plain 1 --ei number 6", "and now for two" to "--ei plain 1 --ei number 2", "cleared, too" to "--ez clear true",
        "one that can't be swiped away" to "--ei plain 1 --ez stuck true", "one that says something runs" to "--ei plain 2 --ez stays true", "a service" to "--ei plain 3 --es cat service", "a missed call" to "--ei plain 7 --es cat call", "it is gone" to "--ei cancel 7", "a download at 40 percent" to "--ei plain 4 --ei part 40", "the download is done" to "--ei plain 4 --ei part 100", "all of that cleared" to "--ez clear true",
        "six loose ones, which Android puts under a heading of its own" to "--ei plain 1 --ei times 6", "one of the six goes" to "--ei cancel 3", "cleared once more" to "--ez clear true", "very many" to "--ei plain 1 --ei times 40 --ei number 3", "and none" to "--ez clear true")
    private val right = listOf(1, 1, 2, 0, 1, 3, 2, 0, 1, 3, 0, 6, 2, 0, 1, 1, 1, 2, 1, 1, 2, 0, 6, 5, 0, 120, 0)
    @Test fun a_everyWayToPost() { for ((i, x) in ways.withIndex()) { post(x.second); says(right[i], x.first); if (right[i] > 1) shot("a-%02d".format(i)) }; clean("after everything was posted") }

    @Test fun b_everyPlace() {
        post("--ei plain 1 --es group g --ez heading true"); post("--ei plain 1 --ei number 3"); for (k in 0..11) { val l = if (k == 11) ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT) else ReadyLooks.ALL[6].pin("layout", k); for (names in 0..1) { look(l.pin("labels", names)); Thread.sleep(700); says(3, "home, layout $k, names $names"); shot("b-home-%02d-$names".format(k)) } }
        ReadyLooks.ALL.forEachIndexed { i, l -> look(l); Thread.sleep(700); says(3, "ready look $i"); shot("b-ready-%02d".format(i)) }
        // the lists of all apps, one for each look, and the row at the foot of them
        for (k in 0..10) { look(ReadyLooks.ALL[6].pin("layout", k)); list(); Thread.sleep(500); shot("b-list-%02d".format(k)); val t = (0..14).firstNotNullOfOrNull { n -> look(By.res("app Some tunes"), 300) ?: run { Finger(w * .5f, h * .7f).to(w * .5f, h * .35f, 250).hold(60).up(); null } }; check(t?.contentDescription == words(3), "the list of layout $k says ${t?.contentDescription}"); shot("b-list-%02d-at".format(k)); button(); Thread.sleep(300) }
        look(ReadyLooks.ALL[6]); list(); tag("App or command").click(); keysUp("list"); tag("App or command").text = "Some tunes"; Thread.sleep(900); check(look(By.res("app Some tunes"), 3000)?.contentDescription == words(3), "a search result says ${look(By.res("app Some tunes"), 500)?.contentDescription}"); shot("b-search"); button()
        // the row for this hour, once enough was opened
        for (n in 1..3) { for (a in app.desk.apps.all.value!!.filter { it.pkg != pkg && it.pkg != them }.take(3)) { ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) ?: continue); Thread.sleep(1500) }; say("round $n: other apps were opened"); /* without waiting for it: Android 16 sometimes never says that it is there */ sh("am start -n $them/com.urujlabs.unplain.Typer --es as chat"); Thread.sleep(2500) }; button(); Thread.sleep(700); says(0, "it was opened, so nothing waits any more"); post("--ei plain 1 --ei number 3"); says(3, "and something new does"); list(); if (has("soon", 6000)) { val x = look(By.res("soon Some tunes"), 2000); shot("b-soon"); if (x == null) say("the row doesn't hold it") else check(look(By.hasDescendant(By.desc(words(3))).res("soon Some tunes"), 2000) != null, "the row for this hour doesn't say 3") } else say("no row for this hour"); button(); Thread.sleep(500); ui { app.desk.usage.value = null }; remember()
        // in a folder it adds up, and changes while the folder is on screen
        ui { store.change { it.copy(folders = mapOf("folder:t" to Folder("Daily", listOf(key, it.home[2]))), home = listOf("folder:t") + it.home.filter { k -> k != key && k != it.home[2] }) } }; Thread.sleep(900); fun folder(n: Int, why: String) { val end = System.currentTimeMillis() + 5000; var x: String?; do { x = look(By.desc(Pattern.compile("Daily.*")).pkg(pkg), 800)?.contentDescription; if (x == "Daily" + words(n).removePrefix("Some tunes")) { say("good $why: $x"); return }; Thread.sleep(150) } while (System.currentTimeMillis() < end); check(false, "$why: $x") }
        folder(3, "a folder"); shot("b-folder"); post("--ei plain 2"); folder(4, "a folder, one more"); look(By.desc(Pattern.compile("Daily.*")).pkg(pkg), 2000)!!.click(); Thread.sleep(900); shot("b-folder-open"); check(look(By.desc(words(4)).pkg(pkg), 3000) != null, "the app in an open folder doesn't say 4"); post("--ei cancel 2"); check(look(By.desc(words(3)).pkg(pkg), 4000) != null, "the app in an open folder doesn't follow"); dev.pressBack(); Thread.sleep(500); folder(3, "a folder, one less")
        ui { store.undo() }; Thread.sleep(700)
        // dots, and off
        ui { store.update { it.copy(prefs = it.prefs.copy(badges = 1)) } }; check(look(By.desc("Some tunes, new notification").pkg(pkg), 3000) != null, "no dot"); shot("b-dot"); ui { store.update { it.copy(prefs = it.prefs.copy(badges = 0)) } }; says(0, "badges off"); ui { store.update { it.copy(prefs = it.prefs.copy(badges = 2)) } }; says(3, "badges on again"); button(); remember(); clean("after every place")
    }

    /** Whatever Android does in between, the numbers come back right. */
    @Test fun c_whatAndroidDoes() {
        post("--ei plain 1 --ei times 2"); says(2, "two")
        // the connection is dropped and taken up again
        sh("cmd notification disallow_listener $listener"); says(0, "the access was taken away"); sh("cmd notification allow_listener $listener"); post("--ei plain 3"); says(3, "taken up again")
        // Android lets go although it may tell: coming home asks for it again
        ui { val f = Alerts::class.java.getDeclaredField("me").apply { isAccessible = true }; (f.get(null) as android.service.notification.NotificationListenerService).requestUnbind() }; Thread.sleep(1500); says(3, "right after Android let go", 1000); say("connected after it was let go: ${Alerts.on.value}"); post("--ei cancel 1"); sh("am start -W -a android.settings.SETTINGS"); Thread.sleep(1200); button(); says(2, "home asks for the connection again", 15000); check(Alerts.on.value, "still not connected"); remember()
        // posted, changed and gone while another app is in front, and while the screen is off
        sh("am start -W -a android.settings.SETTINGS"); Thread.sleep(900); post("--ei plain 9 --es group z --ez heading true"); button(); says(3, "posted while away"); sh("input keyevent SLEEP"); Thread.sleep(1500); post("--ei cancel 9"); post("--ei cancel 2"); sh("input keyevent WAKEUP"); sh("wm dismiss-keyguard"); Thread.sleep(1500); button(); says(1, "changed while the screen was off")
        // one comes in the moment another goes: the sum is the same, the number has to follow all the same
        sh("cmd notification post -t Shell tag words"); Thread.sleep(600); post("--ei cancel 3 --ei plain 5 --ei times 2"); says(2, "one goes while two come")
        // an app that is paused keeps nothing in the shade, and has it again afterwards
        if (sdk >= 29) { ui { Alerts.forget(app.desk.app(key)!!.whose) }; says(0, "forgotten, as if it had been opened"); post("--ei plain 5 --ei times 2"); says(2, "two new ones"); sh("pm suspend $them"); says(0, "the app is paused", 6000); sh("pm unsuspend $them"); says(2, "and goes on", 6000) }
        sh("am force-stop $them"); says(RING, "the app was stopped, and what it had told is out of sight"); post("--ei plain 1"); says(1, "and posts again")
        // very many changes in a row cost little
        sh("dumpsys gfxinfo $pkg reset"); for (i in 1..25) sh("am broadcast -n $them/com.urujlabs.unplain.Poster --ei plain 1 --es title Song$i"); Thread.sleep(500); val n = sh("dumpsys gfxinfo $pkg").lines().first { "Total frames rendered" in it }.filter { it.isDigit() }.toInt(); check(n < 25, "25 updates of one notification drew home $n times"); says(1, "after 25 updates")
        // access taken away for good: no old numbers stay
        sh("cmd notification disallow_listener $listener"); says(0, "access was taken away", 17000); ui { app.sendBroadcast(android.content.Intent("nothing")) }; list(); tag("Settings").click(); Thread.sleep(500); shot("c-settings"); check(look(By.text(Pattern.compile("Badges need notification access.*")), 2000) != null, "settings still say that numbers show"); tag("Icons and badges").click(); shot("c-icons-off"); check(has("Allow it to count notifications"), "the page doesn't ask for access"); button(); remember(); clean("after the access went")
    }

    /** The page that says what each number is made of, the marks in grey, and that each can be switched off by itself. */
    @Test fun d_pages() {
        post("--ei plain 1 --es group g --ez heading true"); post("--ei plain 2 --ez stays true"); list(); tag("Settings").click(); tag("Icons and badges").click(); Thread.sleep(700); shot("d-icons"); tag("What it counts right now").click(); tag("counts"); Thread.sleep(900); shot("d-counts"); val r = look(By.res("counts Some tunes"), 3000); check(r != null, "the app isn't on the page"); check(look(By.text("1 notification waits"), 1500) != null && look(By.text(Pattern.compile("Not counted: it only says that something is running.*")), 1500) != null, "the page doesn't say what it counts")
        post("--ei plain 3"); check(look(By.text("2 notifications wait"), 4000) != null, "the page doesn't follow"); look(By.res("Leave out"), 2000)!!.click(); Thread.sleep(600); shot("d-left-out"); check(app.desk.app(key)!!.whose in s.prefs.badgeOut, "leaving it out does nothing"); button(); says(0, "left out"); list(); tag("Settings").click(); tag("Find a setting").click(); keysUp("settings"); tag("Find a setting").text = "missing badge"; Thread.sleep(700); tag("What the badges count").click(); Thread.sleep(700); tag("Count it").click(); Thread.sleep(500); button(); says(2, "counted again")
        // the grey marks
        val all = app.desk.apps.all.value!!; val on = s.home.mapNotNull { app.desk.app(it) }.filter { it.main && it.pkg != them }; val u = com.urujlabs.unplain.data.Usage(on.mapIndexed { i, a -> a.pkg to 3_600_000L / (i + 1) }.toMap(), all.associate { it.pkg to System.currentTimeMillis() - if (it.pkg == on[1].pkg) 20 * 86_400_000L else 3_600_000L }, emptyMap(), FloatArray(24), 5, 7_200_000L)
        fun give() { ui { app.desk.usage.value = u; app.desk.growth.value = 5 to mapOf(on[0].pkg to 200 * 1024L, on[2].pkg to 1024L) }; Thread.sleep(900) }
        for ((i, l) in listOf(ReadyLooks.ALL[0], ReadyLooks.ALL[1].pin("living", 120), ReadyLooks.ALL[0].pin("layout", Grid.LAYOUT).pin("labels", 1), ReadyLooks.ALL[5], ReadyLooks.ALL[6]).withIndex()) { look(l); give(); shot("d-marks-$i"); val x = app.desk.items(s); check(x.first { it.key == on[0].key }.let { it.level == 1f && !it.grew } && x.first { it.key == on[2].key }.level!! in .2f..(.5f), "look $i: levels ${x.map { it.name to it.level }}") }
        look(ReadyLooks.ALL[0]); list(); tag("Settings").click(); tag("Icons and badges").click(); Thread.sleep(500); val o = s.prefs; reach("Takes more storage").click(); Thread.sleep(400); shot("d-growth"); check(s.prefs.growth && s.prefs.levels == o.levels && s.prefs.moons == o.moons, "one switch changes another"); button(); give(); val g = app.desk.items(s); check(g.first { it.key == on[0].key }.grew && !g.first { it.key == on[2].key }.grew, "the arrow: ${g.map { it.name to it.grew }}"); shot("d-arrow"); remember()
        list(); tag("Settings").click(); tag("Icons and badges").click(); reach("Used today").click(); Thread.sleep(300); button(); give(); check(app.desk.items(s).none { it.level != null } && app.desk.items(s).any { it.grew }, "the bar can't be switched off alone"); shot("d-no-bar")
        // Android is silent although it may tell
        ui { app.desk.deaf.value = true }; list(); tag("Settings").click(); tag("Icons and badges").click(); check(has("Open notification access"), "nothing says that Android is silent"); shot("d-deaf"); ui { app.desk.deaf.value = false }; button(); button()
    }

    /** The same app twice, once for work: each has its own number. */
    @Test fun e_workProfile() { Assume.assumeTrue("Android 9 lets no shell post for a second profile", sdk >= 30); val made = sh("pm create-user --profileOf 0 --managed Work"); val id = Regex("id (\\d+)").find(made)?.groupValues?.get(1)?.toInt(); say("a second profile: $made"); Assume.assumeNotNull(id); try { sh("am start-user -w $id"); say(sh("pm install-existing --user $id $them")); if (sdk >= 33) sh("pm grant --user $id $them android.permission.POST_NOTIFICATIONS"); Thread.sleep(2500); post("--ez front true", id!!); val end = System.currentTimeMillis() + 15000; while (app.desk.apps.all.value!!.count { it.name == "Some tunes" } < 2 && System.currentTimeMillis() < end) Thread.sleep(400)
            val work = app.desk.apps.all.value!!.firstOrNull { it.name == "Some tunes" && !it.main }; say("in the list: ${app.desk.apps.all.value!!.filter { it.name == "Some tunes" }.map { it.whose }}"); if (work == null) { say("this Android doesn't show the second one, so there is nothing to compare"); return }
            ui { store.update { it.copy(home = listOf(it.home[0], key, work.key) + it.home.drop(2).filter { k -> k != work.key }) } }; Thread.sleep(900); post("--ei plain 1"); post("--ei plain 1 --ei times 3", id); Thread.sleep(1500); val l = look(By.desc(words(3)).pkg(pkg), 5000); val o = look(By.desc(words(1)).pkg(pkg), 3000); shot("e-work"); say("counted: ${Alerts.live.value}"); check(l != null && o != null, "work and own app: ${Alerts.live.value}")
        } finally { sh("pm remove-user $id") } }
}
