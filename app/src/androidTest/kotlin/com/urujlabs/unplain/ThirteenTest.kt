package com.urujlabs.unplain

import android.app.Notification
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.data.Alerts
import org.junit.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** What Android keeps although nobody can see it: a chat that is or was in a bubble. And every number that has to say what it is. */
@RunWith(AndroidJUnit4::class) class ThirteenTest : Tidy() {
    private val them get() = "$pkg.test"; private val listener get() = "$pkg/com.urujlabs.unplain.data.Alerts"; private var key = ""
    private fun post(x: String) { sh("am broadcast -n $them/com.urujlabs.unplain.Poster $x"); Thread.sleep(500) }
    private fun check(ok: Boolean, why: String) { if (!ok) { shot("bad-" + why.filter { it.isLetterOrDigit() }.take(40)); say("BAD $why"); wrong += why } else say("good $why") }
    private val RING = -1
    private fun words(n: Int) = "Some tunes" + if (n == RING) ", missed notifications" else if (n == 0) "" else if (n == 1) ", 1 notification" else ", $n notifications"
    private fun says(n: Int, why: String, ms: Long = 6000) { val p = By.desc(Pattern.compile("Some tunes(, .*)?")).pkg(pkg); val end = System.currentTimeMillis() + ms; var x: String?; do { x = look(p, 800)?.contentDescription; if (x == words(n)) { say("good $why: $x"); return }; Thread.sleep(150) } while (System.currentTimeMillis() < end)
        // while a bubble is touched, Android 14 and newer show only the bubble to whoever looks at the screen. Then the icon itself is asked
        if (x == null && sdk >= 34) { val i = app.desk.items(s, listOf(key)).first(); x = "Some tunes" + com.urujlabs.unplain.draw.Item.marks(i.badge, i.left); if (x == words(n)) { say("good $why, by the icon itself: $x"); return } }
        check(false, "$why: it should say ${words(n)} and says $x") }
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
        key = app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key; ui { store.update { it.copy(home = listOf(it.home[0], key) + it.home.drop(1).filter { k -> k != key }) } }; ui { Alerts.forget(app.desk.app(key)!!.whose) }; Thread.sleep(900); remember() }
    @After fun end() { fold(); sh("settings put global heads_up_notifications_enabled 1"); post("--ez clear true"); post("--ez front false"); sh("cmd notification set_bubbles $them 0 0"); sh("am force-stop $them"); sh("cmd notification disallow_listener $listener") }

    /** The bubble floats at the edge of the screen. */
    private fun bubble(): UiObject2? { val p = By.desc(Pattern.compile(".*Asha.*")).pkg("com.android.systemui"); look(p, 4000); /* the status bar has a small one of the same name */ return dev.findObjects(p).firstOrNull { it.visibleBounds.top > h * .06f } }
    @Test fun a_bubbles() { if (sdk < 30) return
        post("--es bubble Asha"); Thread.sleep(1500); state("posted"); shot("a-bubble"); says(1, "a chat in a bubble, still in the shade"); say("a bubble: ${bubble()?.let { "${it.contentDescription} ${it.visibleBounds}" }}")
        // swiped away in the shade, the bubble stays: Android keeps the notification and hides it
        shade(); shot("a-shade"); away("Words 1"); shot("a-shade-swiped"); check(shown("Words 1") == null, "it is still in the shade"); fold(); state("swiped away while the bubble stays"); shot("a-swiped"); says(RING, "swiped away while the bubble stays")
        // a new message shows it again
        post("--es bubble Asha --ei say 2"); Thread.sleep(900); state("a new message"); shade(); say("in the shade: ${shown("Words 2") != null}"); fold(); says(1, "a new message")
        // the bubble is thrown away first, then the notification: nothing of it can be seen any more
        /* the first touch only closes what Android has to say about bubbles */ dev.click((w * .5f).toInt(), (h * .55f).toInt()); Thread.sleep(1200); button(); Thread.sleep(600); val b = bubble(); if (b != null) { val r = b.visibleBounds; Finger(r.exactCenterX(), r.exactCenterY()).to(w * .5f, h * .6f, 500).to(w * .5f, h * .93f, 500).hold(500).up(); Thread.sleep(1800) }; shot("a-thrown"); state("the bubble was thrown away"); says(1, "the bubble is gone, the notification isn't"); shade(); shot("a-thrown-shade"); away("Words 2"); shot("a-thrown-swiped"); check(shown("Words 2") == null, "it is still in the shade, too"); fold(); state("and swiped away"); shot("a-both"); says(RING, "neither a bubble nor in the shade")
        post("--ez clear true"); Thread.sleep(900); button(); clean("after the bubbles") }

    private fun counts() { list(); tag("Settings").click(); tag("Icons and badges").click(); Thread.sleep(600); reach("What it counts right now").click(); tag("counts"); Thread.sleep(900) }
    private fun clears() = look(By.res("counts Some tunes"), 3000)?.findObjects(By.res("Clear")) ?: emptyList()
    private fun reads(t: String, ms: Long = 3000) = look(By.text(Pattern.compile(t)).pkg(pkg), ms)

    /** The page behind the numbers: each notification by itself, and a way to clear what nobody can find. */
    @Test fun b_clearsWhatIsStuck() {
        post("--ei plain 1"); post("--ei plain 2 --ez quiet true"); post("--ei plain 3 --ez stays true"); says(2, "two that wait and one that runs"); counts(); shot("b-counts"); check(reads("2 notifications wait") != null, "the page doesn't say two"); check(reads("Today, .*") != null, "no time"); check(reads("Not counted: it only says that something is running.*") != null, "no reason"); check(reads("(?i).*silent.*") != null, "it doesn't say silent")
        check(clears().size == 2, "what runs can't be cleared, the others can: ${clears().size}"); tag("details").click(); Thread.sleep(600); shot("b-details"); check(reads("app .*flags 0x.*") != null, "no details"); check(reads(".*Words [12].*", 400) == null, "the details give words away"); tag("details").click(); Thread.sleep(400); clears().first().click(); check(reads("1 notification waits", 5000) != null, "clearing one"); shot("b-one"); clears().first().click(); check(reads("A hollow ring: 2 came since you last opened it, .*", 5000) != null, "clearing both"); shot("b-none"); button(); says(RING, "all cleared"); counts(); tag("Forget it").click(); val end = System.currentTimeMillis() + 5000; while (reads("A hollow ring.*", 300) != null && System.currentTimeMillis() < end) Thread.sleep(200); check(reads("A hollow ring.*", 300) == null, "forgetting it"); shot("b-forgotten"); button(); says(0, "forgotten")
        post("--ez clear true"); post("--ei plain 1 --ei times 7"); counts(); look(By.res(Pattern.compile("Show . more")), 3000)!!.click(); Thread.sleep(500); shot("b-seven"); button(); post("--ez clear true")
        // answered from Android's own shade, and taken away by its app: since Android 15 it stays, and nobody but a person may clear it
        post("--ez reply true --ez deaf true"); says(1, "one that can be answered"); shade(); shot("b-answer"); val a = look(By.text(Pattern.compile("(?i)answer")).pkg("com.android.systemui"), 2500); if (a != null) { a.click(); Thread.sleep(1200); sh("input text hello"); Thread.sleep(600); shot("b-answering"); (look(By.res("com.android.systemui:id/remote_input_send"), 1500))?.click(); Thread.sleep(2500); shot("b-answered"); fold(); button(); state("answered"); shade(); val seen = shown("Asha") != null; fold(); say("Android's own shade shows it: $seen"); says(if (seen && told() != "nothing") 1 else 0, "the badge goes by what Android tells of the shade"); counts(); shot("b-answered-page"); val c = clears().firstOrNull(); say("still there: ${c != null}"); if (c != null) { c.click(); Thread.sleep(300); shot("b-clearing"); Thread.sleep(3000); check(clears().isEmpty(), "an answered one can't be cleared"); say("Android kept it: ${reads("Not counted: you cleared it.*", 1000) != null}"); shot("b-answered-cleared"); state("cleared here"); button(); says(0, "answered and cleared"); post("--ez reply true --ez deaf true"); says(1, "and its app says something new") } } else { say("no way to answer in the shade"); fold() }
        button(); post("--ez clear true"); remember(); clean("after clearing") }

    /** Whoever wonders about a mark holds the icon, and every number has its word. */
    @Test fun c_saysWhatItIs() {
        post("--ei plain 1"); says(1, "one"); val u = com.urujlabs.unplain.data.Usage(mapOf(them to 42 * 60_000L), mapOf(them to System.currentTimeMillis()), emptyMap(), FloatArray(24), 5, 7_200_000L); ui { app.desk.usage.value = u; app.desk.growth.value = 5 to mapOf(them to 200 * 1024L); store.update { it.copy(prefs = it.prefs.copy(growth = true, levels = true)) } }; Thread.sleep(900); shot("c-home")
        holdOn(spots().getValue(key)); Thread.sleep(700); shot("c-hold"); for (t in listOf("1 notification waits", "Used 42m today\\.", "Grew .* in 5 days\\.")) check(reads(t) != null, "holding it doesn't say $t"); tag("why").click(); Thread.sleep(900); shot("c-why"); check(reads("Today, .*") != null, "Why doesn't lead to the page"); dev.pressBack(); Thread.sleep(700); shot("c-back"); check(reads("1 notification waits") != null, "back doesn't lead to the menu"); button()
        list(); Thread.sleep(500); shot("c-list"); check(look(By.text(Pattern.compile("\\d+ apps")).pkg(pkg), 2000) != null, "the list doesn't say how many apps"); tag("App or command").click(); keysUp("list"); tag("App or command").text = "tunes"; Thread.sleep(700); check(reads("\\d+ found") != null, "a search doesn't say found"); shot("c-found"); button()
        for (k in listOf(2, 3, 8)) for (l in listOf(1, 3, 6)) { look(ReadyLooks.ALL[l].pin("layout", k)); Thread.sleep(700); shot("c-battery-$k-$l") }; button(); remember(); clean("after the words") }

    /** Not a check but a question to Android: what it says about how each one went. The answers are in the steps. */
    @Test fun d_whyItWent() { val w = "$them/com.urujlabs.unplain.Watcher"; sh("cmd notification allow_listener $w"); Thread.sleep(1500); fun round(t: String, n: String, act: () -> Unit) { post(n); Thread.sleep(700); say("NOW $t"); act(); Thread.sleep(2500); fold() }
        round("swiped away in the shade", "--ei plain 1") { shade(); away("Words 1") }; round("clear all", "--ei plain 2 --ei times 2") { shade(); val b = shown("(?i)clear all") ?: look(By.desc(Pattern.compile("(?i)clear all.*")).pkg("com.android.systemui"), 1500); say("the button: ${b != null}"); b?.click() }
        round("tapped", "--ei id 6 --es say Tapped --ez page true") { shade(); shown("Tapped")?.click(); Thread.sleep(1500); button() }; round("taken away by its app", "--ei plain 3") { post("--ei cancel 3") }; round("all taken away by its app", "--ei plain 4") { post("--ez clear true") }
        post("--ei plain 11 --es group g --ez heading true"); round("a whole group swiped away", "--ei plain 12 --ei times 3 --es group g") { shade(); shot("d-group"); (shown("Message 11") ?: shown("Words 11") ?: shown("Message 1[234]") ?: shown("Words 1[234]"))?.let { val r = it.visibleBounds; Finger(w0(), r.exactCenterY()).to(w1(), r.exactCenterY(), 180).up() }; Thread.sleep(1200); shot("d-group-after") }
        round("cleared by the launcher", "--ei plain 5") { val me = Alerts::class.java.getDeclaredField("me").apply { isAccessible = true }.get(null) as android.service.notification.NotificationListenerService; me.activeNotifications.filter { it.packageName == them }.forEach { me.cancelNotification(it.key) } }
        sh("cmd notification disallow_listener $w"); button() }
    private fun w0() = w * .3f; private fun w1() = w * .98f

    private val phone get() = Alerts::class.java.getDeclaredField("me").apply { isAccessible = true }.get(null) as Alerts
    private var past: Since get() = Alerts::class.java.getDeclaredField("past").apply { isAccessible = true }.get(phone) as Since
        set(v) { ui { Alerts::class.java.getDeclaredField("past").apply { isAccessible = true }.set(phone, v) }; ui { Alerts::class.java.getDeclaredMethod("soon").apply { isAccessible = true }.invoke(phone) } }
    /** As if all of it had happened [ms] earlier. */
    private fun ago(ms: Long) { val p = past; past = Since(p.came.mapValues { (_, c) -> c.copy(at = c.at - ms, wrote = if (c.wrote > 0) c.wrote - ms else 0, gone = if (c.gone > 0) c.gone - ms else 0) }, p.opened.mapValues { it.value - ms }) }
    private fun usage(on: Boolean) { sh("appops set $pkg GET_USAGE_STATS ${if (on) "allow" else "ignore"}"); Thread.sleep(400) }
    /** Opens the app without the launcher knowing of it: from recent apps, or from another app. */
    private fun elsewhere() { sh("am start -f 0x10000000 -n $them/com.urujlabs.unplain.Typer --es as opened"); Thread.sleep(2500); button(); Thread.sleep(700) }
    private fun clearAll() { shade(); var b: UiObject2? = null; for (n in 0..4) { b = look(By.text(Pattern.compile("(?i)clear all")).pkg("com.android.systemui"), 900) ?: look(By.desc(Pattern.compile("(?i)clear all.*")).pkg("com.android.systemui"), 500); if (b != null) break; Finger(w * .5f, h * .75f).to(w * .5f, h * .35f, 200).hold(60).up(); Thread.sleep(700) }; if (b == null) check(false, "no button that clears everything") else b.click(); Thread.sleep(2200); fold() }
    /** Holding the icon says how many came, and when the newest did. */
    private fun holds(t: String, name: String) { button(); holdOn(spots().getValue(key)); Thread.sleep(700); shot(name); check(reads(t) != null, "holding it doesn't say $t: ${look(By.res("marks"), 600)?.findObjects(By.text(Pattern.compile(".+")))?.map { it.text }}"); button(); Thread.sleep(400) }
    /** Swipes one away. Since Android 14 all of an app can be under one heading, and swiping takes them together, so there its time runs out instead. */
    private fun drop(n: Int) { if (sdk >= 34) { post("--ei plain $n --ei ends 600 --ez once true"); Thread.sleep(1500) } else { shade(); away("Words $n"); fold() } }
    private val since = "since you last opened it"

    /** The four steps, with several chats of one app: a number, a ring, more of it, and nothing once the app was opened. */
    @Test fun e_ring() { usage(false); try {
        post("--ei plain 1 --ei times 3"); says(3, "three chats"); shot("e-three"); holds("3 notifications wait", "e-hold-three"); drop(2); says(2, "one swiped away, two are left"); holds("2 notifications wait\\. 3 came $since, the newest today, .*", "e-hold-two")
        clearAll(); says(RING, "all cleared"); shot("e-ring"); holds("3 came $since, the newest today, .*", "e-hold-ring")
        // more come: one new chat, and something new in an old one. An update that only corrects itself isn't new
        post("--ei plain 4"); says(1, "a new one"); post("--ei plain 1"); says(2, "an old chat again"); post("--ei plain 1 --ez once true"); holds("2 notifications wait\\. 5 came $since, .*", "e-hold-more"); clearAll(); says(RING, "cleared again"); holds("5 came $since, .*", "e-hold-ring-more")
        // the ring leads to its explanation
        holdOn(spots().getValue(key)); tag("why").click(); check(has("marks steps"), "the ring doesn't lead to the guide"); shot("e-guide"); dev.pressBack(); Thread.sleep(600); check(reads("5 came .*") != null, "back doesn't lead to the menu"); tag("why").click(); tag("Got it").click(); check(reads("5 came .*") != null, "Got it doesn't lead to the menu"); tag("why").click(); tag("Whole guide").click(); check(has("Skip"), "the whole guide doesn't open"); button()
        // without usage access only what is opened from here is known
        elsewhere(); says(RING, "opened from elsewhere, and nobody tells"); post("--ei plain 9"); says(1, "one waits while"); tap(spots().getValue(key)); Thread.sleep(2000); button(); says(0, "opened from home: number and ring are gone"); shot("e-opened"); shade(); say("the notification is still in the shade: ${shown("Words 9") != null}"); fold(); counts(); check(reads("Not counted: you opened the app after it came.*") != null, "the page doesn't say why"); shot("e-known"); button(); clearAll(); says(0, "cleared after it was opened: nothing was missed")
        usage(true); post("--ei plain 1 --ei times 2"); clearAll(); says(RING, "two missed"); elsewhere(); says(0, "opened from elsewhere, and Android tells"); post("--ei plain 5"); says(1, "a new one after that"); elsewhere(); says(0, "its number goes, too"); post("--ei plain 5"); says(1, "something new in the same chat"); holds("1 notification waits", "e-hold-fresh")
        // its switch
        clearAll(); says(RING, "missed"); ui { store.update { it.copy(prefs = it.prefs.copy(missed = false)) } }; says(0, "the ring is switched off"); ui { store.update { it.copy(prefs = it.prefs.copy(missed = true)) } }; says(RING, "and on"); list(); tag("Settings").click(); tag("Icons and badges").click(); Thread.sleep(700); shot("e-settings"); reach("A hollow ring for what you missed").click(); Thread.sleep(400); check(!s.prefs.missed, "the switch does nothing"); shot("e-off"); reach("A hollow ring for what you missed").click(); Thread.sleep(300); usage(false); ui { app.desk.readUsage() }; button(); list(); tag("Settings").click(); tag("Icons and badges").click(); reach("Let it know what you open"); shot("e-no-usage"); button(); ui { store.update { it.copy(prefs = it.prefs.copy(missed = true)) } }
        remember(); clean("after the four steps") } finally { usage(true) } }

    /** Every other way one can go, and time passing. */
    @Test fun f_howItWent() { usage(true)
        post("--ei plain 1 --ei times 2"); post("--ei cancel 1"); says(1, "its app took one back"); post("--ei cancel 2"); says(0, "and the other: it was dealt with"); post("--ei plain 1 --ei ends 2500"); says(1, "one that ends by itself"); says(RING, "its time ran out", 9000); app.desk.apps.let { ui { Alerts.forget(app.desk.app(key)!!.whose) } }; says(0, "forgotten")
        post("--ei id 6 --es say Tapped --ez page true"); says(1, "one to tap"); shade(); shown("Tapped")?.click(); Thread.sleep(2000); button(); says(0, "tapped in the shade")
        post("--ei plain 11 --es group g --ez heading true"); post("--ei plain 12 --ei times 3 --es group g"); says(3, "a group"); shade(); (shown("Message 11") ?: shown("Words 11") ?: shown("Message 1[234]") ?: shown("Words 1[234]"))?.let { val r = it.visibleBounds; Finger(w0(), r.exactCenterY()).to(w1(), r.exactCenterY(), 180).up() }; Thread.sleep(1500); fold(); says(RING, "a whole group swiped away"); holds("3 came $since, .*", "f-hold-group")
        // the app takes back what was already cleared: Android doesn't tell, so the ring stays. A new one that is taken back leaves it as it was
        post("--ei cancel 12"); says(RING, "Android can't tell that this one was read"); post("--ei plain 30"); says(1, "a new one"); post("--ei cancel 30"); says(RING, "taken back, and the ring is as before")
        // hours pass, midnight, and a day
        ago(7 * 3_600_000L); Thread.sleep(900); says(RING, "seven hours later"); shot("f-seven-hours"); ago(13 * 3_600_000L); Thread.sleep(900); says(RING, "twenty hours later"); shot("f-twenty-hours"); holds("3 came $since, the newest yesterday, .*", "f-hold-yesterday"); post("--ei plain 40"); says(1, "a new one on the next day"); holds("1 notification waits\\. 4 came $since, the newest today, .*", "f-hold-both-days"); clearAll(); says(RING, "cleared: the ring is fresh again"); shot("f-fresh"); ago(24 * 3_600_000L); Thread.sleep(900); says(0, "a day later it is gone")
        // the connection goes and comes back, as after a restart, while things come and go
        post("--ei plain 1 --ei times 3"); drop(3); says(2, "two wait, one was missed"); sh("cmd notification disallow_listener $listener"); says(0, "no access, no marks"); post("--ei cancel 1"); sh("cmd notification allow_listener $listener"); says(1, "access again: one is left", 9000); holds("1 notification waits\\. 3 came $since, .*", "f-hold-after"); post("--ei cancel 2"); says(RING, "the rest was missed")
        // no words are ever kept
        val kept = ctx.getSharedPreferences("alerts", 0).all.toString(); say("kept: $kept"); check("Words" !in kept && "Message" !in kept && "missed" !in kept, "words are kept"); remember(); clean("after every way") }

    /** The ring in every look, and in every list, folder and the row for this hour. */
    @Test fun g_ringEverywhere() { usage(true); post("--ei plain 1"); clearAll(); says(RING, "missed")
        for (k in 0..11) { look(if (k == 11) ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT) else ReadyLooks.ALL[k % ReadyLooks.ALL.size].pin("layout", k)); Thread.sleep(700); says(RING, "layout $k"); shot("g-home-%02d".format(k)); list(); Thread.sleep(500); (0..14).firstNotNullOfOrNull { look(By.res("app Some tunes"), 300) ?: run { Finger(w * .5f, h * .7f).to(w * .5f, h * .35f, 250).hold(60).up(); null } }.let { t -> check(t?.contentDescription == words(RING), "the list of layout $k says ${t?.contentDescription}"); shot("g-list-%02d".format(k)) }; button(); Thread.sleep(300) }
        look(ReadyLooks.ALL[6]); ui { store.change { it.copy(folders = mapOf("folder:t" to Folder("Daily", listOf(key, it.home[2]))), home = listOf("folder:t") + it.home.filter { k -> k != key && k != it.home[2] }) } }; Thread.sleep(900); check(look(By.desc("Daily, missed notifications").pkg(pkg), 4000) != null, "a folder has no ring"); shot("g-folder"); look(By.desc(Pattern.compile("Daily.*")).pkg(pkg), 2000)!!.click(); Thread.sleep(900); check(look(By.desc(words(RING)).pkg(pkg), 2000) != null, "in the open folder"); shot("g-folder-open"); dev.pressBack(); Thread.sleep(600); ui { store.undo() }; remember(); clean("after every place") }
}

/** The marks before and after the phone was restarted. The runner calls the first, restarts, and calls the second. */
@RunWith(AndroidJUnit4::class) class RestartTest : Tidy() {
    private val them get() = "$pkg.test"; private fun post(x: String) { sh("am broadcast -n $them/com.urujlabs.unplain.Poster $x"); Thread.sleep(600) }
    private fun says(t: String) { val p = By.desc(Pattern.compile("Some tunes(, .*)?")).pkg(pkg); val end = System.currentTimeMillis() + 20000; var x: String?; do { x = look(p, 800)?.contentDescription; if (x == "Some tunes$t") { say("good $x"); return }; Thread.sleep(300) } while (System.currentTimeMillis() < end); shot("restart-bad"); wrong += "it should say Some tunes$t and says $x" }
    @Test fun a_before() { if (sdk >= 33) sh("pm grant $them android.permission.POST_NOTIFICATIONS"); sh("settings put global heads_up_notifications_enabled 0"); sh("cmd notification allow_listener $pkg/com.urujlabs.unplain.data.Alerts"); post("--ez front true"); post("--ez clear true"); fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 6); val end = System.currentTimeMillis() + 12000; while (app.desk.apps.all.value!!.none { it.name == "Some tunes" } && System.currentTimeMillis() < end) Thread.sleep(300)
        val key = app.desk.apps.all.value!!.first { it.name == "Some tunes" }.key; /* the runner knows home by this folder */ ui { store.update { val h = it.home.filter { k -> k != key }; it.copy(folders = mapOf("folder:d" to Folder("Daily", h.takeLast(2))), home = listOf(h[0], key, "folder:d") + h.drop(1).dropLast(2)) } }; post("--ei plain 1 --ei times 3"); post("--ei plain 3 --ei ends 1500"); Thread.sleep(4000); says(", 2 notifications"); shot("restart-before"); /* what is changed last has to be written down before the runner stops the app */ ui { store.update { it.copy(prefs = Prefs(met = setOf("guide", "news13"))) } }; Thread.sleep(3000) }
    @Test fun b_after() { button(); says(", missed notifications"); shot("restart-after"); holdOn(spots().getValue(s.home[1])); Thread.sleep(800); shot("restart-hold"); if (look(By.text(Pattern.compile("4 came since you last opened it, .*")).pkg(pkg), 2500) == null) wrong += "the count didn't outlive the restart"; button(); tap(spots().getValue(s.home[1])); Thread.sleep(1500); button(); says(""); post("--ez front false") }
}
