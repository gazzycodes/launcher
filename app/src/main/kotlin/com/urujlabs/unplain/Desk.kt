package com.urujlabs.unplain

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
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.data.*
import com.urujlabs.unplain.draw.*
import com.urujlabs.unplain.power.*
import com.urujlabs.unplain.ui.Snap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.util.Calendar
import java.util.Locale

/** Brings the look, the apps and the phone's readings together into one picture of home, and keeps it current. */
class Desk(val ctx: Context, val scope: CoroutineScope) {
    val store = Store(ctx, scope); val apps = Apps(ctx, scope); val icons = Icons(ctx); val phone = Phone(ctx); val power = Power(ctx, ShizukuShell); val shizuku = MutableStateFlow(ShizukuShell.State.STOPPED)
    val fusion = Fusion(ctx, this); private val faces = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
    /** The picture of a person someone keeps on home. */
    private fun face(f: Folder): Bitmap? = f.with?.let { id -> faces[id] ?: run { scope.launch(Dispatchers.IO) { val b = f.apps.mapNotNull { app(it) }.firstNotNullOfOrNull { a -> fusion.people(a).firstOrNull { it.id == id }?.let { fusion.face(it) } }; if (b != null && faces.put(id, b) == null) art.value++ }; null } }
    val type = Type { f, v -> runCatching { Typeface.Builder(ctx.assets, f).apply { v?.let { setFontVariationSettings(it) } }.build() }.getOrNull() }
    val usage = MutableStateFlow<Usage?>(null); val usageKnown = MutableStateFlow(false); val growth = MutableStateFlow<Pair<Int, Map<String, Long>>?>(null)
    /** The switches in the launcher's own shade. */
    val quickly = Quick(ctx) { if (shizuku.value == ShizukuShell.State.READY) power.shell else null }
    /** Presses the power button through Shizuku, when that is running. The fingerprint keeps working for the next unlock. */
    fun sleep(): Boolean { if (shizuku.value != ShizukuShell.State.READY) return false; scope.launch(Dispatchers.IO) { power.shell.run("input keyevent 223") }; return true }
    private val quick = MutableStateFlow<Map<String, Reading>>(emptyMap()); private val slow = MutableStateFlow<Map<String, Reading>>(emptyMap()); private val net = MutableStateFlow<Reading?>(null)
    private val art = MutableStateFlow(0); private val minute = MutableStateFlow(0L); val photo = MutableStateFlow<Bitmap?>(null)
    /** Which part of home is on screen, so nothing runs for a home nobody sees. */
    val visible = MutableStateFlow(false)

    // ---- scenes: worked out only while home is on screen, so they cost nothing the rest of the time ----
    val moment = MutableStateFlow<Moment?>(null)
    /** A scene the person switched on or off by hand, and the one that would have been on by itself then. It holds until that one changes. */
    class Hand(val id: String?, val auto: String?)
    private val keep = ctx.getSharedPreferences("scene", 0)
    private val hand = MutableStateFlow(if (keep.contains("auto")) Hand(keep.getString("id", null), keep.getString("auto", "")!!.ifEmpty { null }) else null)
    /** What the Style panel is changing: a scene's id, or "" for the everyday home. Null leaves it to the scenes. */
    val focus = MutableStateFlow<String?>(null)
    /** The scene that is on, by id. */
    val worn = MutableStateFlow<String?>(null)
    private fun auto(s: HomeState = store.state.value) = moment.value?.let { Scenes.pick(s.scenes, it)?.id }
    fun wear(id: String?) { val h = Hand(id, auto()); hand.value = h; keep.edit().putString("id", id).putString("auto", h.auto ?: "").apply() }
    private fun letGo() { hand.value = null; keep.edit().clear().apply() }
    private fun settle(s: HomeState) { val a = if (moment.value == null) worn.value else auto(s); val h = hand.value; if (h != null && moment.value != null && h.auto != a) letGo(); val f = focus.value
        val id = if (f != null) f.ifEmpty { null } else if (hand.value != null) hand.value!!.id else a; worn.value = id?.takeIf { i -> s.scenes.any { it.id == i } } }
    /** A change to how home looks now, whichever scene is on. While home is locked, one that moves things waits in [held], and the answer is false. */
    fun change(tag: String? = null, f: (HomeState) -> HomeState): Boolean { val id = worn.value; if (!locked) { store.change(tag) { it.edit(id, f) }; return true }
        val n = store.state.value.locked(id, f); if (n == null) { held.value = { change(tag, f) }; return false }; store.change(tag) { n }; return true }

    // ---- the lock on home ----
    /** What someone wanted to do while home is locked. It waits until they unlock it, or say that it may happen this once. */
    val held = MutableStateFlow<(() -> Unit)?>(null)
    /** Unlocked for one go. It ends when home is back. */
    val once = MutableStateFlow(false)
    val locked get() = store.state.value.prefs.lockHome && !once.value
    /** Whether something that moves things may go ahead now. If not, [again] waits for the answer. */
    fun may(again: () -> Unit): Boolean { if (locked) held.value = again; return !locked }
    /** Does [f] with the lock out of the way, for the last step of something that was allowed before. */
    fun free(f: () -> Unit) { val was = once.value; once.value = true; f(); once.value = was }
    fun fix(on: Boolean) { once.value = false; held.value = null; store.update { it.copy(prefs = it.prefs.copy(lockHome = on)) } }
    val seen: HomeState get() = store.state.value.seen(worn.value)

    val home: Flow<List<String>> get() = store.state.map { it.home }.distinctUntilChanged()
    fun app(key: String): App? = apps.all.value?.find { it.key == key }
    fun look(): Look = seen.look
    fun derived(): Derived = Engine.derive(look())

    fun start() {
        apps.onChanged = { icons.forget(it); if (it == Old.PKG) { oldGone.value = !Old.here(ctx); Above.check(ctx) } }; power.check(); apps.off = { power.frozen }; apps.start(); ShizukuShell.watch { seeShizuku() }; seeShizuku(); loadPhoto()
        scope.launch { store.state.map { it.prefs.iconPack }.distinctUntilChanged().collect { p -> withContext(Dispatchers.IO) { icons.usePack(p) }; loadArt() } }
        scope.launch { apps.all.filterNotNull().collectLatest { all ->
            if (store.state.value.home.isEmpty()) firstApps(all); loadArt()
            // an app that is being updated is away for a moment. Only one that is still gone a little later loses its place
            val s = store.state.value; if (s.without(apps::isGone) != s) { delay(2500); val gone = HashMap<String, Boolean>(); store.update { x -> x.without { k -> gone.getOrPut(k) { apps.isGone(k) } } } } } }
        scope.launch { store.state.map { s -> needFull(s) to homes(s) }.distinctUntilChanged().collect { loadArt() } }
        scope.launch { Alerts.live.collect { quick.value = withContext(Dispatchers.IO) { phone.quick() } } }
        scope.launch { combine(store.state, moment, hand, focus) { s, _, _, _ -> s }.collect { settle(it) } }
        scope.launch { store.state.map { it.prefs.shade || it.prefs.peek || it.grows }.distinctUntilChanged().collect { Alerts.words(it) } }
        scope.launch { visible.collectLatest { on -> if (on) awake() } }
        scope.launch { store.state.map { it.prefs.rewind to it.prefs.rewindOut }.distinctUntilChanged().collect { (on, out) -> val new = on && !Diary.on; withContext(Dispatchers.IO) { Diary.set(ctx, on, out) }; if (new) Alerts.diary() } }
    }
    /** Only a scene that waits for a place makes the phone look up where it is. */
    fun locate(force: Boolean = false) { if (force) phone.forgetSpot(); if (force || store.state.value.scenes.any { it.on && it.place != null }) phone.locate { scope.launch(Dispatchers.IO) { moment.value = phone.moment() } } }
    private suspend fun firstApps(all: List<App>) { val used = withContext(Dispatchers.IO) { phone.usage()?.week ?: emptyMap() }; val pick = withContext(Dispatchers.IO) { apps.suggest(all, used) }; store.update { if (it.home.isEmpty()) it.copy(home = pick) else it } }
    private fun homes(s: HomeState) = (s.home + s.scenes.flatMap { it.home ?: emptyList() }).distinct()
    private fun needFull(s: HomeState) = Engine.derive(s.look).icon == 7 || s.own.values.any { it.icon == 7 } || s.scenes.any { Engine.derive(it.look).icon == 7 }

    // ---- while home is on screen ----
    private val changed = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { scope.launch { if (i?.action != Intent.ACTION_BATTERY_CHANGED) { minute.value++; locate() }; moment.value = withContext(Dispatchers.IO) { phone.moment() }; quick.value = withContext(Dispatchers.IO) { phone.quick() } } } }
    private suspend fun awake(): Unit = coroutineScope {
        val f = IntentFilter().apply { listOf(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED, Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED).forEach { addAction(it) } }
        minute.value++; if (Diary.on) Diary.fresh(ctx); try {
            launch { Alerts.look(ctx); fronts(); delay(6000); if (Alerts.on.value) { deaf.value = false; return@launch }; Alerts.look(ctx); delay(9000); deaf.value = !Alerts.on.value && Alerts.allowed(ctx); if (deaf.value) { Alerts.on.first { it }; deaf.value = false } }
            launch(Dispatchers.IO) { phone.left(); moment.value = phone.moment() }; locate(); phone.listenPlugs(true) { scope.launch(Dispatchers.IO) { moment.value = phone.moment() } }
            ctx.registerReceiver(changed, f); phone.listenSteps(true) { scope.launch(Dispatchers.IO) { quick.value = phone.quick() } }
            launch(Dispatchers.IO) { quick.value = phone.quick(); readUsage(); phone.noteSizes(apps.all.value?.map { it.pkg } ?: emptyList()); growth.value = phone.growth() }
            launch { store.state.map { it.grows }.distinctUntilChanged().collectLatest { on -> if (!on) { song.value = null; plans.value = emptyList(); return@collectLatest }; hear(Playing.now(ctx)); val p = Player(ctx) { hear(it) }; p.start(); try { minute.collect { plans.value = withContext(Dispatchers.IO) { phone.events().map { (a, b) -> News.Row(a, b) } } } } finally { p.stop() } } }
            launch { store.state.combine(worn) { s, w -> shows(Engine.derive(s.seen(w).look), "net") }.distinctUntilChanged().collectLatest { on -> phone.speedReset(); if (!on) net.value = null else while (true) { net.value = withContext(Dispatchers.IO) { phone.speed() }; delay(5000) } } }
            awaitCancellation()
        } finally { runCatching { ctx.unregisterReceiver(changed) }; phone.listenSteps(false) {}; phone.listenPlugs(false) {}; store.flush() }
    }
    /** Whether this look has a place for a reading, so it is only measured when something shows it. */
    private fun shows(q: Derived, what: String): Boolean = Layouts.arrange(q, 400.0, 850.0, 20, 40.0, 40.0).widgets.any { (picks.value[it.type + it.kind] ?: Widgets.DEFAULTS[it.type]) == what }
    fun readUsage() { val u = phone.usage(); usage.value = u; usageKnown.value = true; slow.value = phone.usageReadings(u) }
    fun refresh() { scope.launch(Dispatchers.IO) { quick.value = phone.quick(); readUsage() } }

    // ---- what waits ----
    /** Apps that were opened from somewhere else have nothing new any more. Only Android knows of them, and tells it with usage access. */
    private suspend fun fronts() { val from = Alerts.oldest() ?: return; withContext(Dispatchers.IO) { phone.fronts(from) }?.let { Alerts.fronts(it) } }
    /** Notification access is on, and yet Android tells us nothing. Only someone who switches it off and on again can mend that. */
    val deaf = MutableStateFlow(false)
    private var tally: Triple<Any?, Any?, Map<String, Int>>? = null
    /** How much waits for each app, by [App.whose]. The same numbers wherever a badge is drawn. */
    fun waits(): Map<String, Int> { val live = Alerts.live.value; val list = apps.all.value; tally?.let { if (it.first === live && it.second === list) return it.third }
        val out = Waits.forApps(live, whose(list), if (live.keys.any { it.substringBeforeLast('#') in Waits.CALLING }) dialer() else null); tally = Triple(live, list, out); return out }
    private fun whose(l: List<App>?) = l?.map { it.whose }?.toSet() ?: emptySet()
    private fun dialer() = runCatching { ctx.service(android.telecom.TelecomManager::class.java).defaultDialerPackage }.getOrNull()
    private var rest: Triple<Any?, Any?, Map<String, Left>>? = null
    /** What came for each app since it was last opened, by [App.whose]. */
    fun left(): Map<String, Left> { val all = Alerts.left.value; val list = apps.all.value; rest?.let { if (it.first === all && it.second === list) return it.third }
        val a = whose(list); val d = if (all.keys.any { it.substringBeforeLast('#') in Waits.CALLING }) dialer() else null; val out = HashMap<String, Left>(); for ((k, l) in all) Waits.icon(k, a, d).let { out[it] = out[it]?.with(l) ?: l }; rest = Triple(all, list, out); return out }
    /** How strongly the hollow ring shows on an app, null for none. A number says more, so it comes first. */
    fun ring(a: App, p: Prefs): Float? = if (!p.missed || p.badges == 0 || a.whose in p.badgeOut || (waits()[a.whose] ?: 0) > 0) null else left()[a.whose]?.ring(System.currentTimeMillis())

    // ---- what large apps have to say ----
    private class Song(val pkg: String, val news: News); private val song = MutableStateFlow<Song?>(null); private val plans = MutableStateFlow<List<News.Row>>(emptyList()); private var cover: Pair<String, Bitmap?>? = null
    var playing: Playing? = null; private set
    private fun hear(p: Playing?) { playing = p; song.value = p?.let { val id = "${it.pkg} ${it.title} ${it.by}"; if (cover?.first != id || cover?.second == null) cover = id to it.cover(); Song(it.pkg, News(Grow.SONG, listOf(News.Row(it.title, it.by)), listOf("Back", if (it.on) "Pause" else "Play", "Next"), cover?.second, it.on)) } }
    /** The notification that a large app shows first. */
    fun latest(a: App): List<Note> = Alerts.notes.value.filter { it.pkg == a.pkg && it.user == a.user && !it.media }.let { l -> l.filter { !it.stays }.ifEmpty { l } }.take(8)
    private fun news(a: App): News? { past.value?.let { t -> val l = t.waited.filter { it.pkg == a.pkg && it.user == (if (a.main) 0L else a.serial) }.take(8); return if (l.isEmpty()) null else News(Grow.WORDS, l.map { News.Row(it.head, it.text) }, tail = l.size == 1 && '\n' in l[0].text) }; val p = song.value; if (p != null && p.pkg == a.pkg && a.main) return p.news
        val l = latest(a); if (l.isNotEmpty()) return News(Grow.WORDS, l.map { News.Row(it.title, it.text) }, if (l.size == 1) l[0].acts.map { it.label } else emptyList(), tail = l.size == 1 && l[0].talk, progress = if (l.size == 1) l[0].progress else null)
        return if (a.pkg in phone.calendars && a.main && plans.value.isNotEmpty()) News(Grow.EVENTS, plans.value) else null }

    // ---- art ----
    private var artJob: Job? = null
    private fun loadArt() { artJob?.cancel(); artJob = scope.launch(Dispatchers.IO) {
        val s = store.state.value; val all = apps.all.value ?: return@launch; val by = all.associateBy { it.key }; val first = homes(s).flatMap { s.folders[it]?.apps ?: listOf(it) }.mapNotNull { by[it] }; val full = needFull(s)
        first.forEach { ensureActive(); icons.load(it, full) }; art.value++; var n = 0
        (all - first.toSet()).forEach { ensureActive(); if (icons.ready(it.key) == null) { icons.load(it, false); if (++n % 24 == 0) art.value++ } }; if (n > 0) art.value++
    } }
    val artVersion: StateFlow<Int> = art
    fun art(a: App, full: Boolean = false): Art? { icons.ready(a.key)?.takeIf { !full || it.full != null }?.let { return it }; scope.launch(Dispatchers.IO) { icons.load(a, full); art.value++ }; return null }

    /** Changes when the old Unplain comes or goes, for the pages that speak of it. */
    val oldGone = MutableStateFlow(!Old.here(ctx))

    // ---- photo behind home ----
    private val photoFile = File(ctx.filesDir, "photo.jpg")
    fun loadPhoto() { scope.launch(Dispatchers.IO) { photo.value = if (photoFile.exists()) BitmapFactory.decodeFile(photoFile.path) else null } }
    /** The picture as it is kept, for a backup. */
    fun photoBytes(): ByteArray? = photoFile.takeIf { it.exists() }?.let { f -> runCatching { f.readBytes() }.getOrNull() }
    /** A picture out of a backup. */
    fun putPhoto(b: ByteArray): Boolean { val p = runCatching { BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() ?: return false; return runCatching { photoFile.writeBytes(b) }.isSuccess.also { if (it) photo.value = p } }
    suspend fun setPhoto(uri: android.net.Uri): Boolean = withContext(Dispatchers.IO) { runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, o) }; val m = ctx.resources.displayMetrics; val want = maxOf(m.widthPixels, m.heightPixels); var k = 1; while (minOf(o.outWidth, o.outHeight) / (k * 2) >= minOf(m.widthPixels, m.heightPixels) && maxOf(o.outWidth, o.outHeight) / (k * 2) >= want) k *= 2
        val b = ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = k }) } ?: return@runCatching false
        val turn = if (Build.VERSION.SDK_INT >= 24) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1) else 1; val deg = when (turn) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        val r = if (deg == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(deg) }, true); photoFile.outputStream().use { r.compress(Bitmap.CompressFormat.JPEG, 92, it) }; photo.value = r; true
    }.getOrDefault(false) }

    // ---- a moment that was ----
    /** Home turned back to [at]. */
    class Past(val at: Long, val day: Rewind, val opened: List<Pair<String, Long>>) { val waited = day.at(at) }
    val past = MutableStateFlow<Past?>(null)

    // ---- the picture of home ----
    val picks: StateFlow<Map<String, String>> = store.state.map { it.picks }.stateIn(scope, SharingStarted.Eagerly, store.state.value.picks)
    fun choose(place: String, what: String?) = store.update { it.copy(picks = if (what == null) it.picks - place else it.picks + (place to what)) }

    fun now(s: HomeState = store.state.value): Now { val then = past.value; val c = Calendar.getInstance().apply { then?.let { timeInMillis = it.at } }; return Now(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), s.prefs.clock24 ?: DateFormat.is24HourFormat(ctx), DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), if (Engine.derive(look()).d > .6) "EEEEdMMM" else "EEEEdMMMM"), c).toString(), if (then != null) null else c.get(Calendar.SECOND), then != null) }
    fun seeShizuku() { shizuku.value = if (power.shell === ShizukuShell) ShizukuShell.state(ctx) else ShizukuShell.State.READY }

    /** With [places], for home itself, places without an app are in the list as well, so nothing else moves up while an app is away. */
    fun items(s: HomeState, keys: List<String> = s.home, sayWork: Boolean = false, places: Boolean = false): List<Item> {
        val all = apps.all.value?.associateBy { it.key } ?: emptyMap(); val u = usage.value; val g = growth.value; val alerts = past.value?.waited?.groupingBy { Waits.key(it.pkg, it.user) }?.eachCount() ?: waits(); fun many(a: App) = if (a.whose in s.prefs.badgeOut) 0 else alerts[a.whose] ?: 0
        val top = (u?.today?.filterKeys { it != ctx.packageName }?.values?.maxOrNull() ?: 0L).coerceAtLeast(600_000L); val now = System.currentTimeMillis()
        val living = Engine.derive(s.look).living > .1; val names = s.trims[Trim.NAMES]
        fun face(k: String) = s.own[k]?.font ?: names?.font
        fun size(k: String) = s.own[k]?.text ?: names?.text
        fun item(key: String): Item? {
            val f = s.folders[key]; if (f != null) { val m = f.apps.mapNotNull { all[it] }; val left = if (f.fuse == Fuse.SLEEP) Sleep.left() else 0; return Item(key, if (left > 0) "$left min left" else f.name, null, s.own[key], alerts = m.any { many(it) > 0 }, members = m.map { icons.ready(it.key) }, badge = Waits.text(m.distinctBy { it.whose }.sumOf { many(it) }, s.prefs.badges), left = if (past.value != null || m.any { many(it) > 0 }) null else m.mapNotNull { ring(it, s.prefs) }.maxOrNull(), face = face(key), text = size(key), fused = f.fuse != null, photo = if (f.fuse == Fuse.PERSON) face(f) else null) }
            if (key.startsWith(HomeState.GAP)) return if (places) Item(key, "Add", null, null, gap = true) else null
            val a = all[key] ?: return if (places) Item(key, "", null, s.own[key], away = true) else null; val o = s.own[key]; val used = u?.today?.get(a.pkg); val rest = u?.idle(a); val idle = rest?.first; val grew = g?.second?.get(a.pkg)
            return Item(key, (o?.label ?: a.name) + (if (sayWork && !a.main) " (work)" else ""), icons.ready(key), o, used?.let { (it.toFloat() / top).coerceIn(0f, 1f) }?.takeIf { it > .01f && a.main }, s.prefs.growth && a.main && (grew ?: 0L) > MUCH, idle, many(a) > 0, a.frozen || (sayWork && a.quiet),
                meta = if (u == null || !a.main) "" else if (used != null && used >= 60_000) Phone.span(used) else if (idle != null && idle >= 1) "$idle${if (rest.second) "" else "+"} d ago" else "", badge = Waits.text(many(a), s.prefs.badges), left = if (past.value != null) null else ring(a, s.prefs), resting = s.prefs.moons && living && (idle ?: 0) > 14, face = face(key), text = size(key), news = if (places && (o?.live ?: s.prefs.grow) && !a.frozen) news(a) else null, level = if (!s.prefs.levels || !a.main || used == null || used < 60_000) null else (used.toFloat() / top).coerceIn(0f, 1f))
        }
        return keys.mapNotNull { item(it) }
    }
    /** From how many KB on an app is said to have grown much. */
    private val MUCH = 50 * 1024L
    fun readings(items: List<Item>): Readings = Readings(quick.value + slow.value + (net.value?.let { mapOf("net" to it) } ?: emptyMap()), usage.value?.hours, items.filter { (it.used ?: 0f) > 0 }.map { Readings.AppUse(it.used!!, it.alerts, it.key) }, Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    fun snap(all: HomeState, look: Look? = null): Snap { val s = all.seen(worn.value); val it = items(s, places = true); return Snap(Engine.derive(look ?: s.look), it, readings(it), now(s), picks.value, s.clockColor, photo.value, s.prefs.wallDim, s.prefs.lockHome && !once.value, s.nudges, s.stretch, s.trims, s.cells, s.prefs.gaps != Prefs.EMPTY) }
    /** A new picture of home whenever anything it shows has changed. The flag says whether to animate: looks fly, readings just update. */
    val snaps: Flow<Pair<Snap, Boolean>> = combine(store.state, worn, picks, photo, once) { s, _, _, _, _ -> s }.combine(combine(apps.all, art, quick, slow, net) { _, _, _, _, _ -> 0 }) { s, _ -> s }.combine(combine(minute, growth, usage) { _, _, _ -> 0 }) { s, _ -> s }.combine(combine(Alerts.notes, song, plans, Sleep.until, past) { _, _, _, _, _ -> 0 }) { s, _ -> s }.combine(combine(Alerts.live, Alerts.left) { _, _ -> 0 }) { s, _ -> s }.conflate().filter { apps.all.value != null }.let { up -> flow { var last: Any? = null; up.collect { s -> val n = snap(s); val key = listOf(look(), s.own, seen.home, s.folders, s.clockColor, picks.value, s.prefs.wallDim, worn.value, s.nudges, s.stretch, s.trims, s.grids, s.prefs.gaps, n.items.map { it.news }); emit(n to (last != null && key != last)); last = key } } }.flowOn(Dispatchers.Default)
}
