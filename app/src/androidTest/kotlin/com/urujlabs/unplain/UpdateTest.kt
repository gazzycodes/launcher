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

/** Runs right after this build was installed over an older one that had been set up and used. Skipped when there was no older one. */
@RunWith(AndroidJUnit4::class) class UpdateTest : Walk() {
    private fun same(at: String, a: Any?, b: Any?) { if (at == ".prefs.met") { val o = (b as JSONArray).toString(); for (i in 0 until (a as JSONArray).length()) if (a.getString(i) !in o) wrong += "$at lost ${a.get(i)}"; if ("guide" !in o) wrong += "the guide would open for someone who knows the app"; return }; when (a) {
        is JSONObject -> { val o = b as? JSONObject; if (o == null) wrong += "$at is gone" else for (k in a.keys()) same("$at.$k", a.get(k), o.opt(k)) }
        is JSONArray -> { val o = b as? JSONArray; if (o == null || o.length() != a.length()) wrong += "$at was $a and is $b" else for (i in 0 until a.length()) same("$at[$i]", a.get(i), o.get(i)) }
        else -> if (a.toString() != b.toString() && at != ".version") wrong += "$at was $a and is $b" } }
    @Test fun everythingIsStillThere() {
        val f = File(ctx.getExternalFilesDir(null), "old.json"); Assume.assumeTrue("no older build here", f.exists()); val old = JSONObject(f.readText()); val now = store.state.value; assertFalse("it didn't start over", store.startedOver)
        // a value that equals the default isn't always written, so what is missing on the new side is looked up there
        same("", old, JSONObject(kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(HomeState.serializer(), now))); say("compared ${old.toString().length} letters of ${old.optInt("version")}")
        com.urujlabs.unplain.ui.Meet.quiet = true; button(); Thread.sleep(2500); shot("updated-home"); assertTrue("home is there", has("Apps")); assertNotNull("the folder", look(By.desc(java.util.regex.Pattern.compile("Daily.*")).pkg(pkg), 4000)); assertNotNull("the renamed app", look(By.desc(java.util.regex.Pattern.compile("Mine.*")).pkg(pkg), 4000)); assertFalse(keys())
        list(); assertNull("a hidden app stays hidden", look(By.res("app ${app.desk.app(now.hidden.first())!!.name}"), 600)); shot("updated-list"); button()
        sh("appops set $pkg SYSTEM_ALERT_WINDOW allow"); Thread.sleep(400); ui { Above.check(ctx) }; Thread.sleep(800); val d = ctx.resources.displayMetrics.density; val y = 75 * d + (h - 150 * d) * .62f; Finger(6f, y).to(90 * d, y, 200).up(); Thread.sleep(700); shot("updated-edge"); assertEquals("its panel opens on the same side", listOf("edge panel"), left()); button(); Finger(w * .2f, h * .5f).to(w * .85f, h * .5f, 200).up(); assertTrue("the swipe someone chose still searches", has("app list")); button(); val t0 = System.currentTimeMillis(); var seen = ""; while (System.currentTimeMillis() - t0 < 4000) { val n = "keys ${keys()}, list ${look(By.res("app list"), 0) != null}, ${MainActivity.astray()}"; if (n != seen) { say("${System.currentTimeMillis() - t0} ms after home: $n"); seen = n }; Thread.sleep(150) }; shot("updated-after"); assertFalse("no keyboard after it", keys()); assertTrue(atHome()); if (now.prefs.lockHome) { look(By.desc(java.util.regex.Pattern.compile("Mine.*")).pkg(pkg), 4000)!!.visibleBounds.let { r -> say("holds it at $r"); val f = Finger(r.exactCenterX(), r.exactCenterY()); Thread.sleep(900); shot("updated-held"); f.to(r.exactCenterX(), r.exactCenterY() - h * .2f, 300).up() }; shot("updated-lock"); assertTrue("a home that was locked still is, and says so", has("lock ask")); tag("Keep it locked").click(); Thread.sleep(500) }; sh("appops set $pkg SYSTEM_ALERT_WINDOW deny")
    }
}
