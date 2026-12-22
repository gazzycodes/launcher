package com.uruj.launcher

import android.Manifest
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.uruj.launcher.core.*
import com.uruj.launcher.data.*
import com.uruj.launcher.power.*
import com.uruj.launcher.ui.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.random.Random

/** What is open over home. */
sealed class Panel { object None : Panel(); data class Style(val page: Page) : Panel(); data class All(val query: String, val keyboard: Boolean) : Panel(); data class Hold(val key: String, val home: Boolean) : Panel(); data class InFolder(val key: String) : Panel(); object Board : Panel(); object Picker : Panel(); data class Setting(val page: String) : Panel(); data class Deck(val at: Int) : Panel(); object Setup : Panel(); data class Load(val look: Look) : Panel(); data class SceneP(val page: String) : Panel(); data class PowerP(val page: String) : Panel(); data class Permit(val id: String, val from: Panel) : Panel() }

class MainActivity : ComponentActivity() {
    private val desk get() = (application as LauncherApp).desk; private val store get() = desk.store
    private lateinit var home: HomeView; private lateinit var frame: FrameLayout; private lateinit var minis: Minis; private val widgets by lazy { Host(applicationContext) }
    private var panel by mutableStateOf<Panel>(Panel.None); private var trayHeight by mutableIntStateOf(0); private var insetTop = 0; private var insetBottom = 0; private val access = mutableStateOf(emptyList<Access>()); private var isHome by mutableStateOf(true); private var started = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Guard.unsafe(this)) { Guard.simple(this, { restart() }) { store.update { it.copy(look = HomeState.START.copy(), own = emptyMap(), clockColor = null) }; store.flush(); window.decorView.postDelayed({ restart() }, 600) }; return }
        started = true; minis = Minis(desk); home = HomeView(this, desk.type); frame = FrameLayout(this); frame.addView(home, FrameLayout.LayoutParams(-1, -1))
        val panels = ComposeView(this); panels.setContent { Root() }; frame.addView(panels, FrameLayout.LayoutParams(-1, -1)); setContentView(frame)
        @Suppress("DEPRECATION") run { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION }
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false); if (Build.VERSION.SDK_INT >= 29) { window.isNavigationBarContrastEnforced = false; window.isStatusBarContrastEnforced = false }; if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        frame.setOnApplyWindowInsetsListener { _, i -> read(i); i }
        home.onTap = ::tap; home.onHold = ::hold; home.onSwipe = { act(when (it) { 'u' -> "up"; 'd' -> "down"; 'l' -> "left"; else -> "right" }) }; home.onDouble = { act("double") }; home.onNudge = { id, n -> val l = desk.derived().layout; desk.change { it.nudge(l, id, n) }; if (panel is Panel.Style) panel = Panel.Style(Page.Piece(id)) }; home.onDragStart = { panel = Panel.None }
        home.onMove = { k, i -> desk.change { it.move(k, i) } }; home.onGroup = { k, t -> desk.change { it.group(k, t, "Folder") }; Toast.makeText(this, "Folder made. Tap it to name it.", Toast.LENGTH_SHORT).show() }
        lifecycleScope.launch { desk.snaps.collect { (s, move) -> home.submit(s, move && panel !is Panel.All); bars(s) } }
        lifecycleScope.launch { store.state.collect { s -> pads(s); showBars(s.prefs.showStatusBar) } }
        window.decorView.postDelayed({ Guard.fine(this) }, 20_000)
        if (store.startedOver) Toast.makeText(this, "Your setup file couldn't be read, so home starts fresh.", Toast.LENGTH_LONG).show()
        if (!store.state.value.setupDone) panel = Panel.Deck(0); take(intent)
    }
    private fun restart() { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); android.os.Process.killProcess(android.os.Process.myPid()) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (!started) return; if (!take(i) && panel !is Panel.Deck && panel !is Panel.Setup && !(panel is Panel.Permit && !desk.visible.value)) panel = Panel.None }
    /** A look's link or code, from a scanned QR or another app. */
    private fun take(i: Intent?): Boolean { val t = i?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return false; val k = ShareCode.find(t.removePrefix(Minis.SCHEME)) ?: return false; if (store.state.value.setupDone) panel = Panel.Load(k) else store.update { it.copy(look = k) }; i.action = Intent.ACTION_MAIN; i.data = null; return true }
    override fun onStart() { super.onStart(); if (!started) return; desk.visible.value = true; widgets.listen(true); check() }
    override fun onStop() { super.onStop(); if (!started) return; desk.visible.value = false; widgets.listen(false); if (panel is Panel.All || panel is Panel.Hold || panel is Panel.InFolder) panel = Panel.None }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f && started) { frame.rootWindowInsets?.let { read(it) }; check(); desk.seeShizuku() } }

    // ---- bars and room ----
    private fun read(i: WindowInsets) { if (Build.VERSION.SDK_INT >= 30) { val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); insetTop = b.top; insetBottom = b.bottom } else @Suppress("DEPRECATION") { val r = frame.rootWindowInsets ?: i; insetTop = maxOf(r.systemWindowInsetTop, r.stableInsetTop.takeIf { store.state.value.prefs.showStatusBar } ?: 0); insetBottom = maxOf(r.stableInsetBottom, r.systemWindowInsetBottom.takeIf { it < 100 * resources.displayMetrics.density } ?: 0) }; pads(store.state.value) }
    private fun pads(s: HomeState) { val d = resources.displayMetrics.density; home.pads((insetTop / d).coerceAtLeast(24f) + 14f, insetBottom / d + (if (s.prefs.navButtons) 64f else 18f)) }
    private fun bars(s: Snap) { val light = Engine.lum(s.q.bg) > .4; if (Build.VERSION.SDK_INT >= 30) { val m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; window.insetsController?.setSystemBarsAppearance(if (light) m else 0, m) } else @Suppress("DEPRECATION") { val m = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; window.decorView.systemUiVisibility = window.decorView.systemUiVisibility.let { if (light) it or m else it and m.inv() } } }
    private var barsShown = true
    private fun showBars(on: Boolean) { if (on == barsShown) return; barsShown = on; if (Build.VERSION.SDK_INT >= 30) window.insetsController?.let { c -> if (on) c.show(WindowInsets.Type.statusBars()) else { c.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; c.hide(WindowInsets.Type.statusBars()) } } else @Suppress("DEPRECATION") { val m = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY; window.decorView.systemUiVisibility = window.decorView.systemUiVisibility.let { if (on) it and m.inv() else it or m } } }
    /** While the tray is open, home shrinks to a small live phone above it. */
    private fun stage(open: Boolean) {
        val h = home.height.toFloat(); if (h == 0f) return; val d = resources.displayMetrics.density; val room = h - trayHeight - insetTop - 20 * d; val z = if (open) (room / h).coerceIn(.2f, .92f) else 1f; home.pivotX = home.width / 2f; home.pivotY = 0f; home.clipToOutline = open
        home.outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, if (open) 40 * d else 0f) }; home.animate().scaleX(z).scaleY(z).translationY(if (open) insetTop + 6 * d else 0f).setDuration(320).setInterpolator(DecelerateInterpolator(2f)).start()
    }

    // ---- taps and gestures ----
    private fun tap(h: Hit) {
        val p = panel; if (p is Panel.Style) { if (p.page is Page.Edit || p.page is Page.Piece) panel = Panel.Style(Page.Piece(home.idOf(h))); return }; if (p !is Panel.None) return
        when (h) { is Hit.AppHit -> open(h.key, h.box); is Hit.ClockHit -> act("clock"); is Hit.Prompt -> panel = Panel.All("", true); is Hit.Empty -> Unit; is Hit.WidgetHit -> widget(h) }
    }
    private fun widget(h: Hit.WidgetHit) { val miss = when (h.slot.type) { "radar", "graph" -> if (desk.usage.value == null) "usage" else null; else -> need(h.what)?.takeIf { it in missing() } }
        if (miss != null) allow(miss) else when (if (h.slot.type == "date") "event" else if (h.slot.type == "radar" || h.slot.type == "graph") "screen" else if (h.slot.type == "text") "storage" else h.what) {
            "event" -> desk.apps.start(Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(System.currentTimeMillis().toString()).build())); "alarm" -> alarms(); "battery", "temp" -> desk.apps.start(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)); "storage", "memory" -> desk.apps.start(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            "net" -> desk.apps.start(Intent(Settings.ACTION_WIRELESS_SETTINGS)); "alerts" -> Hands.shade(this, false); "screen", "unlocks" -> panel = Panel.All("most used", false); else -> Unit } }
    private fun hold(h: Hit) { if (panel !is Panel.None) return; when (h) { is Hit.AppHit -> panel = Panel.Hold(h.key, true); is Hit.Empty -> act("hold"); is Hit.ClockHit -> panel = Panel.Style(Page.Piece("clock")); is Hit.WidgetHit -> panel = Panel.Style(Page.Piece(home.idOf(h))); is Hit.Prompt -> panel = Panel.All("", true) } }
    private fun act(gesture: String) { if (panel is Panel.None) run(store.state.value.prefs.gestures[gesture] ?: Prefs.DEFAULT_GESTURES[gesture] ?: "none") }
    private fun run(what: String) { when (what) { "apps" -> panel = Panel.All("", false); "search" -> panel = Panel.All("", true); "notifications" -> Hands.shade(this, false); "quick" -> Hands.shade(this, true); "board" -> panel = Panel.Board; "style" -> panel = Panel.Style(Page.Dials); "shuffle" -> shuffle(); "alarms" -> alarms(); "calendar" -> desk.apps.start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)); "settings" -> desk.apps.start(Intent(Settings.ACTION_SETTINGS)); "lock" -> if (!Hands.lock()) allow("lock") } }
    private fun alarms() { if (!desk.apps.start(Intent(AlarmClock.ACTION_SHOW_ALARMS))) say("No clock app answered.") }
    private fun shuffle() = desk.change { it.copy(look = it.taste.shuffle(it.look, Random.Default)) }
    private fun say(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun open(key: String, box: android.graphics.RectF? = null) {
        if (key.startsWith(HomeState.FOLDER)) { panel = Panel.InFolder(key); return }; val a = desk.app(key) ?: return say("That app isn't on the phone any more."); if (a.frozen) { thaw(a, true); return }
        val r = box?.let { val at = IntArray(2); home.getLocationOnScreen(at); android.graphics.Rect(it.left.toInt() + at[0], it.top.toInt() + at[1], it.right.toInt() + at[0], it.bottom.toInt() + at[1]) }; if (!desk.apps.open(a, r)) say("${a.name} couldn't be opened.")
    }

    // ---- power tools ----
    private var busy by mutableStateOf<String?>(null)
    /** Runs one tool, shows what it is doing, and says how it went. */
    private fun tool(doing: String, done: String? = null, then: () -> Unit = {}, f: suspend () -> String?) { if (busy != null) return say("One moment, still busy."); busy = "$doing…"; lifecycleScope.launch { val bad = f(); busy = null; desk.seeShizuku(); if (bad != null) say(bad) else { done?.let { say(it) }; then() } } }
    private fun thaw(a: App, open: Boolean) {
        if (desk.shizuku.value != ShizukuShell.State.READY) { say("${a.name} is frozen and Shizuku isn't running. Press Enable on this page to turn it on."); if (!desk.apps.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))) panel = Panel.PowerP(""); return }
        tool("Unfreezing ${a.name}", if (open) null else "${a.name} is back.", { desk.apps.load(a.pkg); if (open) lifecycleScope.launch { repeat(20) { if (desk.apps.open(a, null)) return@launch; delay(100) } } }) { desk.power.thaw(a.pkg) }
    }
    private fun freeze(a: App) = tool("Freezing ${a.name}", "${a.name} is frozen. Open it any time to bring it back.", { desk.apps.load(a.pkg) }) { desk.power.freeze(a.pkg, a.name) }
    private fun clear(a: App) = tool("Clearing", "${a.name}'s cache is cleared.") { desk.power.clearCache(a.pkg) }
    private fun powerItems(a: App): List<MenuItem> { if (!a.main) return emptyList(); val done = { panel = Panel.None }; val p = desk.power
        if (desk.shizuku.value != ShizukuShell.State.READY) return listOf(MenuItem("Freeze, clear cache and more", glyph = Glyphs.GEAR) { panel = Panel.PowerP("") })
        return listOfNotNull(if (a.frozen) MenuItem("Unfreeze", glyph = Glyphs.CHECK) { done(); thaw(a, false) } else if (p.keepOn(a.pkg) == null) MenuItem("Freeze", glyph = Glyphs.CLOSE) { done(); freeze(a) } else null, if (p.oneCache && !a.frozen) MenuItem("Clear its cache", glyph = Glyphs.TRASH) { done(); clear(a) } else null,
            if (a.frozen) null else p.limited(a.pkg).let { on -> MenuItem(if (on) "Let it run in the background" else "Stop it in the background", glyph = Glyphs.GEAR) { done(); tool("Changing", if (on) "${a.name} may run in the background again." else "${a.name} won't run in the background. Its messages may come late.") { p.limit(a.pkg, a.name, !on) } } }) }

    // ---- what it may read ----
    private fun need(what: String) = when (what) { "screen", "unlocks" -> "usage"; "event" -> "calendar"; "steps" -> "steps"; "alerts" -> "alerts"; else -> null }
    private fun missing() = access.value.filter { !it.on }.map { it.id }.toSet()
    private fun check() { val p = desk.phone; val before = access.value.filter { it.on }.map { it.id }; access.value = listOf(Access("usage", "Usage access", "Screen time, rings on icons, what you use most, and which apps grew", p.canUsage()), Access("alerts", "Notification dots", "Marks apps with something waiting. It never reads what they say", Alerts.allowed(this)), Access("calendar", "Calendar", "Your next event on home", p.can(Manifest.permission.READ_CALENDAR)), Access("steps", "Steps", "Counts from the phone's own sensor", p.canSteps()), Access("lock", "Over other apps, and lock", "Draws the edge panel and camera ring, and lets a gesture lock the phone", Hands.allowed(this))).filter { it.id != "steps" || p.hasSteps }
        if (before != access.value.filter { it.on }.map { it.id }) desk.refresh(); isHome = desk.apps.home() == packageName; (panel as? Panel.Permit)?.let { w -> if (access.value.any { it.id == w.id && it.on }) panel = w.from } }
    private val asks = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) say("Not allowed. You can change it in Settings, under what it may read."); check(); desk.refresh() }
    private fun allow(id: String) { if (id == "calendar" || id == "steps") grant(id) else panel = Panel.Permit(id, panel.let { if (it is Panel.Permit) it.from else it }) }
    private fun grant(id: String) { when (id) {
        "usage" -> { if (!desk.apps.start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName")))) desk.apps.start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        "alerts" -> if (Build.VERSION.SDK_INT < 30 || !desk.apps.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Alerts.name(this).flattenToString()))) desk.apps.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        "calendar" -> if (desk.phone.can(Manifest.permission.READ_CALENDAR)) mine() else asks.launch(Manifest.permission.READ_CALENDAR); "steps" -> desk.phone.stepPermission?.let { if (desk.phone.can(it)) mine() else asks.launch(it) }
        "lock" -> desk.apps.start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
    private var finding by mutableStateOf<String?>(null)
    private val askPlace = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) store.state.value.scenes.find { it.id == finding }?.let { find(it) } else { finding = null; say("Not allowed, so this scene can't wait for a place.") } }
    private fun placeHere(c: Scene) { finding = c.id; if (desk.phone.canPlace()) find(c) else askPlace.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    private fun find(c: Scene) { finding = c.id; lifecycleScope.launch { val got = CompletableDeferred<Unit>(); desk.phone.forgetSpot(); desk.phone.locate { got.complete(Unit) }; val p = if (withTimeoutOrNull(20_000) { got.await() } != null) desk.phone.spot else null; finding = null
        if (p == null) say("The phone couldn't tell where it is. Check that location is on, then try again.") else store.change { h -> h.copy(scenes = h.scenes.map { if (it.id == c.id) it.copy(place = p) else it }) } } }
    /** Android 13 and newer hold some settings back from apps that no store installed. */
    private val fromStore by lazy { Build.VERSION.SDK_INT >= 30 && runCatching { packageManager.getInstallSourceInfo(packageName).installingPackageName in setOf("com.android.vending", "org.fdroid.fdroid") }.getOrDefault(false) }
    private fun mine() = desk.apps.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    // ---- files, pictures, widgets ----
    private val getPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) lifecycleScope.launch { if (desk.setPhoto(u)) desk.change { it.copy(look = it.look.pin("wall", 12), prefs = if (it.prefs.wallDim == 0) it.prefs.copy(wallDim = 25) else it.prefs) } else say("That picture couldn't be opened.") } }
    private val getCode = registerForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) lifecycleScope.launch { val k = withContext(Dispatchers.Default) { runCatching { contentResolver.openInputStream(u).use { BitmapFactory.decodeStream(it) } }.getOrNull()?.let { minis.read(it) } }; if (k != null) panel = Panel.Load(k) else say("No look was found in that picture.") } }
    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> if (u != null) lifecycleScope.launch { val ok = withContext(Dispatchers.IO) { runCatching { contentResolver.openOutputStream(u, "wt")!!.use { it.write(HomeState.write(store.state.value).toByteArray()) } }.isSuccess }; say(if (ok) "Backup saved." else "The backup couldn't be saved there.") } }
    private val load = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) lifecycleScope.launch { val s = withContext(Dispatchers.IO) { runCatching { contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() } }.getOrNull()?.let { HomeState.read(it) } }; if (s == null) say("That isn't a backup of this launcher.") else { store.replaceAll(s.copy(board = store.state.value.board, setupDone = true).without { desk.apps.isGone(it) }); say("Backup loaded. Undo brings back what you had."); panel = Panel.None } } }
    private fun wallpaper(lock: Boolean) { val q = desk.derived(); lifecycleScope.launch { val ok = withContext(Dispatchers.Default) { runCatching { val b = Bitmap.createBitmap(home.width, home.height, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = desk.photo.value; val d = resources.displayMetrics.density; if (q.wall == 12 && p != null) com.uruj.launcher.draw.Wall.photo(c, p, q, b.width.toFloat(), b.height.toFloat(), store.state.value.prefs.wallDim) else { c.scale(d, d); com.uruj.launcher.draw.Wall.draw(c, q, b.width / d, b.height / d) }; WallpaperManager.getInstance(this@MainActivity).setBitmap(b, null, true, if (lock) WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM) }.isSuccess }; say(if (!ok) "Android didn't accept the wallpaper." else if (lock) "It's on your lock screen now." else "It's behind everything now.") } }
    private fun send() { lifecycleScope.launch { val k = desk.look(); val b = minis.card(k) ?: return@launch say("The picture couldn't be made."); val f = File(cacheDir, "share").apply { mkdirs() }.let { File(it, "look-${ShareCode.encode(k).take(9)}.png") }; withContext(Dispatchers.IO) { f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }; val u = FileProvider.getUriForFile(this@MainActivity, "$packageName.files", f); desk.apps.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_TEXT, "My home screen look: ${ShareCode.encode(k)}").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = ClipData.newRawUri(null, u) }, null)) } }
    private fun copy(t: String) { service(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Look", t)); if (Build.VERSION.SDK_INT < 33) say("Copied.") }
    private var adding = -1
    private val bind = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val id = adding; if (id < 0) return@registerForActivityResult; if (r.resultCode == RESULT_OK) setUp(id) else { widgets.remove(id); adding = -1 } }
    private fun addWidget(c: Host.Choice) { panel = Panel.Board; val id = widgets.host.allocateAppWidgetId(); adding = id; if (runCatching { widgets.manager.bindAppWidgetIdIfAllowed(id, c.info.profile, c.info.provider, null) }.getOrDefault(false)) setUp(id) else runCatching { bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, c.info.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, c.info.profile)) }.onFailure { widgets.remove(id); say("Android didn't let this widget be added.") } }
    private fun setUp(id: Int) { val i = widgets.manager.getAppWidgetInfo(id); val optional = Build.VERSION.SDK_INT >= 28 && i != null && i.widgetFeatures and (android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0; if (i?.configure != null && !optional && runCatching { @Suppress("DEPRECATION") widgets.host.startAppWidgetConfigureActivityForResult(this, id, 0, CONFIGURE, null) }.isSuccess) return; keep(id) }
    @Deprecated("Widgets still answer the old way") override fun onActivityResult(code: Int, result: Int, data: Intent?) { @Suppress("DEPRECATION") super.onActivityResult(code, result, data); if (code == CONFIGURE) { val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, adding) ?: adding; if (result == RESULT_OK && id >= 0) keep(id) else if (id >= 0) { widgets.remove(id); adding = -1 } } }
    private fun keep(id: Int) { adding = -1; val d = resources.displayMetrics.density; val h = widgets.manager.getAppWidgetInfo(id)?.let { (it.minHeight / d).toInt() } ?: 120; store.update { s -> if (s.board.any { it.id == id }) s else s.copy(board = s.board + BoardItem(id, h.coerceIn(90, 420))) } }

    // ---- lists and commands ----
    private fun entry(a: App, s: HomeState, side: String = "") = DrawerApp(a.key, s.own[a.key]?.label ?: a.name, a.key in s.hidden, a.frozen || a.quiet, !a.main, a.main && (Alerts.live.value[a.pkg] ?: 0) > 0, (desk.usage.value?.week?.get(a.pkg) ?: 0L).toDouble(), side)
    private fun listFor(c: Command, all: List<App>, s: HomeState): Pair<String, List<DrawerApp>>? { val u = desk.usage.value; val day = 86_400_000L; val now = System.currentTimeMillis(); val need = "Allow usage access in Settings to see this." to emptyList<DrawerApp>(); val mine = all.filter { it.main }.distinctBy { it.pkg }
        return when (c) { is Command.Grew -> { val g = desk.growth.value; if (u == null) need else if (g == null) "Sizes were first noted today, so growth shows from tomorrow." to emptyList() else (if (g.second.none { it.value > 1024 }) "Nothing grew by more than 1 MB in ${g.first} ${if (g.first == 1) "day" else "days"}." else "Since ${g.first} ${if (g.first == 1) "day" else "days"} ago") to mine.mapNotNull { a -> g.second[a.pkg]?.takeIf { it > 1024 }?.let { a to it } }.sortedByDescending { it.second }.map { entry(it.first, s, "+" + Phone.size(it.second * 1024)) } }
            is Command.Unused -> if (u == null) need else "Not opened in the last 14 days, as far as Android remembers" to mine.filter { !it.system }.mapNotNull { a -> u.idle(a)?.let { a to it } }.filter { it.second.first > 14 }.sortedByDescending { it.second.first }.map { (a, t) -> entry(a, s, "${t.first}${if (t.second) "" else "+"} days") }
            is Command.MostUsed -> if (u == null) need else (if (u.week.none { it.value > 60_000 && it.key != packageName }) "Nothing was open for more than a minute yet." else "In the last 7 days") to mine.filter { (u.week[it.pkg] ?: 0) > 60_000 }.sortedByDescending { u.week[it.pkg] }.map { entry(it, s, Phone.span(u.week[it.pkg]!!)) }; else -> null } }
    private fun offers(c: Command, all: List<App>, s: HomeState): List<Offer> { fun find(q: String) = Search.rank(all.filter { it.main }, q, { it.name }, { (desk.usage.value?.week?.get(it.pkg) ?: 0L).toDouble() }).take(3)
        val done = { panel = Panel.None }
        return when (c) {
            is Command.Info -> find(c.app).map { a -> Offer("About ${a.name}", "Android's page for the app") { desk.apps.details(a, null) } }; is Command.Uninstall -> find(c.app).filter { !it.system }.map { a -> Offer("Uninstall ${a.name}", "Android asks you first") { desk.apps.uninstall(a) } }
            is Command.Hide -> (if (c.on) find(c.app) else Search.rank(all.filter { it.key in s.hidden }, c.app, { it.name })).map { a -> Offer((if (c.on) "Hide " else "Show ") + a.name, if (c.on) "It stays installed. Its full name still finds it" else "") { store.update { it.hide(a.key, c.on) }; done() } }
            is Command.Dial -> listOf(Offer(when (c.key) { 'd' -> if (c.by > 0) "More geek" else "More minimal"; 'e' -> if (c.by > 0) "Louder" else "Calmer"; else -> if (c.by > 0) "Sharper" else "Softer" }, "Turns the dial") { desk.change { it.copy(look = it.look.dial(c.key, it.look.dial(c.key) + c.by)) }; done() })
            is Command.Shuffle -> listOf(Offer("Shuffle the look", "In your taste, and undo brings this one back") { shuffle(); done() }); is Command.Undo -> listOf(Offer("Undo", "") { store.undo(); done() }); is Command.Share -> listOf(Offer("Share this look", "") { panel = Panel.Style(Page.Share) })
            is Command.Timer -> listOf(Offer("Start a ${Commands.say(c.seconds)} timer", "In your clock app") { if (!desk.apps.start(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, c.seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true))) say("No clock app answered."); done() })
            is Command.Settings -> listOf(Offer("${c.page.replaceFirstChar { it.uppercase() }} settings", "Android's own page") { desk.apps.start(Intent(PAGES[c.page] ?: Settings.ACTION_SETTINGS)) || desk.apps.start(Intent(Settings.ACTION_SETTINGS)); done() }); is Command.Answer -> listOf(Offer(c.text, "Press to copy") { copy(c.text) }); is Command.Freeze -> if (desk.shizuku.value != ShizukuShell.State.READY) listOf(Offer("Turn on power tools", "Freezing needs Shizuku") { panel = Panel.PowerP("") }) else if (c.on) find(c.app).filter { !it.frozen && desk.power.keepOn(it.pkg) == null }.map { a -> Offer("Freeze ${a.name}", "It can't run until you open it") { done(); freeze(a) } } else Search.rank(all.filter { it.frozen }, c.app, { it.name }).take(3).map { a -> Offer("Unfreeze ${a.name}", "") { done(); thaw(a, false) } }
            is Command.ClearCache -> if (desk.shizuku.value != ShizukuShell.State.READY) listOf(Offer("Turn on power tools", "Clearing a cache needs Shizuku") { panel = Panel.PowerP("") }) else if (!desk.power.oneCache) emptyList() else find(c.app).map { a -> Offer("Clear ${a.name}'s cache", "Nothing you saved is lost") { done(); clear(a) } }
            is Command.SceneNamed -> if (c.name.isEmpty()) listOf(Offer("Scenes", "Homes that switch by themselves") { panel = Panel.SceneP("") }) else if (c.name in setOf("off", "none")) listOf(Offer("Turn the scene off", "Back to your everyday home") { desk.wear(null); done() }) else Search.rank(store.state.value.scenes, c.name, { it.name }).take(3).map { x -> Offer("Turn on ${x.name}", "Until its time is over, or you turn it off") { desk.wear(x.id); done() } }
            is Command.LoadCode -> listOf(Offer("Load this look", Engine.derive(c.look).name) { panel = Panel.Load(c.look) })
            is Command.Torch -> listOf(Offer(if (torch) "Turn the torch off" else "Turn the torch on", "") { flash(); done() }); is Command.Lock -> listOf(Offer("Lock the phone", "") { done(); if (!Hands.lock()) allow("lock") }); else -> emptyList() } }
    private var torch = false; private fun flash() { runCatching { val m = service(android.hardware.camera2.CameraManager::class.java); val id = m.cameraIdList.first { m.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }; m.setTorchMode(id, !torch); torch = !torch }.onFailure { say("The torch isn't available right now.") } }
    private fun web(q: String) { if (!desk.apps.start(Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", q))) desk.apps.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(q)))) }
    private fun menu(key: String, onHome: Boolean, s: HomeState): Triple<String, String, List<MenuItem>> { val out = ArrayList<MenuItem>(); val done = { panel = Panel.None }; val place = MenuItem(if (key in s.home) "Take off home" else "Put on home", glyph = if (key in s.home) Glyphs.CLOSE else Glyphs.PLUS) { desk.change { if (key in it.home) it.copy(home = it.home - key) else it.copy(home = listOf(key) + it.home) }; if (!onHome) say(if (key in s.home) "Taken off home." else "Put first on home."); done() }; val style = MenuItem("Style this icon", glyph = Glyphs.STYLE) { panel = Panel.Style(Page.Piece(key)) }
        val f = s.folders[key]; if (f != null) return Triple(f.name, "${f.apps.size} apps", listOf(MenuItem("Open", glyph = Glyphs.NEXT) { panel = Panel.InFolder(key) }, style, MenuItem("Undo the folder", glyph = Glyphs.CLOSE) { desk.change { h -> h.copy(home = h.home.flatMap { if (it == key) f.apps else listOf(it) }.distinct(), folders = h.folders - key) }; done() }))
        val a = desk.app(key) ?: return Triple("This app is gone", "", emptyList()); val u = desk.usage.value; val t = u?.today?.get(a.pkg); val l = u?.idle(a); val g = desk.growth.value?.let { (n, m) -> m[a.pkg]?.takeIf { it > 1024 }?.let { "Grew ${Phone.size(it * 1024)} in $n ${if (n == 1) "day" else "days"}." } }
        val facts = if (!a.main || u == null) "" else listOfNotNull(if (t != null && t >= 60_000) "${Phone.span(t)} today." else if (l == null || (!l.second && l.first < 1)) null else if (l.first == 0) "Not used much today." else (if (l.second) "Last opened " else "Not opened in the last ") + "${l.first} ${if (l.first == 1) "day" else "days"}" + (if (l.second) " ago." else "."), g).joinToString(" ")
        desk.apps.shortcuts(a).forEach { c -> out += MenuItem((c.longLabel?.takeIf { it.length < 26 } ?: c.shortLabel ?: "").toString(), icon = runCatching { service(android.content.pm.LauncherApps::class.java).getShortcutIconDrawable(c, 320)?.let { d -> Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, 96, 96); d.draw(android.graphics.Canvas(it)) }.asImageBitmap() } }.getOrNull()) { done(); desk.apps.openShortcut(c, null) } }
        out += place; out += style; out += MenuItem("Set a time limit", glyph = Glyphs.GEAR) { done(); desk.apps.limit(a) }; out += MenuItem(if (key in s.hidden) "Show in all apps" else "Hide", glyph = Glyphs.CLOSE) { store.update { it.hide(key, key !in it.hidden) }; if (key !in s.hidden) say("Hidden. Settings, Hidden apps brings it back."); done() }
        out += powerItems(a); out += MenuItem("App info", glyph = Glyphs.NEXT) { done(); desk.apps.details(a, null) }; if (!a.system) out += MenuItem("Uninstall", glyph = Glyphs.TRASH) { done(); desk.apps.uninstall(a) }; return Triple(a.name, facts, out) }

    // ---- the panels ----
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Composable private fun Root() {
        val all by store.state.collectAsStateWithLifecycle(); val worn by desk.worn.collectAsStateWithLifecycle(); val s = remember(all, worn) { all.seen(worn) }; val focus by desk.focus.collectAsStateWithLifecycle(); val apps by desk.apps.all.collectAsStateWithLifecycle(); val steps by store.steps.collectAsStateWithLifecycle(); val art by desk.artVersion.collectAsStateWithLifecycle(); val usage by desk.usage.collectAsStateWithLifecycle(); val alerts by Alerts.live.collectAsStateWithLifecycle(); val picks by desk.picks.collectAsStateWithLifecycle(); val shizuku by desk.shizuku.collectAsStateWithLifecycle(); val changes by desk.power.changes.collectAsStateWithLifecycle(); val follow by desk.power.follow.collectAsStateWithLifecycle()
        val look = s.look; val q = remember(look) { Engine.derive(look) }; val skin = remember(look) { Skin(q) }; val face = remember { faceOf(desk.type.face("Hanken Grotesk", 500)) }; val p = panel; val styling = p is Panel.Style || p is Panel.Deck
        LaunchedEffect(styling, trayHeight) { stage(styling && trayHeight > 0) }; LaunchedEffect(skin) { frame.setBackgroundColor(if (q.wall == 11) 0 else skin.page or (0xff shl 24)) }; LaunchedEffect(p) { home.editing = p is Panel.Style && (p.page is Page.Edit || p.page is Page.Piece); home.picked = ((p as? Panel.Style)?.page as? Page.Piece)?.id; home.importantForAccessibility = if (p is Panel.None || p is Panel.Style || p is Panel.Deck) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO; home.live = p is Panel.None || p is Panel.Style || p is Panel.Hold; if (p !is Panel.Style) desk.focus.value = null else if (desk.focus.value == null) desk.focus.value = desk.worn.value ?: "" }
        LaunchedEffect((p as? Panel.Deck)?.at, apps != null) { (p as? Panel.Deck)?.let { d -> store.update { it.copy(look = ReadyLooks.DECK[d.at]) } } }
        val icon: @Composable (String) -> State<ImageBitmap?> = { key -> produceState<ImageBitmap?>(null, key, look, art) { val a = desk.app(key); if (a != null) value = minis.icon(a, q, s.own[key], apps?.indexOf(a) ?: 0)?.asImageBitmap() } }
        CompositionLocalProvider(LocalSkin provides skin, LocalFace provides face) { Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            AnimatedVisibility(p is Panel.None && s.prefs.navButtons, Modifier.align(Alignment.BottomCenter), fadeIn(tween(200)), fadeOut(tween(120))) { Row(Modifier.navigationBarsPadding().padding(bottom = 8.dp), Arrangement.spacedBy(10.dp)) { Pill("Apps", { panel = Panel.All("", false) }, glyph = Glyphs.UP); Pill("Style", { panel = Panel.Style(Page.Dials) }, glyph = Glyphs.STYLE, on = true) } }
            Slide(p as? Panel.Style, Modifier.align(Alignment.BottomCenter)) { st -> val qr by produceState<ImageBitmap?>(null, s.look, st.page is Page.Share) { if (st.page is Page.Share) value = minis.qr(s.look, 360)?.asImageBitmap() }
                Box(Modifier.onSizeChanged { trayHeight = it.height }) { Tray(st.page, TrayData(s, q, steps.first, steps.second, { k -> s.folders[k]?.name ?: s.own[k]?.label ?: desk.app(k)?.name ?: "This app" }, picks, picksMissing(), { k -> produceState<ImageBitmap?>(null, k, art, s.home) { value = minis.look(k, art)?.asImageBitmap() } }, { n, w -> faceOf(desk.type.face(n, w)) }, qr, all.scenes.find { it.id == worn }?.name),
                    TrayActions({ t, f -> desk.change(t, f) }, store::undo, store::redo, ::shuffle, { store.update { h -> val k = desk.look(); if (h.saved.any { ShareCode.encode(it) == ShareCode.encode(k) }) h else h.copy(saved = (listOf(k) + h.saved).take(60), taste = h.taste.learn(k, true)) }; say("Saved to your looks.") }, { panel = Panel.Style(it) }, { panel = Panel.None }, ::copy, ::send, { getCode.launch("image/*") }, { getPhoto.launch("image/*") }, ::wallpaper, { place, what -> desk.choose(place, what) }, { w -> need(w)?.takeIf { it in missing() }?.let { allow(it) } }, { k -> store.update { h -> h.copy(saved = h.saved.filter { ShareCode.encode(it) != ShareCode.encode(k) }) } }, { panel = Panel.SceneP("") }, { desk.focus.value = "" })) } }
            Slide(p as? Panel.Deck, Modifier.align(Alignment.BottomCenter)) { d -> val next = { keep: Boolean? -> if (keep != null) store.update { it.copy(taste = it.taste.learn(ReadyLooks.DECK[d.at], keep)) }; if (keep != null && d.at + 1 < ReadyLooks.DECK.size) panel = Panel.Deck(d.at + 1) else { store.update { it.copy(look = if (it.taste.n > 0) it.taste.shuffle(null, Random.Default) else HomeState.START) }; panel = Panel.Setup } }; Box(Modifier.onSizeChanged { trayHeight = it.height }) { DeckPanel(d.at, ReadyLooks.DECK.size, { next(true) }, { next(false) }, { next(null) }) } }
            Slide(p as? Panel.All) { l -> val list = remember(apps, s.hidden, s.own, alerts, usage) { apps?.map { entry(it, s) } }; Drawer(list, l.query, l.keyboard, icon, DrawerActions({ k -> open(k) }, { k -> panel = Panel.Hold(k, false) }, { panel = Panel.None }, { c, _ -> offers(c, apps ?: emptyList(), s) }, { c -> listFor(c, apps ?: emptyList(), s) }, ::web) { panel = Panel.Setting("") }) }
            Slide(p as? Panel.Hold) { h -> val m = remember(h, s) { menu(h.key, h.home, s) }; HoldMenu(m.first, m.second, m.third) { panel = Panel.None } }
            Slide(p as? Panel.InFolder) { h -> val f = s.folders[h.key]; if (f == null) LaunchedEffect(Unit) { panel = Panel.None } else FolderPanel(f.name, f.apps.mapNotNull { desk.app(it)?.let { a -> entry(a, s) } }, icon, { n -> store.update { it.copy(folders = it.folders + (h.key to f.copy(name = n))) } }, { k -> panel = Panel.None; open(k) }, { k -> desk.change { x -> x.copy(folders = x.folders + (h.key to f.copy(apps = f.apps - k)), home = x.home + k).without { false } } }) { panel = Panel.None } }
            Slide(p as? Panel.Board) { BoardPage(s.board, widgets, { panel = Panel.Picker }, { f -> store.update { it.copy(board = f(it.board)) } }) { panel = Panel.None } }
            Slide(p as? Panel.Picker) { val all by produceState<List<Host.Choice>?>(null) { value = withContext(Dispatchers.IO) { widgets.choices() } }; WidgetPicker(all, ::addWidget) { panel = Panel.Board } }
            Slide(p as? Panel.Setting) { x -> val a = SettingsActions({ f -> store.update { it.copy(prefs = f(it.prefs)) } }, ::allow, { panel = if (it == "power") Panel.PowerP("") else Panel.Setting(it) }, { desk.apps.chooseHome() }, { save.launch("facet-backup.json") }, { load.launch(arrayOf("*/*")) }) { panel = Panel.None }; val packs by produceState<List<Pair<String, String>>?>(null, x.page) { if (x.page.isEmpty() || x.page == "packs") value = withContext(Dispatchers.IO) { IconPack.installed(this@MainActivity) } }; val up = { panel = Panel.Setting("") }
                when (x.page) { "gestures" -> GesturesPage(s.prefs, a, up); "over" -> OverPage(s.prefs, access.value.any { it.id == "lock" && it.on }, remember { Over.hole(this@MainActivity) != null }, { allow("lock") }, a.prefs, up); "packs" -> PacksPage(packs, s.prefs.iconPack, { k -> store.update { it.copy(prefs = it.prefs.copy(iconPack = k)) } }, up); "hidden" -> HiddenPage(apps?.filter { it.key in s.hidden }?.map { entry(it, s) } ?: emptyList(), icon, { k -> store.update { it.copy(hidden = it.hidden - k) } }, up); else -> SettingsPage(s.copy(prefs = s.prefs.copy(clock24 = s.prefs.clock24 ?: android.text.format.DateFormat.is24HourFormat(this@MainActivity))), isHome, access.value, packs?.find { it.first == s.prefs.iconPack }?.second, BuildConfig.VERSION_NAME, a) } }
            Slide(p as? Panel.SceneP) { x -> val c = all.scenes.find { it.id == x.page.substringAfter(':', "") }; fun put(t: String?, n: Scene) = store.change(t?.let { "scene$it${n.id}" }) { h -> h.copy(scenes = h.scenes.map { if (it.id == n.id) n else it }) }
                if (c != null && x.page.startsWith("app:")) SceneApp(apps?.filter { it.main }?.map { entry(it, s) } ?: emptyList(), icon, c.afterApp, { k -> put(null, c.copy(afterApp = k)); panel = Panel.SceneP("scene:" + c.id) }) { panel = Panel.SceneP("scene:" + c.id) }
                else ScenesPage(x.page, SceneData(all.scenes, all.look, all.home, worn, all.prefs.clock24 ?: android.text.format.DateFormat.is24HourFormat(this@MainActivity), usage != null, finding != null, { k -> apps?.find { it.pkg == k }?.name }) { k -> produceState<ImageBitmap?>(null, k, art, s.home) { value = minis.look(k, art)?.asImageBitmap() } },
                    SceneActions({ panel = Panel.SceneP(it) }, { n -> val id = Scenes.newId(store.state.value.scenes); store.change { it.copy(scenes = it.scenes + n.copy(id = id)) }; panel = Panel.SceneP("scene:$id") }, ::put, { n -> store.change { h -> h.copy(scenes = h.scenes.filter { it.id != n.id }).without { false } }; panel = Panel.SceneP(""); say("Deleted. Undo in Style brings it back.") }, { id -> desk.wear(id); if (id != null) panel = Panel.None }, { n -> desk.focus.value = n.id; panel = Panel.Style(Page.Dials) }, { allow("usage") }, ::placeHere) { panel = Panel.Style(Page.Dials) }) }
            LaunchedEffect(q.accent, q.e, follow, p is Panel.None, shizuku) { if (follow && p is Panel.None && shizuku == ShizukuShell.State.READY) { delay(2500); desk.power.colours(q) } }
            Slide(p as? Panel.PowerP) { x -> PowerPage(x.page, desk.power, shizuku, busy, remember(apps, changes) { apps?.filter { it.frozen }?.map { entry(it, s) } ?: emptyList() }, icon, PowerActions({ panel = Panel.PowerP(it) }, { if (!desk.apps.start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ShizukuShell.PKG}")))) desk.apps.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }, { packageManager.getLaunchIntentForPackage(ShizukuShell.PKG)?.let { desk.apps.start(it) } }, { ShizukuShell.ask() }, { n, f -> tool(n, null, {}, f) },
                { tool("Putting everything back", "Everything is back as it was.", { desk.apps.load(null) }) { desk.power.undoAll().let { if (it == 0) null else "$it couldn't be put back. Try again with Shizuku running." } } }, { on -> tool("Changing colours") { desk.power.follow(on, q) } }, { k -> desk.app(k)?.let { thaw(it, false) } }) { panel = Panel.Setting("") }) }
            Slide(p as? Panel.Permit) { w -> access.value.find { it.id == w.id }?.let { x -> PermitPage(x, Build.VERSION.SDK_INT >= 33 && !fromStore, getString(if (w.id == "alerts") R.string.alerts_name else if (w.id == "lock") R.string.hands_name else R.string.app_name), { grant(w.id) }, { mine() }) { panel = w.from } } }
            Slide(p as? Panel.Setup) { val done = { store.update { it.copy(setupDone = true) }; panel = Panel.Style(Page.Dials) }; SetupPage(access.value, isHome, ::allow, { store.update { it.copy(setupDone = true) }; desk.apps.chooseHome() }, done) }
            Slide(p as? Panel.Load) { l -> Ask("Load this look?", "${Engine.derive(l.look).name}. Your apps stay as they are, and undo brings your look back.", "Load it", "Not now", { desk.change { it.copy(look = l.look) }; panel = Panel.None }) { panel = Panel.None } }
        }
            BackHandler(true) { panel = when (p) { is Panel.Style -> if (p.page is Page.Piece) Panel.Style(Page.Edit) else if (p.page !is Page.Dials) Panel.Style(Page.Dials) else Panel.None; is Panel.Setting -> if (p.page.isEmpty()) Panel.None else Panel.Setting(""); is Panel.Picker -> Panel.Board; is Panel.SceneP -> if (p.page.isEmpty()) Panel.Style(Page.Dials) else if (p.page.startsWith("app:")) Panel.SceneP("scene:" + p.page.substring(4)) else Panel.SceneP(""); is Panel.PowerP -> if (p.page.isEmpty()) Panel.Setting("") else Panel.PowerP(""); is Panel.Permit -> p.from; is Panel.Deck, is Panel.Setup -> p; else -> Panel.None } }
        }
    }
    private fun picksMissing() = Widgets_missing().toSet(); private fun Widgets_missing() = com.uruj.launcher.draw.Widgets.CHOICES.filter { need(it) in missing() }
    /** Slides a panel in and out, and keeps drawing the last one while it leaves. */
    @Composable private fun <T : Panel> Slide(p: T?, m: Modifier = Modifier, content: @Composable (T) -> Unit) { var last by remember { mutableStateOf(p) }; if (p != null) last = p; AnimatedVisibility(p != null, m, slideInVertically(tween(280)) { it / 3 } + fadeIn(tween(200)), slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(160))) { last?.let { content(it) } } }

    companion object { private const val CONFIGURE = 77
        private val PAGES = mapOf("wifi" to Settings.ACTION_WIFI_SETTINGS, "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "display" to Settings.ACTION_DISPLAY_SETTINGS, "sound" to Settings.ACTION_SOUND_SETTINGS, "battery" to Intent.ACTION_POWER_USAGE_SUMMARY, "location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS, "storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "developer" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "accessibility" to Settings.ACTION_ACCESSIBILITY_SETTINGS, "apps" to Settings.ACTION_APPLICATION_SETTINGS, "nfc" to Settings.ACTION_NFC_SETTINGS, "data" to "android.settings.DATA_USAGE_SETTINGS", "language" to Settings.ACTION_LOCALE_SETTINGS, "date" to Settings.ACTION_DATE_SETTINGS, "security" to Settings.ACTION_SECURITY_SETTINGS) }
}
