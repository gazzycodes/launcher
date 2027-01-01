package com.urujlabs.unplain.data

import com.urujlabs.unplain.service
import android.Manifest
import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.urujlabs.unplain.core.Moment
import com.urujlabs.unplain.core.Place
import com.urujlabs.unplain.draw.Reading
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.log10

/** What each app did, as Android reported it. Times in ms, sizes in bytes. */
class Usage(val today: Map<String, Long>, val lastUsed: Map<String, Long>, val week: Map<String, Long>, val hours: FloatArray, val unlocks: Int, val total: Long, val since: Long = 0) {
    /** Days since an app was opened, and whether that is a real day (true) or only how far back Android's own record goes (false). */
    fun idle(a: App, now: Long = System.currentTimeMillis()): Pair<Int, Boolean>? { if (!a.main) return null; val l = lastUsed[a.pkg]; return ((now - (l ?: maxOf(since, a.installed))) / DateUtils.DAY_IN_MILLIS).toInt().coerceAtLeast(0) to (l != null) }
}

/**
 * Reads the phone. Every number here comes from Android itself. What the phone hasn't allowed comes back as "missing",
 * and what it doesn't know is left out: nothing is ever filled in.
 */
class Phone(private val ctx: Context) {
    private val us = ctx.service(UsageStatsManager::class.java)
    fun can(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun canUsage(): Boolean = runCatching { val m = ctx.service(AppOpsManager::class.java); @Suppress("DEPRECATION") val r = m.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName); if (r == AppOpsManager.MODE_DEFAULT) can("android.permission.PACKAGE_USAGE_STATS") else r == AppOpsManager.MODE_ALLOWED }.getOrDefault(false)
    val stepPermission get() = if (Build.VERSION.SDK_INT >= 29) Manifest.permission.ACTIVITY_RECOGNITION else null
    val hasSteps get() = counter != null
    fun canSteps() = stepPermission?.let { can(it) } ?: true

    // ---- cheap ones, read when home shows and when Android says they changed ----
    private fun battery(): Intent? = runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
    fun charging(): Boolean = (battery()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    private fun part(used: Long, all: Long) = if (all > 0) (used.toDouble() / all).toFloat().coerceIn(0f, 1f) else null
    private fun pct(f: Float) = Math.round(f * 100).toString()

    fun quick(): Map<String, Reading> = buildMap {
        battery()?.let { b ->
            val s = part(b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0).toLong(), b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).toLong()) ?: 0f; val on = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val left = if (on && Build.VERSION.SDK_INT >= 28) ctx.service(BatteryManager::class.java).computeChargeTimeRemaining().takeIf { it > 60_000 } else null
            put("battery", Reading("Battery", pct(s), "%", s, if (left != null) "full in ${span(left)}" else if (on) "charging" else ""))
            val t = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0); if (t > 0) put("temp", Reading("Battery", Math.round(t / 10f).toString(), "°C"))
        }
        runCatching { val f = StatFs(Environment.getDataDirectory().path); val all = f.totalBytes; val free = f.availableBytes; part(all - free, all)?.let { put("storage", Reading("Storage", pct(it), "%", it, "${size(free)} free")) } }
        runCatching { val m = ActivityManager.MemoryInfo(); ctx.service(ActivityManager::class.java).getMemoryInfo(m); part(m.totalMem - m.availMem, m.totalMem)?.let { put("memory", Reading("Memory", pct(it), "%", it, "${size(m.availMem)} free")) } }
        val a = ctx.service(AlarmManager::class.java).nextAlarmClock; put("alarm", if (a == null) Reading("No alarm set", "None") else Reading("Next alarm", time(a.triggerTime), sub = day(a.triggerTime)))
        put("alerts", if (!Alerts.allowed(ctx)) Reading("Notifications", "", missing = true) else Alerts.count.let { Reading(if (it == 1) "Notification" else "Notifications", it.toString()) })
        put("event", event()); steps()?.let { put("steps", it) }
    }
    /** The next few events, for a calendar that was made large on home. */
    fun events(): List<Pair<String, String>> { if (!can(Manifest.permission.READ_CALENDAR)) return emptyList(); val now = System.currentTimeMillis(); val l = ArrayList<Pair<String, String>>(); runCatching {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply { appendPath(now.toString()); appendPath((now + 7 * DateUtils.DAY_IN_MILLIS).toString()) }.build()
        ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END), "${CalendarContract.Instances.ALL_DAY}=0 AND ${CalendarContract.Instances.VISIBLE}=1 AND ${CalendarContract.Instances.SELF_ATTENDEE_STATUS}!=${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && l.size < 4) { val at = c.getLong(1); if (c.getLong(2) <= now) continue; l += (c.getString(0)?.ifBlank { null } ?: "Untitled") to (if (at <= now) "Now, until ${time(c.getLong(2))}" else "${day(at)} ${time(at)}".trim()) } } }; return l }
    /** The next event that has a place, and that place. */
    fun place(): Pair<String, String>? { if (!can(Manifest.permission.READ_CALENDAR)) return null; val now = System.currentTimeMillis(); return runCatching {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply { appendPath(now.toString()); appendPath((now + 7 * DateUtils.DAY_IN_MILLIS).toString()) }.build()
        ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.END), "${CalendarContract.Instances.VISIBLE}=1 AND ${CalendarContract.Instances.SELF_ATTENDEE_STATUS}!=${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c -> while (c.moveToNext()) { val at = c.getString(1)?.trim(); if (c.getLong(2) > now && !at.isNullOrEmpty() && !at.startsWith("http")) return@use (c.getString(0) ?: "") to at }; null } }.getOrNull() }
    /** The apps that are calendars. */
    val calendars: Set<String> by lazy { runCatching { ctx.packageManager.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_APP_CALENDAR), 0).map { it.activityInfo.packageName }.toSet() }.getOrDefault(emptySet()) }
    /** The next event itself: its id, and when it begins and ends. */
    fun next(): Triple<Long, Long, Long>? { if (!can(Manifest.permission.READ_CALENDAR)) return null; val now = System.currentTimeMillis(); return runCatching {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply { appendPath(now.toString()); appendPath((now + 7 * DateUtils.DAY_IN_MILLIS).toString()) }.build()
        ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END), "${CalendarContract.Instances.ALL_DAY}=0 AND ${CalendarContract.Instances.VISIBLE}=1 AND ${CalendarContract.Instances.SELF_ATTENDEE_STATUS}!=${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c -> while (c.moveToNext()) if (c.getLong(2) > now) return@use Triple(c.getLong(0), c.getLong(1), c.getLong(2)); null } }.getOrNull() }
    private fun event(): Reading {
        if (!can(Manifest.permission.READ_CALENDAR)) return Reading("Next event", "", missing = true)
        val now = System.currentTimeMillis(); val none = Reading("Nothing in the next 7 days", "No events")
        return runCatching {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply { appendPath(now.toString()); appendPath((now + 7 * DateUtils.DAY_IN_MILLIS).toString()) }.build()
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END), "${CalendarContract.Instances.ALL_DAY}=0 AND ${CalendarContract.Instances.VISIBLE}=1 AND ${CalendarContract.Instances.SELF_ATTENDEE_STATUS}!=${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) { val at = c.getLong(1); if (c.getLong(2) <= now) continue; return@use Reading("Next event", c.getString(0)?.ifBlank { null } ?: "Untitled", sub = if (at <= now) "Now, until ${time(c.getLong(2))}" else if (at - now < DateUtils.HOUR_IN_MILLIS) "${time(at)}, in ${span(at - now)}" else "${day(at)} ${time(at)}".trim()) }; null
            } ?: none
        }.getOrDefault(none)
    }

    // ---- what the phone is doing, for scenes ----
    private val sound = ctx.service(AudioManager::class.java); private var before: String? = null; private var plugs: AudioDeviceCallback? = null
    private fun headphones() = runCatching { sound.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONES } }.getOrDefault(false)
    private fun wifi() = runCatching { val m = ctx.service(ConnectivityManager::class.java); m.getNetworkCapabilities(m.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }.getOrDefault(false)
    /** Looks up which app was in front before home. Needs usage access; without it, scenes that wait for an app stay off. */
    fun left() { before = if (!canUsage()) null else runCatching { val now = System.currentTimeMillis(); val e = us.queryEvents(now - 6 * DateUtils.HOUR_IN_MILLIS, now + 1000); val x = UsageEvents.Event(); var p: String? = null; while (e.hasNextEvent()) { e.getNextEvent(x); if (x.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && x.packageName != ctx.packageName && x.packageName != "com.android.systemui") p = x.packageName }; p }.getOrNull() }
    private val LINGER = 8000L
    /** Until when each app was in front since [from]. Null without usage access. */
    fun fronts(from: Long): Map<String, Long>? { if (!canUsage()) return null; return runCatching { val now = System.currentTimeMillis(); val e = us.queryEvents(maxOf(from, now - 3 * DateUtils.DAY_IN_MILLIS) - 1000, now + 1000); val x = UsageEvents.Event(); val out = HashMap<String, Long>()
        while (e.hasNextEvent()) { e.getNextEvent(x); if (x.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND || x.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND) (x.packageName ?: continue).let { /* leaving it a moment after something came isn't having seen it: a call that was missed comes just as its screen closes */ val t = if (x.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) x.timeStamp else x.timeStamp - LINGER; out[it] = maxOf(out[it] ?: 0, t) } }; out - ctx.packageName }.getOrNull() }
    fun canPlace() = can(Manifest.permission.ACCESS_COARSE_LOCATION)
    private var here: Place? = null; private var hereAt = 0L
    /** Where the phone is, asked at most every five minutes, only while home is on screen and only when a scene waits for a place. */
    @SuppressLint("MissingPermission") fun locate(done: () -> Unit) {
        if (!canPlace()) { here = null; return }; val now = SystemClock.elapsedRealtime(); if (hereAt != 0L && now - hereAt < 300_000) return; hereAt = now; val m = ctx.service(LocationManager::class.java)
        fun got(l: Location?) { if (l != null) { here = Place(l.latitude, l.longitude, l.accuracy.toInt()); done() } }
        runCatching { val old = m.getProviders(true).mapNotNull { m.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }; if (old != null && now - old.elapsedRealtimeNanos / 1_000_000 < 600_000) return got(old)
            val p = listOf(if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else "", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in m.getProviders(true) } ?: return
            if (Build.VERSION.SDK_INT >= 30) m.getCurrentLocation(p, null, ctx.mainExecutor) { got(it) } else @Suppress("DEPRECATION") m.requestSingleUpdate(p, object : LocationListener { override fun onLocationChanged(l: Location) = got(l); @Deprecated("Old Android calls it") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}; override fun onProviderEnabled(p: String) {}; override fun onProviderDisabled(p: String) {} }, Looper.getMainLooper()) }
    }
    val spot get() = here
    fun forgetSpot() { hereAt = 0 }
    fun moment(): Moment { val c = Calendar.getInstance(); return Moment(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1, charging(), headphones(), wifi(), before, here) }
    fun listenPlugs(on: Boolean, changed: () -> Unit) { plugs?.let { sound.unregisterAudioDeviceCallback(it) }; plugs = null; if (on) plugs = object : AudioDeviceCallback() { override fun onAudioDevicesAdded(a: Array<AudioDeviceInfo>?) = changed(); override fun onAudioDevicesRemoved(a: Array<AudioDeviceInfo>?) = changed() }.also { sound.registerAudioDeviceCallback(it, null) } }

    // ---- network speed: only measured while a look that shows it is on screen ----
    private var rx = -1L; private var at = 0L
    fun speed(): Reading { val n = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes(); val t = System.nanoTime(); val v = if (rx in 0..n && t > at) (n - rx) * 1e9 / (t - at) else null; rx = n; at = t; if (v == null) return Reading("Network", "–"); val k = v / 1024; return if (k < 1000) Reading("Network", Math.round(k).toString(), "KB/s") else Reading("Network", String.format(Locale.getDefault(), "%.1f", k / 1024), "MB/s") }
    fun speedReset() { rx = -1 }

    // ---- steps: the phone's own counter, minus where it stood at midnight ----
    private val prefs = ctx.getSharedPreferences("steps", Context.MODE_PRIVATE); private val sm = ctx.service(SensorManager::class.java); private val counter = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    fun listenSteps(on: Boolean, changed: () -> Unit) { val l = listener; if (l != null) { sm?.unregisterListener(l); listener = null }; if (!on || counter == null || !canSteps()) return
        val n = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, a: Int) {} ; override fun onSensorChanged(e: SensorEvent) { count(e.values[0].toLong()); changed() } }; listener = n; sm?.registerListener(n, counter, SensorManager.SENSOR_DELAY_NORMAL, 30_000_000) }
    private var listener: SensorEventListener? = null
    private fun count(total: Long) { val day = today(); val p = prefs; val last = p.getLong("last", -1); if (p.getLong("day", 0) != day) p.edit().putLong("day", day).putLong("base", if (last in 0..total) last else total).putLong("extra", 0).putBoolean("whole", last in 0..total && p.getLong("day", 0) == day - DateUtils.DAY_IN_MILLIS).apply() else if (total < last) p.edit().putLong("extra", p.getLong("extra", 0) + last - p.getLong("base", 0)).putLong("base", 0).apply(); p.edit().putLong("last", total).apply() }
    private fun steps(): Reading? { if (counter == null) return null; if (!canSteps()) return Reading("Steps", "", missing = true); if (prefs.getLong("day", 0) != today()) return Reading("Steps", "0", share = 0f); val n = prefs.getLong("last", 0) - prefs.getLong("base", 0) + prefs.getLong("extra", 0); return Reading("Steps", String.format(Locale.getDefault(), "%,d", n), share = (n / 10_000f).coerceIn(0f, 1f), sub = if (prefs.getBoolean("whole", false)) "of 10,000" else "since setup") }

    // ---- usage: the slower ones, for a background thread ----
    fun today(): Long = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    /** Which app came to the front when, today. */
    fun opened(): List<Pair<String, Long>> { if (!canUsage()) return emptyList(); return runCatching { val e = us.queryEvents(today(), System.currentTimeMillis()); val x = UsageEvents.Event(); val l = ArrayList<Pair<String, Long>>(); while (e.hasNextEvent()) { e.getNextEvent(x); if (x.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) (x.packageName ?: continue).let { if (it != ctx.packageName && l.lastOrNull()?.first != it) l += it to x.timeStamp } }; l }.getOrDefault(emptyList()) }
    fun usage(): Usage? {
        if (!canUsage()) return null
        return runCatching {
            val now = System.currentTimeMillis(); val from = today(); val (day, hours, unlocks) = Timeline.read(us.queryEvents(from, now), from, now); val last = HashMap<String, Long>(); val week = HashMap<String, Long>()
            var since = now; us.queryAndAggregateUsageStats(now - 90 * DateUtils.DAY_IN_MILLIS, now).forEach { (p, s) -> if (s.firstTimeStamp in 1 until since) since = s.firstTimeStamp; if (s.lastTimeUsed > 0) last[p] = s.lastTimeUsed }
            us.queryAndAggregateUsageStats(now - 7 * DateUtils.DAY_IN_MILLIS, now).forEach { (p, s) -> if (s.totalTimeInForeground > 0) week[p] = s.totalTimeInForeground }
            day.keys.forEach { last[it] = maxOf(last[it] ?: 0, from) }
            Usage(day, last, week, hours, unlocks, day.filterKeys { it != ctx.packageName }.values.sum(), since)
        }.getOrNull()
    }
    /** Packages usually opened around this time, likeliest first. For a background thread. */
    fun soon(): List<String> { if (!canUsage()) return emptyList(); return runCatching { val now = System.currentTimeMillis(); val e = us.queryEvents(now - 12 * DateUtils.DAY_IN_MILLIS, now); val x = UsageEvents.Event(); val l = ArrayList<Pair<String, Long>>(); while (e.hasNextEvent()) { e.getNextEvent(x); if (x.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) l += (x.packageName ?: continue) to x.timeStamp }; val c = Calendar.getInstance()
        com.urujlabs.unplain.core.Soon.rank(l.filter { it.first != ctx.packageName }, now, { c.timeInMillis = it; c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) }, { c.timeInMillis = it; (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1 }) }.getOrDefault(emptyList()) }
    fun usageReadings(u: Usage?): Map<String, Reading> = if (u == null) mapOf("screen" to Reading("Screen time", "", missing = true), "unlocks" to Reading("Unlocks", "", missing = true)) else mapOf("screen" to Reading("Screen time", span(u.total), sub = "today"), "unlocks" to Reading("Unlocks", u.unlocks.toString(), sub = "today"))

    // ---- how much apps grew: compared with sizes this launcher noted on earlier days ----
    private val sizes = File(ctx.filesDir, "sizes.json")
    /** Notes every app's size, once a day. Needs usage access. */
    @Synchronized fun noteSizes(pkgs: Collection<String>) {
        if (!canUsage()) return; val o = readSizes(); val day = (today() / DateUtils.DAY_IN_MILLIS).toString(); if (o.has(day)) return; val m = ctx.service(StorageStatsManager::class.java); val d = JSONObject()
        pkgs.toSet().forEach { p -> runCatching { val s = m.queryStatsForPackage(StorageManager.UUID_DEFAULT, p, Process.myUserHandle()); d.put(p, (s.appBytes + s.dataBytes) / 1024) } }
        if (d.length() == 0) return; o.put(day, d); o.keys().asSequence().toList().mapNotNull { it.toLongOrNull() }.sorted().dropLast(15).forEach { o.remove(it.toString()) }
        val t = File(sizes.path + ".new"); t.writeText(o.toString()); t.renameTo(sizes)
    }
    private fun readSizes() = runCatching { JSONObject(sizes.readText()) }.getOrDefault(JSONObject())
    /** Growth in KB per app and over how many days, from the oldest note of the last 7 days. Null until there are two days to compare. */
    @Synchronized fun growth(): Pair<Int, Map<String, Long>>? {
        val o = readSizes(); val days = o.keys().asSequence().mapNotNull { it.toLongOrNull() }.sorted().toList(); val b = days.lastOrNull() ?: return null; val a = days.firstOrNull { it >= b - 7 && it < b } ?: return null
        val x = o.getJSONObject(a.toString()); val y = o.getJSONObject(b.toString()); return (b - a).toInt() to y.keys().asSequence().filter { x.has(it) }.associateWith { y.getLong(it) - x.getLong(it) }.filterValues { it > 0 }
    }

    fun time(t: Long): String = DateFormat.getTimeFormat(ctx).format(t)
    private fun day(t: Long): String = when ((Calendar.getInstance().apply { timeInMillis = t }.apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis - today()) / DateUtils.DAY_IN_MILLIS) { 0L -> "Today"; 1L -> "Tomorrow"; in 2L..6L -> DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_WEEKDAY); else -> DateUtils.formatDateTime(ctx, t, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH) }

    companion object {
        /** Wired, Bluetooth and USB headphones. 22, 26 and 30 only exist on newer Android versions. */
        private val HEADPHONES = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 22, 26, 30)
        fun span(ms: Long): String { val m = ms / 60_000; return if (m < 1) "0m" else if (m < 60) "${m}m" else if (m % 60 == 0L) "${m / 60}h" else "${m / 60}h ${m % 60}m" }
        fun size(b: Long): String { val g = b / 1e9; return if (g >= 10) "${Math.round(g)} GB" else if (g >= 1) String.format(Locale.getDefault(), "%.1f GB", g) else if (b >= 1_000_000) "${b / 1_000_000} MB" else "${b / 1000} KB" }
        /** Growth as a share of a ring: 1 MB barely shows, 1 GB fills it. */
    }
}

/** Adds up when each app was in front, from Android's log of events. */
object Timeline {
    fun read(e: UsageEvents, from: Long, now: Long): Triple<Map<String, Long>, FloatArray, Int> { val l = ArrayList<Triple<String, Int, Long>>(); val x = UsageEvents.Event(); while (e.hasNextEvent()) { e.getNextEvent(x); l += Triple(x.packageName ?: "", x.eventType, x.timeStamp) }; return add(l, from, now) }
    fun add(l: List<Triple<String, Int, Long>>, from: Long, now: Long): Triple<Map<String, Long>, FloatArray, Int> {
        val out = HashMap<String, Long>(); val hours = FloatArray(24); var pkg: String? = null; var since = 0L; var unlocks = 0
        fun close(t: Long) { val p = pkg ?: return; pkg = null; if (t <= since) return; out[p] = (out[p] ?: 0) + t - since; var a = since; while (a < t) { val h = ((a - from) / 3_600_000).toInt(); val end = minOf(t, from + (h + 1) * 3_600_000L); if (h in 0..23) hours[h] += (end - a) / 3_600_000f; a = end } }
        for ((p, type, t) in l) when (type) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> { if (p != pkg) { close(t); pkg = p; since = t } }
            UsageEvents.Event.MOVE_TO_BACKGROUND, 23 -> if (p == pkg) close(t) // 23 = activity stopped
            16, 26, 27 -> close(t) // screen off, shutdown, startup
            18 -> unlocks++ // lock screen gone
        }
        close(now); return Triple(out, hours, unlocks)
    }
}
