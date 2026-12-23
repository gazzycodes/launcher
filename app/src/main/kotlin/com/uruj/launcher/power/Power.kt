package com.uruj.launcher.power

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import com.uruj.launcher.core.Derived
import com.uruj.launcher.service
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The tools that reach past what a normal app may do. Everything that changes the phone is written down first, together with
 * what was there before, so each change and all of them together can be put back.
 */
class Power(private val ctx: Context, var shell: Shell) {
    private val book = ctx.getSharedPreferences("power", Context.MODE_PRIVATE); private val one = Mutex()
    /** One change to the phone that is in force. [back] is the line that puts the old value back. */
    class Change(val id: String, val label: String, val back: String)
    private val _changes = MutableStateFlow(read()); val changes: StateFlow<List<Change>> = _changes
    private fun read() = book.all.mapNotNull { (k, v) -> if (!k.startsWith("+")) null else runCatching { JSONObject(v as String).let { Change(k.substring(1), it.getString("label"), it.getString("back")) } }.getOrNull() }.sortedBy { it.id }
    private fun note(id: String, label: String, back: String) { val old = _changes.value.find { it.id == id }?.back ?: back; book.edit().putString("+$id", JSONObject().put("label", label).put("back", old).toString()).commit(); _changes.value = read() }
    private fun forget(id: String) { book.edit().remove("+$id").commit(); _changes.value = read() }
    fun on(id: String) = _changes.value.any { it.id == id }
    /** Every tool answers null when it worked, or what went wrong in words. */
    private suspend fun act(f: () -> String?): String? = withContext(Dispatchers.IO) { one.withLock { f() } }
    private val me = android.os.Process.myUid() / 100_000 // the number of this Android user
    private fun go(line: String) = shell.run(line).let { if (it.ok) null else it.why }

    // ---- apps ----
    /** Packages that are off because of [freeze]. */
    val frozen: Set<String> get() = _changes.value.filter { it.id.startsWith("freeze:") }.map { it.id.substring(7) }.toSet()
    /** Why an app must stay on, or null when it can be frozen. A phone without its keyboard, home or phone app is no use. */
    fun keepOn(pkg: String): String? { val pm = ctx.packageManager
        val homes = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        val keyboards = runCatching { ctx.service(android.view.inputmethod.InputMethodManager::class.java).enabledInputMethodList.map { it.packageName } }.getOrDefault(emptyList())
        return when (pkg) { ctx.packageName, in homes -> "It's a home screen."; in keyboards -> "It's a keyboard you use."; "android", "com.android.systemui", "com.android.settings", "com.google.android.gms", "com.google.android.gsf", "com.android.shell", "com.android.vending", ShizukuShell.PKG -> "The phone needs it."
            runCatching { ctx.service(TelecomManager::class.java).defaultDialerPackage }.getOrNull() -> "It's your phone app."; runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull() -> "It's your messages app."; else -> null } }
    suspend fun freeze(pkg: String, name: String) = act { keepOn(pkg) ?: run { val id = "freeze:$pkg"; note(id, "$name is frozen", "pm enable --user $me ${q(pkg)}"); (go("pm disable-user --user $me ${q(pkg)}") ?: if (runCatching { ctx.packageManager.getApplicationInfo(pkg, 0).enabled }.getOrDefault(false)) "This phone didn't let it be frozen." else null)?.also { forget(id) } } }
    suspend fun thaw(pkg: String) = act { go("pm enable --user $me ${q(pkg)}").also { if (it == null) forget("freeze:$pkg") } }
    /** Drops notes about apps that were turned on again in Android's own settings, or removed. */
    fun check() { frozen.forEach { p -> val on = runCatching { ctx.packageManager.getApplicationInfo(p, 0).enabled }.getOrDefault(true); if (on) forget("freeze:$p") } }
    suspend fun stop(pkg: String) = act { go("am force-stop --user $me ${q(pkg)}") }
    fun limited(pkg: String) = on("limit:$pkg")
    suspend fun limit(pkg: String, name: String, on: Boolean) = act { val id = "limit:$pkg"; val back = "cmd appops set ${q(pkg)} RUN_ANY_IN_BACKGROUND allow"; if (on) { note(id, "$name can't run in the background", back); go("cmd appops set ${q(pkg)} RUN_ANY_IN_BACKGROUND ignore")?.also { forget(id) } } else go(back).also { if (it == null) forget(id) } }
    /** Whether one app at a time can be cleared. Some phones take the order and never answer, and then it isn't offered again. */
    val oneCache get() = Build.VERSION.SDK_INT >= 34 && !book.getBoolean("noOneCache", false)
    suspend fun clearCache(pkg: String) = act { if (!oneCache) "Android 14 or newer is needed to clear one app." else shell.run("timeout 10 cmd package clear --cache-only --user $me ${q(pkg)}").let { if (it.code == 124) { book.edit().putBoolean("noOneCache", true).apply(); "This phone doesn't clear one app at a time. Clear every app's cache, in Power tools, still works." } else if (it.ok) null else it.why } }
    suspend fun clearCaches() = act { shell.run("timeout 80 cmd package trim-caches 999999999999999").let { if (it.code == 124) "It's taking long, and goes on by itself." else if (it.ok) null else it.why } }

    // ---- settings ----
    private fun get(at: String) = at.split('/').let { (n, k) -> shell.run("settings get $n $k").let { if (!it.ok) null else it.text.trim() } }
    private fun line(at: String, v: String) = at.split('/').let { (n, k) -> if (v == "null") "settings delete $n $k" else "settings put $n $k ${q(v)}" }
    private fun put(id: String, label: String, values: Map<String, String>): String? {
        val old = values.keys.associateWith { get(it) ?: return "The old value couldn't be read, so nothing was changed." }
        note(id, label, old.entries.joinToString("; ") { (k, v) -> line(k, v) }); val r = go(values.entries.joinToString(" && ") { (k, v) -> line(k, v) })
        val bad = r ?: values.entries.firstOrNull { (k, v) -> get(k) != v }?.let { "This phone didn't keep the setting." }; if (bad != null && old.isNotEmpty()) back(id); return bad
    }
    private fun back(id: String): String? { val c = _changes.value.find { it.id == id } ?: return null; return go(c.back).also { if (it == null) forget(id) } }
    suspend fun undo(id: String) = act { back(id) }
    /** Puts back everything these tools changed. Returns how many couldn't be. */
    suspend fun undoAll(): Int = withContext(Dispatchers.IO) { one.withLock { book.edit().remove("follow").apply(); _follow.value = false; _changes.value.toList().count { back(it.id) != null } } }

    class Tweak(val id: String, val label: String, val why: String, val sdk: Int, val values: Map<String, String>)
    val tweaks = listOf(
        Tweak("fast", "Faster animations", "Apps open and close in half the time", 1, listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale").associate { "global/$it" to "0.5" }),
        Tweak("seconds", "Seconds on the status bar clock", "Uses a little more battery while the screen is on", 24, mapOf("secure/clock_seconds" to "1")),
        Tweak("percent", "Battery percentage", "The number beside the battery picture", 1, mapOf("system/status_bar_show_battery_percent" to "1")),
        Tweak("quiet", "No pop-up notifications", "They still arrive in the shade", 1, mapOf("global/heads_up_notifications_enabled" to "0")),
        Tweak("grey", "Black and white screen", "Every app loses its colour, which makes scrolling duller", 1, mapOf("secure/accessibility_display_daltonizer" to "0", "secure/accessibility_display_daltonizer_enabled" to "1")),
        Tweak("dim", "Darker than the lowest brightness", "For reading in the dark", 31, mapOf("secure/reduce_bright_colors_activated" to "1")),
        Tweak("awake", "Screen stays on while charging", "For a phone on a stand", 1, mapOf("global/stay_on_while_plugged_in" to "7")),
    ).filter { Build.VERSION.SDK_INT >= it.sdk }
    suspend fun tweak(t: Tweak, on: Boolean) = act { if (on) put(t.id, t.label, t.values) else back(t.id) }

    /** The little pictures at the top of the screen, by the names Android gives them. */
    val barIcons = listOf("alarm_clock" to "Alarm", "bluetooth" to "Bluetooth", "location" to "Location", "nfc" to "NFC", "vpn" to "VPN", "volume" to "Silent or vibrate", "zen" to "Do Not Disturb", "headset" to "Headphones", "rotate" to "Rotation", "cast" to "Casting", "hotspot" to "Hotspot", "wifi" to "Wi-Fi", "mobile" to "Mobile signal", "battery" to "Battery", "clock" to "Clock")
    fun hiddenIcons(): Set<String> = (runCatching { Settings.Secure.getString(ctx.contentResolver, HIDE) }.getOrNull() ?: book.getString("icons", "") ?: "").split(',').filter { it.isNotBlank() }.toSet()
    suspend fun hideIcons(names: Set<String>) = act { val before = (get("secure/$HIDE") ?: "").takeIf { it != "null" } ?: ""; val known = barIcons.map { it.first }.toSet(); val v = (before.split(',').filter { it.isNotBlank() && it !in known } + names).joinToString(",")
        val r = if (names.isEmpty() && on("bar")) back("bar") else put("bar", "Status bar icons are hidden", mapOf("secure/$HIDE" to v)); if (r == null) book.edit().putString("icons", names.joinToString(",")).apply(); r }

    // ---- the phone's own colours ----
    val canColour get() = Build.VERSION.SDK_INT >= 31
    private val _follow = MutableStateFlow(book.getBoolean("follow", false)); val follow: StateFlow<Boolean> = _follow
    suspend fun follow(on: Boolean, d: Derived): String? { val r = if (on) colours(d) else undo("colours"); if (r == null) { book.edit().putBoolean("follow", on).remove("colour").apply(); if (on) book.edit().putString("colour", tone(d)).apply(); _follow.value = on }; return r }
    private fun tone(d: Derived) = "%06X".format(d.accent and 0xffffff) + when { d.e < .2 -> " SPRITZ"; d.e > .8 -> " EXPRESSIVE"; d.e > .55 -> " VIBRANT"; else -> " TONAL_SPOT" }
    /** Gives Android the look's colour, for the shade, the keyboard and every app that follows the phone. Does nothing when it already has it. */
    suspend fun colours(d: Derived): String? = act { val t = tone(d); if (on("colours") && book.getString("colour", null) == t) return@act null; val (hex, style) = t.split(' ')
        val o = runCatching { JSONObject((get("secure/$THEME") ?: "").takeIf { it != "null" && it.isNotBlank() } ?: "{}") }.getOrDefault(JSONObject()); val k = "android.theme.customization."
        o.put(k + "system_palette", hex).put(k + "accent_color", hex).put(k + "color_source", "preset").put(k + "theme_style", style).put("_applied_timestamp", System.currentTimeMillis())
        put("colours", "The phone follows your look's colours", mapOf("secure/$THEME" to o.toString()))?.let { return@act it }; book.edit().putString("colour", t).apply(); null }
    private companion object { const val THEME = "theme_customization_overlay_packages"; const val HIDE = "icon_blacklist" }
}
