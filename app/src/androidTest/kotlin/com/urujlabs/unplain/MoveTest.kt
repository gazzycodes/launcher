package com.urujlabs.unplain

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.urujlabs.unplain.core.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Moving in from an older build that had been set up and used. The runner installs that build, lets it be set up, and calls these parts one by one.
 * Each part is a start of its own, as on a phone where Android stopped the app in between.
 */
@RunWith(AndroidJUnit4::class) class MoveTest : Walk() {
    private val old = Old.PKG; /** What the old one wrote down, put where a shell can read it. */ private val spare by lazy { sh("cat /data/local/tmp/old.json") }
    /** What was set up stays as it is, for the next part. */
    @After override fun all() { ui { store.flush() }; Thread.sleep(700); if (wrong.isNotEmpty()) fail(wrong.joinToString("\n", "\n")) }
    private fun text(t: String, ms: Long = 8000) = look(By.text(Pattern.compile(t, Pattern.CASE_INSENSITIVE or Pattern.DOTALL)), ms) ?: run { shot("no-" + t.filter { it.isLetterOrDigit() }.take(20)); throw AssertionError("\"$t\" isn't on screen, in front: $front") }
    /** Pages keep their place, so it may be above as well. */
    private fun down(t: String): androidx.test.uiautomator.UiObject2 { for (i in 0..26) { look(By.res(t), 500)?.let { if (it.visibleBounds.bottom < h * .93f) return it }; if (i < 13) Finger(w * .5f, h * .7f).to(w * .5f, h * .42f, 350).up() else Finger(w * .5f, h * .42f).to(w * .5f, h * .7f, 350).up() }; shot("no-$t"); throw AssertionError("\"$t\" can't be scrolled to") }
    private fun theirs(t: String) = look(By.res(t).pkg(old), 7000) ?: throw AssertionError("the old one doesn't show $t")
    private fun start() { sh("am start -W -n $pkg/com.urujlabs.unplain.MainActivity"); Thread.sleep(2500) }
    /** What [p] really draws over everything, as Android counts it. */
    private fun over(p: String) = sh("dumpsys window windows").split("Window #").count { "package=$p " in it && ("ty=APPLICATION_OVERLAY" in it || "ty=ACCESSIBILITY_OVERLAY" in it) && "mHasSurface=true" in it }
    private fun check(ok: Boolean, what: String) { if (ok) say("good $what") else { shot("bad-" + what.filter { it.isLetterOrDigit() }.take(30)); say("BAD $what"); wrong += what } }

    @Test fun a_findsTheOldOne() { com.urujlabs.unplain.ui.Meet.quiet = true; sh("settings put secure immersive_mode_confirmations confirmed"); sh("appops set $old SYSTEM_ALERT_WINDOW allow"); sh("appops set $pkg SYSTEM_ALERT_WINDOW allow"); button(); Thread.sleep(2500); val drawn = over(old); check(drawn > 0, "the old one draws its ring and panel"); shot("1-old-home")
        start(); tag("move"); shot("2-bring"); assertFalse("nothing is set up yet", store.state.value.setupDone); check(!has("Remove the old one", 500), "the old one can't be removed yet"); ui { Above.check(ctx) }; Thread.sleep(800); check(over(pkg) == 0 && !Above.ready(ctx), "ours rest while the old one draws: ${over(pkg)}"); check(over(old) > 0, "the old one still draws")
        // leaving and coming back any way ends on the same page
        open("chat"); sh("am start -W -n $pkg/com.urujlabs.unplain.MainActivity"); check(has("move", 5000), "the page is still there after another app"); dev.pressBack(); check(has("start", 4000), "Back leads to a fresh start"); shot("3-start"); tag("move in").click(); check(has("move"), "and from there back to the move")
        tag("Make it my home screen").click(); Thread.sleep(2500); shot("4-question"); if (sdk >= 29) { val l = dev.findObjects(By.text("Unplain")); say("the question lists ${l.size}: ${l.map { it.visibleBounds }}, in front $front"); check(l.size == 2, "the question names this one and the old one"); val cur = dev.findObject(By.text(Pattern.compile("Current default.*"))); val mine = l.minByOrNull { o -> if (cur == null) 0 else -kotlin.math.abs(o.visibleBounds.centerY() - cur.visibleBounds.centerY()) }!!; mine.click(); Thread.sleep(700); shot("4-question-picked"); (dev.findObject(By.res("android:id/button1")) ?: text("Set as default")).click(); Thread.sleep(2500) } else { shot("4-list"); sh("cmd package set-home-activity $pkg/com.urujlabs.unplain.MainActivity"); button() }
        for (i in 0..40) { if (app.desk.apps.home() == pkg && front == pkg) break; Thread.sleep(300) }; check(app.desk.apps.home() == pkg, "it is the home screen: ${app.desk.apps.home()}"); check(has("move", 5000), "the page is there after the question"); button(); check(has("move"), "Home leads to the page, too"); shot("5-home-is-ours") }

    @Test fun b_bringsTheSetup() { com.urujlabs.unplain.ui.Meet.quiet = true; button(); tag("move", 9000); down("Open the old Unplain").click(); Thread.sleep(3000); check(front == old, "the old one is open: $front"); shot("6-old-open")
        theirs("Apps").click(); theirs("Settings").click(); Thread.sleep(1200); shot("7-old-settings"); var b = look(By.res("Save a backup").pkg(old), 500); var n = 0; while ((b == null || b.visibleBounds.bottom > h * .93f) && n++ < 14) { Finger(w * .5f, h * .7f).to(w * .5f, h * .42f, 350).up(); b = look(By.res("Save a backup").pkg(old), 500) }; shot("7-old-backup"); b!!.click(); Thread.sleep(2500); shot("8-save"); text("save").click(); Thread.sleep(2500); button(); tag("move", 9000); shot("9-back")
        down("Pick the backup").click(); Thread.sleep(2500); shot("10-pick"); text("unplain-backup.*").click(); tag("came", 12000); Thread.sleep(1200); shot("11-came"); check(has("this backup", 2000), "it says when the backup was saved"); compare("after the move"); check(store.state.value.setupDone, "it is set up"); check(!Old.move.value.sure, "nobody has checked it yet"); down("Remove the old one").let { check(!it.isEnabled, "the old one can't go before someone looked") }; shot("12-came-below"); dev.pressBack(); Thread.sleep(1200); check(atHome(), "Back leads home: ${MainActivity.where}") }

    /** The setup against what the old one wrote down. */
    private fun same(at: String, a: Any?, b: Any?) { when {
        at.matches(Regex("\\.board\\[\\d+]")) && (a as JSONObject).optString("kind").isEmpty() -> { val o = b as? JSONObject; if (o == null || a.getInt("height") != o.getInt("height") || a.optInt("cols", 4) != o.optInt("cols", 4) || a.optInt("at") != o.optInt("at")) wrong += "$at was $a and is $b" }
        a is JSONObject -> { val o = b as? JSONObject; if (o == null) wrong += "$at is gone" else for (k in a.keys()) if (at != ".grids.6x8" || !k.startsWith("board:")) same("$at.$k", a.get(k), o.opt(k)) else if (o.keys().asSequence().filter { it.startsWith("board:") }.none { x -> val v = o.getJSONObject(x); val u = a.getJSONObject(k); u.keys().asSequence().all { f -> u.get(f).toString() == v.get(f).toString() } }) wrong += "$k lost its place ${a.get(k)}" }
        a is JSONArray && at == ".prefs.met" -> { for (i in 0 until a.length()) if (a.getString(i) !in (b as JSONArray).toString()) wrong += "$at lost ${a.get(i)}" }
        a is JSONArray -> { val o = b as? JSONArray; if (o == null || o.length() != a.length()) wrong += "$at was $a and is $b" else for (i in 0 until a.length()) same("$at[$i]", a.get(i), o.get(i)) }
        else -> if (a.toString() != b.toString() && at != ".version") wrong += "$at was $a and is $b" } }
    private fun compare(whenn: String) { val n = wrong.size; val now = store.state.value; assertFalse("it didn't start over", store.startedOver); val was = JSONObject(spare); same("", was, JSONObject(kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(HomeState.serializer(), now))); say("${if (n == wrong.size) "good" else "BAD"} the setup $whenn: ${was.toString().length} letters, ${now.carried()}") }

    @Test fun c_looksAround() { com.urujlabs.unplain.ui.Meet.quiet = false; button(); Thread.sleep(3000); assertTrue("still set up after a stop", store.state.value.setupDone); compare("after a stop"); check(has("hint"), "home says how to go on"); shot("13-home"); check(!has("guide", 800), "no guide for someone who knows it"); check(look(By.desc(Pattern.compile("Daily.*")).pkg(pkg), 3000) != null, "the folder"); check(look(By.desc(Pattern.compile("Mine.*")).pkg(pkg), 3000) != null, "the renamed app")
        tag("Go on").click(); tag("came"); button(); Thread.sleep(600); ui { com.urujlabs.unplain.ui.Meet.quiet = true }; tag("Apps").click(); tag("Settings").click(); down("Finish moving"); shot("14-settings"); tag("Finish moving").click(); tag("came")
        // the same backup once more: the same home, and nothing twice
        sh("cp /sdcard/Download/unplain-backup.json /sdcard/Download/unplain-older.json"); sh("touch -m -t 202612200915 /sdcard/Download/unplain-older.json"); down("Pick another backup").click(); Thread.sleep(2500); text("unplain-older.*").click(); tag("came", 12000); Thread.sleep(1500); look(By.res("older backup"), 500) ?: repeat(4) { Finger(w * .5f, h * .42f).to(w * .5f, h * .7f, 300).up() }; check(has("older backup", 3000), "an old file is called old"); shot("14-older"); sh("rm /sdcard/Download/unplain-older.json")
        down("Pick another backup").click(); Thread.sleep(2500); text("unplain-backup.*").click(); tag("came", 12000); Thread.sleep(1500); compare("after a second time"); check(store.state.value.board.map { it.id }.let { it.size == it.toSet().size }, "no widget twice")
        down("It's all there").click(); check(Old.move.value.sure, "it is noted that someone looked"); Thread.sleep(700); shot("15-sure"); down("The picture behind your home"); down("allow alerts").click(); Thread.sleep(900); shot("16-permit"); dev.pressBack(); tag("came"); shot("17-allow")
        sh("cmd notification allow_listener $pkg/com.urujlabs.unplain.data.Alerts"); sh("appops set $pkg GET_USAGE_STATS allow"); open("plain"); button(); Thread.sleep(3500); check(Alerts_on(), "notifications reach it"); style() }
    private fun Alerts_on() = com.urujlabs.unplain.data.Alerts.allowed(ctx)
    private fun style() { ui { Old.set(ctx) { it.copy(later = true) } }; Thread.sleep(600); shot("18-home-quiet") }

    @Test fun d_fillsTheSpots() { com.urujlabs.unplain.ui.Meet.quiet = true; button(); Thread.sleep(2500); val s0 = store.state.value; say("spots ${s0.spots}"); check(s0.spots.size == 2, "two spots wait"); val one = s0.spots.first { it.at != BoardItem.PAGE }; val cell = s0.cells[Grid.board(one.id)]; tag("widget spot").click(); Thread.sleep(2500); shot("19-picker"); check(has("Find a widget", 5000), "the plus opens the list of widgets"); dev.pressBack(); Thread.sleep(900); check(store.state.value.spots.size == 2, "leaving it changes nothing")
        // home is locked in this setup, and filling a spot moves nothing, so nobody is asked to unlock
        tag("widget spot").click(); Thread.sleep(2500); look(By.text(Pattern.compile("(Analog|Digital|Calendar|Chrome|Google|Conversation|Drive|Photos|Gmail|Month|Week) .+|Bookmarks|Month|Schedule")).pkg(pkg), 3000) ?: run { Finger(w * .5f, h * .8f).to(w * .5f, h * .35f, 300).up() }; val pick = look(By.text(Pattern.compile("(Analog|Digital|Calendar|Chrome|Google|Conversation|Drive|Photos|Gmail|Month|Week) .+|Bookmarks|Month|Schedule")).pkg(pkg), 5000); if (pick == null) { shot("19-nothing"); fail("no widget to pick") }; pick!!.click(); Thread.sleep(3000); shot("20-filled")
        look(By.text(Pattern.compile("(Create|Create widget|Allow|Add)", Pattern.CASE_INSENSITIVE)), 800)?.takeIf { front != pkg }?.click(); Thread.sleep(1500); if (front != pkg) { shot("20-configure"); dev.pressBack(); Thread.sleep(1500) }
        val s = store.state.value; if (s.spots.size == 2) { say("that widget wanted to be set up first, and was left"); wrong += "the widget didn't land" } else { val w = s.board.first { b -> s0.board.none { it.id == b.id } }; check(s.cells[Grid.board(w.id)] == cell && w.height == one.height && w.cols == one.cols && w.at == one.at, "the widget took the place and the size: $w in ${s.cells[Grid.board(w.id)]}, was $cell"); check(w.from != null, "it is known which one it is"); check(s.prefs.lockHome && !has("lock ask", 500), "home is still locked") }; shot("21-home") }

    @Test fun e_lettingGo() { com.urujlabs.unplain.ui.Meet.quiet = true; button(); Thread.sleep(2000); val before = store.state.value; check(over(pkg) == 0, "ours still rest: ${over(pkg)}"); tag("Apps").click(); tag("Settings").click(); down("Over other apps").click(); Thread.sleep(1200); shot("22-rests"); tag("Finish moving").click(); tag("came"); shot("23-last"); val r = down("Remove the old one"); check(r.isEnabled, "now the old one can go"); shot("24-remove"); r.click(); Thread.sleep(2500); shot("25-android-asks"); text("cancel").click(); Thread.sleep(1200); check(Old.here(ctx) && has("move"), "Cancel leaves everything as it is")
        down("Remove the old one").click(); Thread.sleep(2000); (dev.findObject(By.res("android:id/button1")) ?: text("ok|uninstall")).click(); val end = System.currentTimeMillis() + 20000; while (Old.here(ctx) && System.currentTimeMillis() < end) Thread.sleep(300); check(!Old.here(ctx), "the old one is gone"); Thread.sleep(2500); shot("26-gone"); check(has("move") && !has("Remove the old one", 800), "the page knows it at once"); check(over(pkg) > 0, "ring and panel start by themselves: ${over(pkg)}"); button(); Thread.sleep(1500); shot("27-home"); check(front == pkg && atHome(), "home is ours"); check(!has("hint", 800), "and nothing reminds any more"); check(store.state.value == before, "the setup didn't change")
        tag("Apps").click(); tag("Settings").click(); check(!has("Finish moving", 1500), "settings don't speak of the old one"); button() }

    @Test fun f_afterTheRestart() { com.urujlabs.unplain.ui.Meet.quiet = true; button(); Thread.sleep(2500); shot("28-restarted"); check(front == pkg && atHome(), "home after the restart"); check(app.desk.apps.home() == pkg, "still the chosen home"); check(over(pkg) > 0, "ring and panel are back"); check(store.state.value.prefs.lockHome && store.state.value.folders.isNotEmpty(), "the setup is there"); val s = store.state.value; store.flush()
        // what this build saves knows more: the picture, and which widgets there were
        val b = Backup.read(Backup.write(s, byteArrayOf(1, 2, 3)))!!; check(b.state == s && b.photo?.size == 3, "its own backup holds all of it") }
}
