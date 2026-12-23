package com.uruj.launcher

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
import com.uruj.launcher.data.Alerts
import com.uruj.launcher.data.Note
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** Kept apart, because older Androids don't have it and look at every type a test names. */
private object Tongue { fun speak(c: android.content.Context, tag: String) { c.getSystemService(android.app.LocaleManager::class.java)!!.applicationLocales = android.os.LocaleList.forLanguageTags(tag) } }

/** An ordinary day on the phone: leave home in every usual way, come back in every usual way, and find a clean home each time. */
@RunWith(AndroidJUnit4::class) @FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DayTest : Walk() {
    /** Every way back that this Android has, each from a fresh start of whatever [begin] does. */
    private fun ways(what: String, back: Boolean = true, film: Boolean = false, begin: () -> Unit) {
        // in a full-screen film the first swipe only brings Android's bar back
        fun swipe() { this.swipe(); if (film && front != pkg) this.swipe() }
        nav(false); begin(); button(); clean("$what, home button"); button(); clean("$what, home button again")
        if (back) { begin(); repeat(3) { if (front != pkg || !atHome() || keys()) { dev.pressBack(); Thread.sleep(800) } }; clean("$what, back") }
        begin(); dev.pressRecentApps(); Thread.sleep(1800); button(); clean("$what, recent apps and then home")
        if (sdk >= 29) { nav(true); begin(); swipe(); clean("$what, swipe home"); begin(); swipe(); button(); clean("$what, swipe home twice"); nav(false) }
    }
    @Test fun a_typingInAnotherApp() { ready(); ways("typing in a chat") { open("chat") } }
    @Test fun b_typingInTheList() { ready(); ways("typing in the list") { typing() } }
    /** The list lies ready under home, unseen, and so does its search bar. Android gives the focus to whatever takes it, so that bar mustn't. */
    @Test fun b2_nothingHiddenTakesTheKeys() { ready(); typing(); button(); clean("typed, then home"); repeat(3) { sh("input keyevent 61"); Thread.sleep(500) }; clean("the Tab key on home"); sh("input text k"); Thread.sleep(900); clean("a letter from a real keyboard on home"); open("plain"); sh("input keyevent 61"); button(); clean("home from an app that was used with keys"); typing() }
    @Test fun c_openedFromSearch() {
        ready(); val a = app.desk.apps.all.value!!.first { "clock" in it.pkg }; fun go() { typing(); tag("App or command").text = a.name; Thread.sleep(700); tag("app ${a.name}").click(); dev.wait(Until.hasObject(By.pkg(a.pkg)), 8000); Thread.sleep(900) }
        go(); button(); clean("opened from search, home button"); go(); dev.pressBack(); Thread.sleep(900); if (front != pkg) button(); clean("opened from search, back"); if (sdk >= 29) { nav(true); go(); swipe(); clean("opened from search, swipe home"); nav(false) }
        typing(); tag("App or command").text = a.name; Thread.sleep(500); dev.pressEnter(); dev.wait(Until.hasObject(By.pkg(a.pkg)), 8000); Thread.sleep(300); button(); clean("opened with the keyboard's own button")
    }
    /** What was seen on a real phone: an app opened by searching for it, and from then on a keyboard over home after every app. */
    @Test fun c2_everyAppAfterASearch() {
        ready(); val a = app.desk.apps.all.value!!.first { "clock" in it.pkg }
        for (by in if (sdk >= 29) listOf("button", "swipe") else listOf("button")) { nav(by == "swipe"); fun go() { if (by == "swipe") swipe() else button() }
            typing(); tag("App or command").text = a.name; Thread.sleep(700); tag("app ${a.name}").click(); dev.wait(Until.hasObject(By.pkg(a.pkg)), 8000); Thread.sleep(900); go(); clean("$by: home after a searched app"); go(); clean("$by: home again")
            open("plain"); go(); clean("$by: home after an app without a keyboard"); open("chat"); go(); clean("$by: home after a chat"); open("chat"); dev.pressBack(); Thread.sleep(600); go(); clean("$by: home after a chat whose keyboard was closed"); off(); on(); clean("$by: screen off and on") }
        nav(false)
    }
    @Test fun d_filmSideSplit() {
        ready(); ways("a film in full screen", film = true) { open("film") }
        open("side"); button(); clean("a game on its side, home button"); open("side,chat"); button(); clean("typing on the side, home button"); if (sdk >= 29) { nav(true); open("side,film"); dev.swipe(dev.displayWidth / 2, dev.displayHeight - 3, dev.displayWidth / 2, dev.displayHeight / 3, 12); Thread.sleep(1200); button(); clean("a film on its side, swipe home"); nav(false) }
        dev.setOrientationNatural(); dev.unfreezeRotation()
        // two apps beside each other, where this Android lets a test do that
        if (sdk in 29..34) { open("chat"); inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN); Thread.sleep(2500); shot("split"); button(); button(); Thread.sleep(500); shot("split-home"); sh("am force-stop $pkg.test"); button(); clean("after a split screen") }
    }
    @Test fun e_lock() {
        ready(); fun lock(what: String, clean: Boolean = true, begin: () -> Unit) { begin(); off(); on(); if (clean) clean("locked while $what") }
        lock("on home") {}; lock("typing in the list") { typing() }; lock("the list is open") { list() }; lock("in a chat", clean = false) { open("chat") }; button(); clean("home after unlocking into the chat")
        // half a swipe, and the screen goes off under the finger
        run { val f = Finger(w * .5f, h * .7f).to(w * .5f, h * .5f); off(); f.up(); on(); clean("locked with half a swipe up") }
        run { val f = Finger(w * .8f, h * .5f).to(w * .5f, h * .5f); off(); f.up(); on(); clean("locked with half a swipe left") }
        run { list(); val f = Finger(w * .3f, h * .5f).to(w * .6f, h * .5f); off(); f.up(); on(); clean("locked while pushing the list away") }
        // sheets
        val icon = look(By.desc(java.util.regex.Pattern.compile(app.desk.app(store.state.value.home[0])!!.name + ".*")).pkg(pkg), 4000)!!.visibleCenter
        lock("an app is held") { val f = Finger(icon.x.toFloat(), icon.y.toFloat()).hold(); f.up(); tag("Style this icon") }
        // a page stays, because it is where someone was
        ui { MainActivity.edit(ctx, "ring") }; tag("ring stage"); off(); on(); if (!has("ring stage")) wrong += "a settings page doesn't survive a locked screen"; button(); clean("home from a settings page")
        // a call that lights up the locked phone
        off(); open("call"); shot("call"); sh("am start -n $pkg.test/com.uruj.launcher.Typer --ez end true -f 0x24000000"); Thread.sleep(1500); on(); clean("after a call on the lock screen"); open("call"); button(); clean("home during a call"); sh("am force-stop $pkg.test")
    }
    @Test fun f_everyWayToOpen() {
        val clock = { app.desk.apps.all.value!!.first { "clock" in it.pkg } }; ready(); val c = clock(); fun opened(what: String) { val ok = dev.wait(Until.hasObject(By.pkg(c.pkg)), 8000) == true; Thread.sleep(1200); if (!ok) { shot("bad-open-$what"); wrong += "$what didn't open the app" } }
        list(); tag("app list"); look(By.res("app ${c.name}"), 4000)?.click() ?: run { wrong += "the clock isn't in the list" }; opened("the list"); button(); clean("opened from the list")
        // from home, and from a folder on home
        ui { store.update { it.copy(home = listOf(c.key) + it.home.filter { k -> k != c.key }) } }; Thread.sleep(900); remember(); fun first() = look(By.desc(java.util.regex.Pattern.compile(c.name + ".*")).pkg(pkg), 4000)!!
        first().click(); opened("home"); button(); clean("opened from home")
        val before = store.state.value; ui { store.change { it.group(it.home[1], it.home[0], "Pair") } }; Thread.sleep(900); remember(); look(By.desc(java.util.regex.Pattern.compile("Pair.*")).pkg(pkg), 4000)?.click(); Thread.sleep(700); shot("folder"); first().click(); opened("a folder"); button(); clean("opened from a folder"); ui { store.update { before } }; Thread.sleep(700); remember()
        // over another app: the edge panel, the ring's card, the shade
        sh("appops set $pkg SYSTEM_ALERT_WINDOW allow"); Thread.sleep(400); ui { Above.check(ctx) }; ui { store.update { it.copy(prefs = it.prefs.copy(edge = true, edgeAt = 50, shade = true, ring = sdk >= 34, edgeItems = listOf(c.key, "tool:torch"))) } }; button(); Thread.sleep(800); remember()
        val d = ctx.resources.displayMetrics.density; fun edge() { val f = Finger(w - 6, h * .5f).to(w - 90 * d, h * .5f, 200); f.up() }
        open("plain"); edge(); Thread.sleep(600); shot("edge-open"); if ("edge panel" !in left()) wrong += "the edge panel opens over an app"; button(); clean("home with the edge panel open"); open("plain"); edge(); swipeOr(); clean("swipe home with the edge panel open")
        val u = Over.spotAt(app, Over.hole(app)); if (sdk >= 34) { open("plain"); dev.click(u.centerX(), u.centerY()); Thread.sleep(700); shot("card-open"); if ("ring card" !in left()) wrong += "the ring's card opens over an app"; button(); clean("home with the ring's card open"); dev.click(u.centerX(), u.centerY()); Thread.sleep(600); button(); clean("home pressed on home with the card open") }
        Alerts.notes.value = listOf(Note("d1", c.pkg, "Asha", "Are you there?", System.currentTimeMillis(), false, android.app.PendingIntent.getActivity(ctx, 9, ctx.packageManager.getLaunchIntentForPackage(c.pkg)!!, android.app.PendingIntent.FLAG_IMMUTABLE), listOf(Note.Act("Reply", android.app.PendingIntent.getBroadcast(ctx, 8, Intent("com.uruj.launcher.TEST").setPackage(pkg), if (sdk >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0), android.app.RemoteInput.Builder("words").setLabel("Reply").build())), null))
        fun shade() { Finger(u.exactCenterX(), u.exactCenterY()).to(u.exactCenterX(), h * .8f).up(); tag("shade"); Thread.sleep(500) }
        open("plain"); shade(); button(); clean("home with the shade open"); open("plain"); shade(); swipeOr(); clean("swipe home with the shade open"); open("plain"); shade(); tag("Reply").click(); Thread.sleep(500); tag("Reply").click(); keysUp("in the shade"); button(); clean("home while answering in the shade")
        open("plain"); shade(); tag("note Asha").click(); opened("a notification"); button(); clean("opened from a notification")
        // the same shade on home itself
        Finger(w * .5f, h * .35f).to(w * .5f, h * .9f, 200).up(); tag("shade"); button(); clean("home on home with the shade open"); Alerts.notes.value = emptyList()
        sh("appops set $pkg SYSTEM_ALERT_WINDOW deny"); ui { store.update { it.copy(prefs = Prefs(met = setOf("pay", "ring"))) }; Above.check(ctx) }
        // a widget on home
        ui { store.update { it.copy(board = listOf(BoardItem(-1, 182, at = BoardItem.TOP, kind = "clock::"))) } }; Thread.sleep(1500); remember(); shot("widget"); dev.click((w / 2).toInt(), (h * .13f).toInt()); Thread.sleep(2500); button(); clean("a widget on home")
    }
    private fun swipeOr() { if (sdk >= 29) { nav(true); swipe() } else button() }
    @Test fun g_appsComeAndGo() {
        ready(); val all = app.desk.apps.all.value!!; val a = all.first { it.key in store.state.value.home && listOf("youtube", "music", "photos", "maps", "calculator").any { n -> n in it.pkg } }; val home = store.state.value.home; val was = all.size
        sh("pm uninstall --user 0 ${a.pkg}"); Thread.sleep(6000); shot("app-gone"); assertNull("it leaves home", look(By.desc(java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(a.name) + ".*")).pkg(pkg), 500)); list(); assertNull("and the list", look(By.res("app ${a.name}"), 600)); assertTrue(app.desk.apps.all.value!!.size < was); button(); assertTrue(has("Apps")); assertFalse(keys())
        sh("cmd package install-existing --user 0 ${a.pkg}"); val end = System.currentTimeMillis() + 9000; while (app.desk.apps.all.value!!.none { it.key == a.key } && System.currentTimeMillis() < end) Thread.sleep(200); Thread.sleep(1500); shot("app-back"); assertTrue("it is in the list again", app.desk.apps.all.value!!.any { it.key == a.key }); assertEquals("the others stay in their places", home - a.key, store.state.value.home); remember()
        // an update, which Android reports as the app leaving and coming back
        val m = all.first { it.key in store.state.value.home && sh("pm path ${it.pkg}").lines().size == 1 }; val kept = store.state.value.home; sh("cp ${sh("pm path ${m.pkg}").removePrefix("package:")} /data/local/tmp/a.apk"); val said = sh("pm install -r /data/local/tmp/a.apk"); say("updating ${m.pkg}: $said"); Thread.sleep(3500); assertEquals("an update puts nothing out of place on home", kept, store.state.value.home); clean("after an app was updated"); sh("pm uninstall-system-updates ${m.pkg}"); Thread.sleep(2500); button(); assertEquals("nor does taking the update back", kept, store.state.value.home)
        // frozen or switched off somewhere else
        fun tell(w: String) { val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)!!; val me = android.os.Process.myUserHandle(); val i = runCatching { la.getApplicationInfo(m.pkg, 0x2000, me) }; val p = runCatching { ctx.packageManager.getApplicationInfo(m.pkg, 0x200) }; say("$w gone=${app.desk.apps.isGone(m.key)} la=${i.map { "${it?.enabled} ${it?.flags?.toString(16)}" }} pm=${p.map { "${it.enabled} ${it.flags.toString(16)}" }} acts=${runCatching { la.getActivityList(m.pkg, me).size }} home=${m.key in store.state.value.home} listed=${app.desk.apps.all.value!!.any { it.key == m.key }}") }
        tell("before"); say(sh("pm disable-user --user 0 ${m.pkg}")); repeat(8) { tell("off $it"); Thread.sleep(400) }; shot("app-off"); sh("pm enable --user 0 ${m.pkg}"); repeat(8) { tell("on $it"); Thread.sleep(400) }; assertEquals(kept, store.state.value.home); clean("after an app was off and on")
    }
    @Test fun h_theirPhone() {
        ready(); fun pages(what: String) { button(); shot("$what-home"); if (!has("Apps")) wrong += "$what: home's buttons are gone"; list(); shot("$what-list"); tag("Settings").click(); Thread.sleep(600); shot("$what-settings"); button(); if (!has("Apps") || keys() || has("app list", 300)) wrong += "$what: home isn't clean" }
        try { sh("cmd uimode night yes"); Thread.sleep(1500); clean("dark mode on"); sh("cmd uimode night no"); Thread.sleep(1500); clean("dark mode off")
            typing(); sh("cmd uimode night yes"); Thread.sleep(1200); button(); clean("dark mode while typing"); sh("cmd uimode night no"); Thread.sleep(800)
            sh("settings put system font_scale 1.3"); Thread.sleep(2000); pages("text-130"); sh("settings put system font_scale 2.0"); Thread.sleep(2000); pages("text-200"); sh("settings put system font_scale 1.0"); Thread.sleep(2000); clean("text size back to normal")
            val dpi = sh("wm density").filter { it.isDigit() || it == ' ' }.trim().substringBefore(' ').toInt(); sh("wm density ${dpi * 6 / 5}"); Thread.sleep(3000); pages("bigger"); sh("wm density reset"); Thread.sleep(3000); clean("display size back to normal")
            if (sdk >= 33) { for (l in listOf("ur", "hi", "de")) { ui { Tongue.speak(ctx, l) }; Thread.sleep(2500); pages("language-$l") }; ui { Tongue.speak(ctx, "") }; Thread.sleep(2500); button(); clean("language back") }
        } finally { sh("cmd uimode night no"); sh("settings put system font_scale 1.0"); sh("wm density reset") }
    }
    /** The phone's own back, on every page there is, one step at a time until home. */
    @Test fun i_backEverywhere() {
        ready(); val rows = listOf("Explore", "Finished sets", "Gestures", "Icons and badges", "Scenes", "Power tools", "Over other apps", "Hidden apps", "Apps on home"); fun back() { if (swipes) { fun go() { dev.swipe(3, (h * .5f).toInt(), (w * .6f).toInt(), (h * .5f).toInt(), 14); Thread.sleep(900) }; val was = MainActivity.where; go(); if (!atHome() && MainActivity.where == was) { say("Android let that back swipe pass, so once more"); go() } } else { dev.pressBack(); Thread.sleep(700) } }
        for (g in if (sdk >= 29) listOf(false, true) else listOf(false)) { nav(g); val by = if (g) "back swipe" else "back button"; remember()
            for (r in rows) { list(); tag("Settings").click(); Thread.sleep(500); var t = look(By.res(r), 700); repeat(6) { if (t == null || t!!.visibleBounds.bottom > h * .93f) { Finger(w * .5f, h * .75f).to(w * .5f, h * .45f, 300).up(); t = look(By.res(r), 700) } }; if (t == null) { wrong += "$by: no row $r"; button(); continue }; t!!.click(); Thread.sleep(700); val at = MainActivity.where; back(); if (MainActivity.where == at) wrong += "$by: $r doesn't close"; var n = 0; if (r != "Apps on home" && !MainActivity.where.contains(Regex("^Setting\\(page=,"))) wrong += "$by: $r doesn't lead back to settings but to ${MainActivity.where.take(60)}"; while (!atHome() && n++ < 4) back(); clean("$by from $r") }
            list(); back(); clean("$by from the list"); tag("Style").click(); tag("Shuffle"); back(); clean("$by from the dials"); val icon = look(By.desc(java.util.regex.Pattern.compile(app.desk.app(store.state.value.home[0])!!.name + ".*")).pkg(pkg), 4000)!!.visibleCenter; Finger(icon.x.toFloat(), icon.y.toFloat()).hold().up(); tag("Style this icon"); back(); clean("$by from a held app"); Finger(w * .85f, h * .5f).to(w * .2f, h * .5f).up(); tag("Add"); back(); clean("$by from the widgets page")
            back(); clean("$by on home itself") }
        nav(false)
    }
    /** The search swipe opens the list with its keyboard on purpose, every time, and home is still clean after it. */
    @Test fun j_searchStillTypes() {
        ready(p = Prefs(met = setOf("pay", "ring"), gestures = Prefs.DEFAULT_GESTURES + ("up" to "search"))); repeat(3) { i -> Finger(w * .5f, h * .7f).to(w * .5f, h * .25f, 160).up(); tag("app list"); keysUp("swiped up to search, time ${i + 1}"); button(); clean("home from search, time ${i + 1}") }
        open("chat"); button(); clean("from a chat"); Finger(w * .5f, h * .7f).to(w * .5f, h * .25f, 160).up(); keysUp("search right after a chat"); tag("App or command").text = "cl"; Thread.sleep(500); assertEquals("cl", tag("App or command").text); button(); clean("home at the end")
        // naming a folder is typing too, and the keyboard stays for it
        ui { store.change { it.group(it.home[1], it.home[0], "Pair") } }; Thread.sleep(900); look(By.desc(java.util.regex.Pattern.compile("Pair.*")).pkg(pkg), 4000)!!.click(); Thread.sleep(700); tag("Change").click(); Thread.sleep(500); val f = look(By.clazz("android.widget.EditText").pkg(pkg), 3000); if (f == null) wrong += "a folder can't be named" else { f.click(); keysUp("naming a folder"); Thread.sleep(1800); if (!keys()) wrong += "the keyboard leaves while a folder is being named" }; button(); Thread.sleep(800); if (keys()) wrong += "the keyboard stays after naming a folder"
    }
}
