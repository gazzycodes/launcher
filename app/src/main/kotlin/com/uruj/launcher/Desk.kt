package com.uruj.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Build
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.uruj.launcher.core.*
import com.uruj.launcher.data.*
import com.uruj.launcher.draw.*
import com.uruj.launcher.ui.Snap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.util.Calendar
import java.util.Locale

/** Brings the look, the apps and the phone's readings together into one picture of home, and keeps it current. */
class Desk(val ctx: Context, val scope: CoroutineScope) {
    val store = Store(ctx, scope); val apps = Apps(ctx, scope); val icons = Icons(ctx); val phone = Phone(ctx)
    val type = Type { f, v -> runCatching { Typeface.Builder(ctx.assets, f).apply { v?.let { setFontVariationSettings(it) } }.build() }.getOrNull() }
    val usage = MutableStateFlow<Usage?>(null); val usageKnown = MutableStateFlow(false); val growth = MutableStateFlow<Pair<Int, Map<String, Long>>?>(null)
    private val quick = MutableStateFlow<Map<String, Reading>>(emptyMap()); private val slow = MutableStateFlow<Map<String, Reading>>(emptyMap()); private val net = MutableStateFlow<Reading?>(null)
    private val art = MutableStateFlow(0); private val minute = MutableStateFlow(0L); val photo = MutableStateFlow<Bitmap?>(null)
    /** Which part of home is on screen, so nothing runs for a home nobody sees. */
    val visible = MutableStateFlow(false)
    /** A look being tried on without keeping it, such as a scene that switched itself on. */
    val worn = MutableStateFlow<Scene?>(null)

    val home: Flow<List<String>> get() = store.state.map { it.home }.distinctUntilChanged()
    fun app(key: String): App? = apps.all.value?.find { it.key == key }
    fun look(): Look = worn.value?.look ?: store.state.value.look
    fun derived(): Derived = Engine.derive(look())

    fun start() {
        apps.onChanged = { icons.forget(it) }; apps.start(); loadPhoto()
        scope.launch { store.state.map { it.prefs.iconPack }.distinctUntilChanged().collect { p -> withContext(Dispatchers.IO) { icons.usePack(p) }; loadArt() } }
        scope.launch { apps.all.filterNotNull().collect { all -> store.update { s -> s.without { k -> all.none { it.key == k } && apps.isGone(k) } }; if (store.state.value.home.isEmpty()) firstApps(all); loadArt() } }
        scope.launch { store.state.map { s -> needFull(s) to s.home }.distinctUntilChanged().collect { loadArt() } }
        scope.launch { Alerts.live.collect { quick.value = withContext(Dispatchers.IO) { phone.quick() } } }
        scope.launch { visible.collectLatest { on -> if (on) awake() } }
    }
    private suspend fun firstApps(all: List<App>) { val used = withContext(Dispatchers.IO) { phone.usage()?.week ?: emptyMap() }; val pick = withContext(Dispatchers.IO) { apps.suggest(all, used) }; store.update { if (it.home.isEmpty()) it.copy(home = pick) else it } }
    private fun needFull(s: HomeState) = Engine.derive(s.look).icon == 7 || s.own.values.any { it.icon == 7 } || s.scenes.any { Engine.derive(it.look).icon == 7 }

    // ---- while home is on screen ----
    private val changed = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { scope.launch { if (i?.action != Intent.ACTION_BATTERY_CHANGED) minute.value++; quick.value = withContext(Dispatchers.IO) { phone.quick() } } } }
    private suspend fun awake(): Unit = coroutineScope {
        val f = IntentFilter().apply { listOf(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED, Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED).forEach { addAction(it) } }
        minute.value++; try {
            ctx.registerReceiver(changed, f); phone.listenSteps(true) { scope.launch(Dispatchers.IO) { quick.value = phone.quick() } }
            launch(Dispatchers.IO) { quick.value = phone.quick(); readUsage(); phone.noteSizes(apps.all.value?.map { it.pkg } ?: emptyList()); growth.value = phone.growth() }
            launch { store.state.combine(worn) { s, w -> shows(Engine.derive(w?.look ?: s.look), "net") }.distinctUntilChanged().collectLatest { on -> phone.speedReset(); if (!on) net.value = null else while (true) { net.value = withContext(Dispatchers.IO) { phone.speed() }; delay(5000) } } }
            awaitCancellation()
        } finally { runCatching { ctx.unregisterReceiver(changed) }; phone.listenSteps(false) {}; store.flush() }
    }
    /** Whether this look has a place for a reading, so it is only measured when something shows it. */
    private fun shows(q: Derived, what: String): Boolean = Layouts.arrange(q, 400.0, 850.0, 20, 40.0, 40.0).widgets.any { (picks.value[it.type + it.kind] ?: Widgets.DEFAULTS[it.type]) == what }
    fun readUsage() { val u = phone.usage(); usage.value = u; usageKnown.value = true; slow.value = phone.usageReadings(u) }
    fun refresh() { scope.launch(Dispatchers.IO) { quick.value = phone.quick(); readUsage() } }

    // ---- art ----
    private var artJob: Job? = null
    private fun loadArt() { artJob?.cancel(); artJob = scope.launch(Dispatchers.IO) {
        val s = store.state.value; val all = apps.all.value ?: return@launch; val by = all.associateBy { it.key }; val first = s.home.flatMap { s.folders[it]?.apps ?: listOf(it) }.mapNotNull { by[it] }; val full = needFull(s)
        first.forEach { ensureActive(); icons.load(it, full) }; art.value++; var n = 0
        (all - first.toSet()).forEach { ensureActive(); if (icons.ready(it.key) == null) { icons.load(it, false); if (++n % 24 == 0) art.value++ } }; if (n > 0) art.value++
    } }
    val artVersion: StateFlow<Int> = art
    fun art(a: App, full: Boolean = false): Art? { icons.ready(a.key)?.takeIf { !full || it.full != null }?.let { return it }; scope.launch(Dispatchers.IO) { icons.load(a, full); art.value++ }; return null }

    // ---- photo behind home ----
    private val photoFile = File(ctx.filesDir, "photo.jpg")
    fun loadPhoto() { scope.launch(Dispatchers.IO) { photo.value = if (photoFile.exists()) BitmapFactory.decodeFile(photoFile.path) else null } }
    suspend fun setPhoto(uri: android.net.Uri): Boolean = withContext(Dispatchers.IO) { runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, o) }; val m = ctx.resources.displayMetrics; val want = maxOf(m.widthPixels, m.heightPixels); var k = 1; while (minOf(o.outWidth, o.outHeight) / (k * 2) >= minOf(m.widthPixels, m.heightPixels) && maxOf(o.outWidth, o.outHeight) / (k * 2) >= want) k *= 2
        val b = ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = k }) } ?: return@runCatching false
        val turn = if (Build.VERSION.SDK_INT >= 24) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1) else 1; val deg = when (turn) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        val r = if (deg == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(deg) }, true); photoFile.outputStream().use { r.compress(Bitmap.CompressFormat.JPEG, 92, it) }; photo.value = r; true
    }.getOrDefault(false) }

    // ---- the picture of home ----
    val picks = MutableStateFlow<Map<String, String>>(ctx.getSharedPreferences("picks", 0).all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap())
    fun choose(place: String, what: String?) { picks.value = if (what == null) picks.value - place else picks.value + (place to what); ctx.getSharedPreferences("picks", 0).edit().apply { if (what == null) remove(place) else putString(place, what) }.apply() }

    fun now(s: HomeState = store.state.value): Now { val c = Calendar.getInstance(); return Now(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), s.prefs.clock24 ?: DateFormat.is24HourFormat(ctx), DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), if (Engine.derive(look()).d > .6) "EEEEdMMM" else "EEEEdMMMM"), c).toString()) }
    val frozen = MutableStateFlow<Set<String>>(emptySet())

    fun items(s: HomeState): List<Item> {
        val all = apps.all.value?.associateBy { it.key } ?: emptyMap(); val u = usage.value; val g = growth.value; val alerts = Alerts.live.value; val top = (u?.today?.filterKeys { it != ctx.packageName }?.values?.maxOrNull() ?: 0L).coerceAtLeast(600_000L); val now = System.currentTimeMillis()
        fun item(key: String): Item? {
            val f = s.folders[key]; if (f != null) { val m = f.apps.mapNotNull { all[it] }; return Item(key, f.name, null, s.own[key], alerts = m.any { (alerts[it.pkg] ?: 0) > 0 }, members = m.map { icons.ready(it.key) }) }
            val a = all[key] ?: return null; val o = s.own[key]; val used = u?.today?.get(a.pkg); val last = u?.lastUsed?.get(a.pkg)
            val idle = if (u == null || !a.main) null else if (last == null) 90 else ((now - last) / DateUtils.DAY_IN_MILLIS).toInt(); val grew = g?.second?.get(a.pkg)
            return Item(key, o?.label ?: a.name, icons.ready(key), o, used?.let { (it.toFloat() / top).coerceIn(0f, 1f) }?.takeIf { it > .01f && a.main }, grew?.let { Phone.grewShare(it) }?.takeIf { it > .02f && a.main }, idle, a.main && (alerts[a.pkg] ?: 0) > 0, a.pkg in frozen.value,
                meta = if (u == null || !a.main) "" else if (used != null && used >= 60_000) Phone.span(used) else if (idle != null && idle in 1..89) "$idle d ago" else if (idle != null && idle >= 90) "90+ d ago" else "")
        }
        return s.home.mapNotNull { item(it) }
    }
    fun readings(items: List<Item>): Readings = Readings(quick.value + slow.value + (net.value?.let { mapOf("net" to it) } ?: emptyMap()), usage.value?.hours, items.filter { (it.used ?: 0f) > 0 }.map { Readings.AppUse(it.used!!, it.alerts, it.key) }, Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    fun snap(s: HomeState, l: Look = worn.value?.look ?: s.look): Snap { val st = worn.value?.home?.let { s.copy(home = it) } ?: s; val it = items(st); return Snap(Engine.derive(l), it, readings(it), now(s), picks.value, s.clockColor, photo.value, s.prefs.wallDim, s.prefs.lockHome || worn.value?.home != null) }
    /** A new picture of home whenever anything it shows has changed. The flag says whether to animate: looks fly, readings just update. */
    val snaps: Flow<Pair<Snap, Boolean>> = combine(store.state, worn, picks, photo) { s, _, _, _ -> s }.combine(combine(apps.all, art, quick, slow, net) { _, _, _, _, _ -> 0 }) { s, _ -> s }.combine(combine(minute, growth, frozen, usage) { _, _, _, _ -> 0 }) { s, _ -> s }.conflate().filter { apps.all.value != null }.let { up -> flow { var last: Any? = null; up.collect { s -> val key = listOf(look(), s.own, s.home, s.folders, s.clockColor, picks.value, s.prefs.wallDim, worn.value?.id); emit(snap(s) to (last != null && key != last)); last = key } } }.flowOn(Dispatchers.Default)
}
