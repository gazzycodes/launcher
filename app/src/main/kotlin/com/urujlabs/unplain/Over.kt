package com.urujlabs.unplain

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.*
import android.view.WindowManager.LayoutParams as LP
import android.view.animation.DecelerateInterpolator
import androidx.compose.ui.graphics.asAndroidPath
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.HomeState
import com.urujlabs.unplain.core.Piece
import com.urujlabs.unplain.core.Prefs
import com.urujlabs.unplain.data.Calls
import com.urujlabs.unplain.draw.Reading
import com.urujlabs.unplain.draw.Lights
import com.urujlabs.unplain.draw.Ring
import com.urujlabs.unplain.data.Alerts
import com.urujlabs.unplain.ui.Glyphs
import com.urujlabs.unplain.ui.Skin
import com.urujlabs.unplain.ui.follow
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

/**
 * What the launcher draws over other apps: a panel at the edge and a ring around the front camera.
 * Both are still pictures that change only when something happens, and everything stops while the screen is off.
 */
class Over(private val s: Context, private val hands: Hands?) {
    private val desk = (s.applicationContext as LauncherApp).desk; private val scope = MainScope(); private val wm = s.service(WindowManager::class.java); private val d = s.resources.displayMetrics.density
    private var strip: View? = null; private var panel: EdgePanel? = null; private var ring: RingView? = null; private var island: Island? = null; private var top: View? = null; private var spot: Corner? = null; private var shade: ShadeWindow? = null; private var on = true; private var listening = false; private var charge = 1f; private val lights = EdgeLights(s, wm, { w, h, f -> window(w, h, f) }, hands == null) { desk.derived() to desk.store.state.value.prefs }; private val minis by lazy { Minis(desk) }
    private val screen = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { when (i?.action) { Intent.ACTION_SCREEN_OFF -> { on = false; lights.gone(); fold(); shut(); shade?.gone(); fit() }; Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> { on = true; fit() } } } }
    /** Going home or to the recent apps closes what is open here, just as it does for Android's own. */
    private val leaving = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { if (i?.getStringExtra("reason") in setOf("homekey", "recentapps")) tidy() } }
    private val calls = Calls(s) { ring?.call(it); fit(); if (it == Calls.RINGS) { val p = desk.store.state.value.prefs; if (p.lights && p.lightCalls && on) lights.ring() } else lights.quiet() }
    private val power = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { when (i?.action) { Intent.ACTION_BATTERY_CHANGED -> { charge = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1).toFloat(); ring?.level(charge) }; Intent.ACTION_POWER_CONNECTED -> { ring?.sweep(); val p = desk.store.state.value.prefs; if (p.lights && p.lightPower && free()) lights.once(Lights.POWER, null, charge) } } } }

    fun start() {
        on = s.service(PowerManager::class.java).isInteractive; s.registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) }); @Suppress("DEPRECATION") IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).let { if (Build.VERSION.SDK_INT >= 33) s.registerReceiver(leaving, it, Context.RECEIVER_NOT_EXPORTED) else s.registerReceiver(leaving, it) }
        scope.launch { combine(desk.store.state, desk.worn) { h, w -> listOf(h.prefs.edge, h.prefs.edgeLeft, h.prefs.edgeAt, h.prefs.edgeLine, h.prefs.ring, h.prefs.ringSize, h.prefs.ringDown, h.prefs.ringKind, h.prefs.ringTint, h.prefs.ringBattery, h.prefs.ringRests, h.prefs.ringColor, h.prefs.ringWide, h.prefs.ringMove, h.prefs.ringCalls, h.prefs.spot, h.prefs.lights, h.prefs.lightNotes, h.prefs.lightCalls, h.prefs.lightPower, h.prefs.shade, h.pieces, h.seen(w).look) }.distinctUntilChanged().collect { fit() } }
        scope.launch { Alerts.arrived.collect { c -> val p = desk.store.state.value.prefs; if (!p.lights || !p.lightNotes) return@collect; val app = c.takeIf { it != 0 }; if (free()) lights.once(Lights.NOTE, app) else if (!on && p.lightLocked && calls.now == Calls.NONE) DarkLights.show(s, app) } }
        scope.launch { var last = Alerts.live.value; Alerts.live.collect { n -> if (Alerts.fresh && n.any { (p, c) -> c > (last[p] ?: 0) }) ring?.glow(); last = n } }
    }
    fun stop() { scope.cancel(); lights.gone(); calls.watch(false); runCatching { s.unregisterReceiver(screen) }; runCatching { s.unregisterReceiver(leaving) }; listen(false); player?.stop(); shade?.gone(); drop(top); top = null; drop(spot); spot = null; drop(strip); drop(panel); drop(ring); drop(island); strip = null; island = null; panel = null; ring = null }
    /** The phone was turned. The ring only makes sense upright. */
    fun turned() { lights.gone(); if (calls.now == Calls.RINGS && on && desk.store.state.value.prefs.let { it.lights && it.lightCalls }) lights.ring(); fold(); shut(); shade?.gone(); drop(top); top = null; drop(spot); spot = null; fit() }
    private fun drop(v: View?) { v?.let { runCatching { wm.removeViewImmediate(it) } } }
    private fun listen(want: Boolean) { if (want == listening) return; listening = want; if (want) s.registerReceiver(power, IntentFilter().apply { addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_POWER_CONNECTED) }) else runCatching { s.unregisterReceiver(power) } }
    private fun window(w: Int, h: Int, flags: Int) = LP(w, h, if (hands != null) LP.TYPE_ACCESSIBILITY_OVERLAY else LP.TYPE_APPLICATION_OVERLAY, flags or LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply { if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0 }

    private fun fit() {
        val p = desk.store.state.value.prefs; val upright = s.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT; val skin = Skin(desk.derived())
        // the top left corner, never over the lock screen: notifications are private
        // nor during a call: Android puts the way back to the call there
        Alerts.rings = p.lights && p.lightNotes; if (!p.lights) lights.gone(); calls.watch(on && (p.shade || p.ring || (p.lights && p.lightCalls))); if (!on || !p.shade || hands == null || calls.now == Calls.CALL || s.service(android.app.KeyguardManager::class.java).isKeyguardLocked) { drop(top); top = null } else if (top == null) { val h = bar()
            top = Corner(s).also { v -> v.moved = ::reach; v.taken = { if (hands != null && !s.service(android.app.KeyguardManager::class.java).isKeyguardLocked) (shade ?: unroll())?.let { took(it, hands) } }; v.double = { if ((desk.store.state.value.prefs.gestures["double"] ?: Prefs.DEFAULT_GESTURES["double"]) == "lock") Above.lock(s) }; val lp = window((size().x * .42f).toInt(), h, 0).apply { gravity = Gravity.TOP or Gravity.LEFT; title = "Shade corner" }; v.full = { f -> val want = if (f) lp.flags or LP.FLAG_NOT_TOUCHABLE else lp.flags and LP.FLAG_NOT_TOUCHABLE.inv(); if (want != lp.flags) { lp.flags = want; v.post { runCatching { wm.updateViewLayout(v, lp) } } } }; runCatching { wm.addView(v, lp) } } }
        // the edge
        if (!on || !p.edge) { drop(strip); strip = null; fold() } else {
            val h = (150 * d).toInt(); val full = size().y; val lp = window((16 * d).toInt(), h, 0).apply { gravity = Gravity.TOP or (if (p.edgeLeft) Gravity.LEFT else Gravity.RIGHT); y = ((full - h) * p.edgeAt.coerceIn(0, 100) / 100) }
            val v = strip as? EdgeStrip; if (v == null) strip = EdgeStrip(s, ::pull).also { it.look(p.edgeLeft, ink(skin), p.edgeLine, skin.q.roundCaps); runCatching { wm.addView(it, lp) } } else { v.look(p.edgeLeft, ink(skin), p.edgeLine, skin.q.roundCaps); runCatching { wm.updateViewLayout(v, lp) } } }
        // the ring
        val hole = if (on && p.ring && upright) hole(s) else null
        // the status bar lies above a plain overlay and takes every touch there, so a small spot right under the camera takes the ring's taps
        val want = on && hands == null && p.spot && (hole != null || p.shade) && !s.service(android.app.KeyguardManager::class.java).isKeyguardLocked; if (!want) { drop(spot); spot = null } else { val at = spotAt(s, hole); val lp = window(at.width(), at.height(), 0).apply { gravity = Gravity.TOP or Gravity.LEFT; x = at.left; y = at.top; title = "Ring spot" }
            val v = spot; if (v == null) spot = Corner(s).also { c -> c.contentDescription = "Under the camera. Tap for what is playing, what waits and what is next, pull for notifications."; c.tap = { val h = hole(s); if (h != null && desk.store.state.value.prefs.ring) open(h) else shade() }; c.hold = { MainActivity.edit(s, if (desk.store.state.value.prefs.ring) "ring" else "over") }; c.moved = { e, dy, v2 -> if (desk.store.state.value.prefs.shade) reach(e, dy, v2) else if (e.actionMasked == MotionEvent.ACTION_UP && dy > 24 * d) shade() }; runCatching { wm.addView(c, lp) } } else runCatching { wm.updateViewLayout(v, lp) } }
        if (hole == null) { drop(ring); ring = null } else {
            val r = hole.width() / 2f + (3 + p.ringSize * .12f) * d; val side = ((r + 14 * d) * 2).toInt(); val lp = window(side, side, if (hands != null) 0 else LP.FLAG_NOT_TOUCHABLE).apply { gravity = Gravity.TOP or Gravity.LEFT; x = (hole.centerX() - side / 2f).toInt(); y = (hole.centerY() + (p.ringDown - 50) * .12f * d - side / 2f).toInt() }
            val v = ring; if (v == null) ring = RingView(s, { open(hole) }, ::shade, hands != null) { MainActivity.edit(s, "ring") }.also { it.look(desk.derived(), p, r); runCatching { wm.addView(it, lp) } } else { v.look(desk.derived(), p, r); runCatching { wm.updateViewLayout(v, lp) } }; ring?.call(calls.now) }; listen(ring != null || (on && p.lights && p.lightPower))
    }
    /** Whether lights over the screen would be seen now. Over the lock screen only the accessibility extras can draw, and only when someone asked for lights there. */
    private fun free() = on && (!s.service(android.app.KeyguardManager::class.java).isKeyguardLocked || (hands != null && desk.store.state.value.prefs.lightLocked))
    /** Shows on the real screen what each of them looks like. */
    fun lights(act: Int) { if (act == Lights.RINGS) { lights.ring(); scope.launch { delay(6000); if (calls.now != Calls.RINGS) lights.quiet() } } else { lights.gone(); lights.once(act, null, charge) } }
    val lit get() = lights.on
    private fun ink(k: Skin) = (if (Engine.lum(desk.derived().accent) > .12) desk.derived().accent else 0xffffff) or (0xff shl 24)
    private fun size() = Point().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(it) }

    /** A finger on the top left corner: it pulls the shade down with it. */
    private fun reach(e: MotionEvent, dy: Float, v: Float) { if (e.actionMasked == MotionEvent.ACTION_MOVE) (shade ?: unroll())?.follow(dy) else shade?.let { if (e.actionMasked == MotionEvent.ACTION_UP) it.letGo(v) else if (hands == null) it.letGo(0f) else took(it, hands) } }
    private fun unroll(): ShadeWindow? { val w = ShadeWindow(s, desk) { shade = null; if (theirs) { theirs = false; hands?.let(::sendBack) } }; shade = w
        return runCatching { wm.addView(w.view, window(LP.MATCH_PARENT, LP.MATCH_PARENT, 0).also { blur(it, wm, Piece.SHADE) }.apply { flags = flags and LP.FLAG_NOT_FOCUSABLE.inv(); softInputMode = LP.SOFT_INPUT_ADJUST_RESIZE }); w }.getOrElse { shade = null; null } }
    /** Android hands a quick swipe from the very top to its own shade halfway. Ours lies above that one, so it comes down by itself and the other is sent back. */
    private fun took(w: ShadeWindow, h: Hands) { w.fall(); theirs = true; scope.launch { repeat(10) { delay(450); if (!theirs) return@launch; sendBack(h) } } }
    private var theirs = false
    /** Closes Android's shade behind ours. As long as the finger is still down it would only come back, so this is tried again until ours is gone. */
    private fun sendBack(h: Hands) { if (android.os.SystemClock.elapsedRealtime() - asked < 2500) return; if (Build.VERSION.SDK_INT >= 31) h.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE) else runCatching { val b = s.getSystemService("statusbar")!!; Class.forName("android.app.StatusBarManager").getMethod("collapsePanels").invoke(b) } }
    private fun shade() { if (desk.store.state.value.prefs.shade) drop() else Hands.shade(s, false) }
    private fun bar(): Int { val id = s.resources.getIdentifier("status_bar_height", "dimen", "android"); return if (id > 0) s.resources.getDimensionPixelSize(id) else (28 * d).toInt() }
    /** Lets the launcher's own shade down by itself. */
    fun drop() { val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 0f, 0f, 0); reach(e, 1f, 0f); e.recycle(); shade?.fall() }
    private fun open(hole: RectF) { if (island != null) return shut(); val v = Island(s, skin(Piece.CARD), hole, face(), ::shut, ::shade, { MainActivity.edit(s, "wear card") }) { it.open(desk) }; island = v; runCatching { wm.addView(v, window(LP.MATCH_PARENT, LP.MATCH_PARENT, 0).also { blur(it, wm, Piece.CARD) }) }.onFailure { island = null; return }
        val live = Player(s) { if (island === v) v.update(it) }; player = live
        // a new notification shows at once, everything else is looked at every few seconds, and only while the card is open
        scope.launch { v.show(Playing.now(s), inside()); live.start(); while (island === v) { withTimeoutOrNull(2500) { Alerts.live.drop(1).first(); delay(150) }; if (island === v) v.fill(inside()) } } }
    /** What the card says besides the player: who waits, and the readings that matter now. Over the lock screen it names neither apps nor events. */
    private suspend fun inside(): Island.Inside { val private = s.service(android.app.KeyguardManager::class.java).isKeyguardLocked; val all = withContext(Dispatchers.IO) { if (private) emptyList() else Alerts.waiting(desk.store.state.value.prefs.ringWords) }; val st = desk.seen; val q = desk.derived(); val apps = desk.apps.all.value ?: emptyList(); val show = if (all.size == 4) 4 else 3
        val lines = all.take(show).map { w -> val a = apps.firstOrNull { it.pkg == w.pkg && it.user == w.user }; val name = a?.let { st.own[it.key]?.label ?: it.name } ?: runCatching { s.packageManager.run { getApplicationLabel(getApplicationInfo(w.pkg, 0)).toString() } }.getOrDefault(w.pkg.substringAfterLast('.')); val words = listOf(w.title, w.text).filter { it.isNotEmpty() }
            Island.Line(w.key, words.firstOrNull() ?: name, words.getOrNull(1) ?: (if (words.isEmpty()) "" else name), w.n, a?.let { minis.icon(it, q, st.own[it.key], apps.indexOf(it)) } ?: runCatching { s.packageManager.getApplicationIcon(w.pkg).let { i -> Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { b -> i.setBounds(0, 0, 96, 96); i.draw(Canvas(b)) } } }.getOrNull()) { if (desk.follow(w.open, w.pkg, w.user) && !w.stays) Alerts.dismiss(w.key) } }
        val talk = calls.now == Calls.CALL; val f = withContext(Dispatchers.IO) { Island.pick(desk.phone.quick().let { if (private) it - "event" else it }, if (talk) 2 else 3) }.map { (k, r) -> Island.Fact(k, r) { desk.visit(k) } }
        return Island.Inside(lines, all.size - lines.size, (if (talk) listOf(Island.Fact("call", Reading("In a call", ((android.os.SystemClock.elapsedRealtime() - calls.since) / 60_000).let { if (it < 1) "Just started" else "$it min" })) { desk.visit("call") }) else emptyList()) + f) }
    private var player: Player? = null
    private fun skin(piece: String) = desk.seen.pieces[piece].let { Skin(Engine.dress(desk.derived(), it), piece = it ?: Piece()) }
    /** Blurs what is behind a window, where the phone can. */
    private fun blur(lp: LP, wm: WindowManager, piece: String) { val b = desk.seen.pieces[piece]?.blur ?: 0; if (b > 0 && Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled) { lp.flags = lp.flags or LP.FLAG_BLUR_BEHIND; lp.blurBehindRadius = (b * .5f * d).toInt() } }
    private fun face() = Engine.FONTS[desk.derived().font].let { desk.type.face(it.text, maxOf(it.textWeight, 500)) }
    /** Shows on the real ring what a call looks like, for a few seconds. */
    fun demo() { val r = ring ?: return; if (calls.now != Calls.NONE) return; scope.launch { r.call(Calls.RINGS); delay(3200); r.call(Calls.CALL); delay(5200); r.call(calls.now) } }
    private fun shut() { player?.stop(); player = null; val v = island ?: return; island = null; v.leave { drop(v) } }

    // ---- the edge panel: pull it out and tap what you want. For those who like it quicker: slide to it and let go ----
    private fun pull(e: MotionEvent) { val p = panel; when (e.actionMasked) { MotionEvent.ACTION_DOWN -> unfold(e.rawY); MotionEvent.ACTION_MOVE -> p?.drag(e.rawX, e.rawY); MotionEvent.ACTION_UP -> p?.let { it.drag(e.rawX, e.rawY); if (!it.letGo()) fold() }; MotionEvent.ACTION_CANCEL -> fold() } }
    private fun unfold(at: Float) { fold(); val p = desk.store.state.value.prefs; val q = desk.derived(); val v = EdgePanel(s, skin(Piece.EDGE), p.edgeLeft, at, face(), { MainActivity.edit(s, "wear edge") }, slide = p.edgeSlide) { fold() }; panel = v; runCatching { wm.addView(v, window(LP.MATCH_PARENT, LP.MATCH_PARENT, 0).also { blur(it, wm, Piece.EDGE) }) }.onFailure { panel = null; return }
        val st = desk.seen; val all = p.edge(st.home, hands != null).mapNotNull { k -> if (k.startsWith(EdgeTools.TOOL)) EdgeTools.ALL.firstOrNull { it.key == k && Build.VERSION.SDK_INT >= it.from }?.let { t -> null to EdgeItem(t.name, t.glyph) { tool(t.key) } } else desk.app(k)?.takeIf { !it.frozen }?.let { a -> a to EdgeItem(st.own[k]?.label ?: a.name, null) { desk.apps.open(a, null) } } }
        v.items(all.map { it.second }); scope.launch { all.forEachIndexed { i, (a, _) -> if (a != null) v.icon(i, minis.icon(a, q, st.own[a.key], desk.apps.all.value?.indexOf(a) ?: 0)) } }
    }
    private fun tool(key: String) { fun go(a: Int) { if (!Above.act(a)) MainActivity.edit(s, "extras") }
        when (key.removePrefix(EdgeTools.TOOL)) { "shot" -> scope.launch { delay(350); if (Build.VERSION.SDK_INT >= 28) go(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) }; "quick" -> Hands.shade(s, true); "lock" -> if (!Above.lock(s)) MainActivity.edit(s, "extras"); "notes" -> Hands.shade(s, false); "shade" -> scope.launch { delay(260); drop() }; "recents" -> go(AccessibilityService.GLOBAL_ACTION_RECENTS); "power" -> go(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG); "home" -> Above.home(s); "split" -> go(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN); "pay" -> { Hands.off(); android.widget.Toast.makeText(s.applicationContext, "The accessibility extras are off.", android.widget.Toast.LENGTH_SHORT).show() }
            "torch" -> desk.quickly.flip(); "sound" -> s.service(android.media.AudioManager::class.java).adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_SAME, android.media.AudioManager.FLAG_SHOW_UI) } }
    fun tidy() { fold(); shut(); shade?.shut() }
    fun open() = listOfNotNull(panel?.let { "edge panel" }, island?.let { "ring card" }, shade?.let { if (it.whole) "shade" else "half a shade" })
    private fun fold() { val v = panel ?: return; panel = null; v.leave { drop(v) } }

    companion object {
        /** When someone last asked for Android's own shade, so that it isn't closed on them. */
        @Volatile var asked = 0L
        /** The spot under the camera that stands in for the ring, in screen pixels. Android takes every quick swipe that starts within 12 dp of the camera for its own shade, so the spot begins right after that. */
        fun spotAt(c: Context, hole: RectF?): Rect { val d = c.resources.displayMetrics.density; val id = c.resources.getIdentifier("status_bar_height", "dimen", "android"); val cut = if (Build.VERSION.SDK_INT >= 29) c.service(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout else null; val bar = maxOf(if (id > 0) c.resources.getDimensionPixelSize(id) else (28 * d).toInt(), cut?.safeInsetTop ?: 0, cut?.boundingRectTop?.takeIf { !it.isEmpty }?.let { it.height() + (13 * d).toInt() } ?: 0); val x = (hole?.centerX() ?: (c.resources.displayMetrics.widthPixels / 2f)).toInt(); val w = (38 * d).toInt(); return Rect(x - w, bar, x + w, bar + (20 * d).toInt()) }
        /** Where the front camera sits in the screen, or null when there is no hole, or a wide notch that a ring can't go round. */
        fun hole(c: Context): RectF? { if (Build.VERSION.SDK_INT < 29) return null; val cut = c.service(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout ?: return null; val m = c.resources.displayMetrics
            if (Build.VERSION.SDK_INT >= 31) cut.cutoutPath?.let { p -> val r = RectF().also { @Suppress("DEPRECATION") p.computeBounds(it, true) }; if (r.width() > 0 && r.top < 200 * m.density && abs(r.width() - r.height()) < r.width() * .35f && r.width() < 60 * m.density) return r }
            val t = cut.boundingRectTop; if (t.isEmpty || t.width() > 60 * m.density) return null; val w = min(t.width(), t.height()).toFloat(); return RectF(t.exactCenterX() - w / 2, t.bottom - w, t.exactCenterX() + w / 2, t.bottom.toFloat()) }
    }
}

/** What the edge panel can hold besides apps. */
object EdgeTools { const val TOOL = "tool:"; class Tool(val key: String, val name: String, val glyph: String, val from: Int = 26)
    /** These work only with the accessibility extras. */
    val NEEDS = setOf("tool:shot", "tool:recents", "tool:split", "tool:power")
    val ALL = listOf(Tool("tool:shot", "Screenshot", Glyphs.SHOT, 28), Tool("tool:quick", "Quick settings", Glyphs.STYLE), Tool("tool:lock", "Lock", Glyphs.LOCK, 28), Tool("tool:notes", "Notifications", Glyphs.BELL), Tool("tool:torch", "Torch", Glyphs.TORCH), Tool("tool:sound", "Volume", Glyphs.SOUND), Tool("tool:recents", "Recent apps", Glyphs.LAYERS), Tool("tool:home", "Home", Glyphs.HOME), Tool("tool:split", "Split the screen", Glyphs.BAR), Tool("tool:power", "Power menu", Glyphs.POWER), Tool("tool:shade", "Your own shade", Glyphs.DOWN), Tool("tool:pay", "Extras off, to pay", Glyphs.CHECK)).filter { Build.VERSION.SDK_INT >= it.from } }

/** A thin line at the edge, to be pulled inwards. */
private class EdgeStrip(c: Context, val pull: (MotionEvent) -> Unit) : View(c) {
    private var down = false
    /** Taken away under the finger, as when the phone turns. The panel it had pulled out goes too. */
    override fun onDetachedFromWindow() { if (down) { down = false; val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0f, 0f, 0); pull(e); e.recycle() }; super.onDetachedFromWindow() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var left = false; private var round = true; init { contentDescription = "Edge panel. Pull inwards to open." }
    fun look(l: Boolean, ink: Int, show: Int, round: Boolean) { left = l; this.round = round; p.color = ink; p.alpha = show * 255 / 100; invalidate() }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, width, height)) }
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; val x = if (left) 1.5f * d else width - 4.5f * d; val r = if (round) 2 * d else 0f; c.drawRoundRect(x, height * .16f, x + 3 * d, height * .84f, r, r, p) }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { down = e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL; pull(e); return true }
}
class EdgeItem(val name: String, val glyph: String?, val run: () -> Unit)

/** The panel itself: apps and tools in one column, or in more when they don't fit under each other. */
@Suppress("ViewConstructor") class EdgePanel(c: Context, val k: Skin, val left: Boolean, val at: Float, face: Typeface?, val change: () -> Unit = {}, val sample: Boolean = false, /** Whether letting go on an app opens it. Otherwise only a tap does. */ val slide: Boolean = false, val gone: () -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private var list = emptyList<EdgeItem>(); private var pics = arrayOfNulls<Bitmap>(0); private var out = 0f; private var pick = -1; private var from = -1f; private var fromY = 0f; private var chose = false; private var anim: ValueAnimator? = null; private var pulled = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 17 * d * k.size }; private val way = Path()
    private val z = k.scale; private val row = 60 * d * z; private val col = 64 * d * z; private var held = false; private val long = Runnable { held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); gone(); change() }
    /** Stands open, for a picture of it. */
    fun stand() { out = 1f; pulled = true; invalidate() }
    private fun c(x: androidx.compose.ui.graphics.Color) = android.graphics.Color.argb(x.alpha, x.red, x.green, x.blue)
    fun items(l: List<EdgeItem>) { list = l; pics = arrayOfNulls(l.size); contentDescription = "Edge panel: " + l.joinToString { it.name }; invalidate() }
    fun icon(i: Int, b: Bitmap?) { if (i < pics.size) { pics[i] = b; invalidate() } }
    private val rows get() = max(1, min(list.size, max(1, ((height - (if (sample) 20 else 120) * d) / row).toInt()))); private val cols get() = max(1, (list.size + rows - 1) / rows)
    private fun box(): RectF { val n = cols; val wide = n * col + 12 * d; val h = ((list.size + n - 1) / n) * row + 16 * d; val far = if (sample) 6 * d else 48 * d; val t = (at - h / 2).coerceIn(far, max(far, height - h - far)); val x = if (left) -wide - 14 * d + out * (wide + 24 * d) else width + 14 * d - out * (wide + 24 * d); return RectF(x, t, x + wide, t + h) }
    private fun slide(to: Float, then: () -> Unit = {}) { anim?.cancel(); anim = ValueAnimator.ofFloat(out, to).apply { duration = ((if (to > 0) 240 else 180) * k.slow).toLong(); interpolator = if (to > 0 && k.q.bounce > .2) android.view.animation.OvershootInterpolator((k.q.bounce * 1.1).toFloat()) else DecelerateInterpolator(2f); addUpdateListener { out = it.animatedValue as Float; invalidate() }; addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = then() }); start() } }
    /** The finger that pulled the panel out is still down. */
    fun drag(x: Float, y: Float) { if (from < 0) { from = x; fromY = y }; val way = if (left) x - from else from - x; if (way > 14 * d && !pulled) { pulled = true; fromY = y; performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); slide(1f) }; if (!slide) return; if (abs(y - fromY) > 36 * d || (cols > 1 && way > col * 1.4f)) chose = true; if (pulled && chose) choose(if (way > 20 * d) find(x, y, true) else -1) }
    /** What is under the finger. While it still slides, it may be beside the panel. */
    private fun find(x: Float, y: Float, near: Boolean): Int { val b = box(); if (y < b.top || y > b.bottom || (!near && (x < b.left || x > b.right))) return -1; val n = cols; val cx = ((x - b.left - 6 * d) / col).toInt().coerceIn(0, n - 1); val i = ((y - b.top - 8 * d) / row).toInt().coerceAtLeast(0) * n + cx; return if (i < list.size) i else -1 }
    private fun choose(i: Int) { if (i == pick) return; pick = i; if (i >= 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); invalidate() }
    // open, and pressed: an app opens when the finger goes down and up on it. A push back to the edge, or a tap beside the panel, closes it
    private var x0 = 0f; private var y0 = 0f; private var first = -1; private var off = false
    private fun press(i: Int) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); list[i].run(); gone() }
    private fun spots(): List<Press> { val b = box(); val n = cols; return list.mapIndexed { i, it -> val x = b.left + 6 * d + col * (i % n); val y = b.top + 8 * d + row * (i / n); Press(RectF(x, y, x + col, y + row), it.name, run = it.run) } }
    private val provider by lazy { Presses(this, ::spots) { it.run(); gone() } }
    override fun getAccessibilityNodeProvider(): android.view.accessibility.AccessibilityNodeProvider? = if (sample) null else provider
    /** True when the panel stays open for a tap. */
    fun letGo(): Boolean { val i = pick; if (i >= 0) { list[i].run(); return false }; return pulled }
    fun leave(done: () -> Unit) { slide(0f, done) }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (sample) return false; when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { held = false; off = false; x0 = e.x; y0 = e.y; first = find(e.x, e.y, false); choose(first); if (box().contains(e.x, e.y)) postDelayed(long, 480) }
        MotionEvent.ACTION_MOVE -> { if (hypot(e.x - x0, e.y - y0) > 12 * d) removeCallbacks(long); val out = (if (left) x0 - e.x else e.x - x0) > 44 * d; if (out && !held && abs(e.y - y0) < 60 * d) { off = true; choose(-1) } else if (!off) { val i = find(e.x, e.y, false); choose(if (slide || i == first) i else -1) } }
        MotionEvent.ACTION_CANCEL -> { removeCallbacks(long); choose(-1) }
        MotionEvent.ACTION_UP -> { removeCallbacks(long); if (held) return true; val i = pick; if (off) gone() else if (i >= 0) press(i) else if (!box().contains(e.x, e.y) && !box().contains(x0, y0)) gone() } }; return true }
    /** Something in the outline of the look. */
    private fun plate(cv: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int, most: Float, edge: Int? = null) { way.reset(); com.urujlabs.unplain.draw.Outline.add(way, l, t, r - l, b - t, k.q.shape, (most * d / min(r - l, b - t)).toDouble()); p.color = color; cv.drawPath(way, p); if (edge != null) { p.style = Paint.Style.STROKE; p.strokeWidth = k.stroke * d; p.color = edge; cv.drawPath(way, p); p.style = Paint.Style.FILL } }
    override fun onDraw(cv: Canvas) { if (out <= 0f || list.isEmpty()) return; val b = box(); val n = cols; if (!sample) { p.color = Color.BLACK; p.alpha = (70 * out).toInt().coerceIn(0, 255); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p) }; plate(cv, b.left, b.top, b.right, b.bottom, c(k.tray), 28f, if (k.lined) c(k.soft2) else null)
        list.forEachIndexed { i, it -> val cy = b.top + 8 * d + row * (i / n + .5f); val cx = b.left + 6 * d + col * (i % n + .5f); val s = (if (i == pick) 24 else 21) * d * z; if (i == pick) plate(cv, cx - 29 * d * z, cy - 28 * d * z, cx + 29 * d * z, cy + 28 * d * z, c(k.soft2), 20f)
            val pic = pics.getOrNull(i); if (it.glyph != null) { cv.save(); cv.translate(cx - 12 * d * z, cy - 12 * d * z); cv.scale(d * z, d * z); line.strokeWidth = 2f; line.color = c(k.ink); cv.drawPath(Glyphs.path(it.glyph).asAndroidPath(), line); cv.restore() } else if (pic != null) { p.color = Color.WHITE; cv.drawBitmap(pic, null, RectF(cx - s, cy - s, cx + s, cy + s), p) } else plate(cv, cx - s, cy - s, cx + s, cy + s, c(k.soft), 14f) }
        if (pick >= 0 && pick < list.size) { val it = list[pick]; val cy = b.top + 8 * d + row * (pick / n + .5f); val w = min(words.measureText(it.name), width - b.width() - 70 * d) + 28 * d; val x0 = if (left) b.right + 10 * d else b.left - 10 * d - w; plate(cv, x0, cy - 20 * d, x0 + w, cy + 20 * d, c(k.pop), 20f); words.color = c(k.onPop); val fit = words.breakText(it.name, true, w - 27 * d, null); cv.drawText(if (fit < it.name.length) it.name.take(max(0, fit - 1)) + "…" else it.name, x0 + 14 * d, cy + 6 * d, words) } }
}

/**
 * The ring around the front camera. It rests as one full, still ring. It lights up for a notification, runs round once when the charger goes in,
 * sends rings outwards while the phone rings, and has a light going round it now and then during a call. Between those it draws nothing new.
 */
@Suppress("ViewConstructor") private class RingView(c: Context, val tap: () -> Unit, val pull: () -> Unit, val touch: Boolean, val hold: () -> Unit) : View(c) {
    private var y0 = 0f; init { contentDescription = "Camera ring. Opens what is playing, what waits and what is next. Hold to change it." }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { y0 = e.y; held = false; postDelayed(long, 480) }; MotionEvent.ACTION_MOVE -> if (abs(e.y - y0) > 12 * resources.displayMetrics.density) removeCallbacks(long); MotionEvent.ACTION_CANCEL -> removeCallbacks(long); MotionEvent.ACTION_UP -> { removeCallbacks(long); if (held) return true; performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); if (e.y - y0 > 24 * resources.displayMetrics.density) pull() else tap() } }; return true }
    private var held = false; private val long = Runnable { held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); hold() }
    private val art = Ring(resources.displayMetrics.density); private var set = Prefs(); private var battery = false; private var rests = false; private var level = 1f; private var call = Calls.NONE
    private var drawn = 1f; private var glow = 0f; private var ripple = -1f; private var lap = -1f; private var seen = 1f; private var laps = 0; private var anim: ValueAnimator? = null; private var fade: ValueAnimator? = null
    private val next = Runnable { step() }
    fun look(q: Derived, p: Prefs, radius: Float) { art.look(q, p.ringKind, p.ringTint, p.ringColor, p.ringWide, radius); set = p; battery = p.ringBattery; if (rests != p.ringRests) { rests = p.ringRests; seen = if (rests && call == Calls.NONE) 0f else 1f }; invalidate() }
    fun level(v: Float) { if (v != level) { level = v; if (battery) invalidate() } }
    private fun play(ms: Long, times: Int = 1, end: () -> Unit = {}, f: (Float) -> Unit) { anim?.removeAllListeners(); anim?.cancel(); anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = ms; interpolator = android.view.animation.LinearInterpolator(); repeatCount = times - 1; addUpdateListener { f(it.animatedValue as Float); invalidate() }; addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { calm(); end() } }); start() } }
    private fun calm() { drawn = 1f; glow = 0f; ripple = -1f; lap = -1f; invalidate() }
    /** Shows the ring for a moment, or for as long as there is a call, if it is set to rest unseen. */
    private fun show(on: Boolean) { if (!rests && seen == 1f) return; val to = if (on || !rests) 1f else 0f; fade?.cancel(); fade = ValueAnimator.ofFloat(seen, to).apply { duration = 420; addUpdateListener { seen = it.animatedValue as Float; invalidate() }; start() } }
    private fun once(ms: Long, times: Int, f: (Float) -> Unit) { if (call != Calls.NONE) return; show(true); play(ms, times, { show(false) }, f) }
    fun sweep() = if (!set.ringPower) Unit else once(1200, 1) { drawn = DecelerateInterpolator(1.6f).getInterpolation(it) }; fun glow() = if (!set.ringNotes) Unit else once(if (set.ringMove == 0) 1000 else 1700, if (set.ringMove == 0) 3 else 1) { glow = sin(it * PI).toFloat() }
    fun call(c: Int) { val n = if (set.ringCalls) c else Calls.NONE; if (n == call) return; val was = call; call = n; removeCallbacks(next); laps = 0; if (n == Calls.NONE) { play(620, 1, { show(false) }) { glow = (1 - it) * .9f; drawn = 1f }; if (was == Calls.RINGS) show(false) } else { show(true); play(420, 1, { step() }) { glow = sin(it * PI).toFloat() } } }
    /** One beat of the call: rings outwards while it rings, and one lap of light while you talk, ever more rarely. */
    private fun step() { removeCallbacks(next); if (set.ringMove == 2) return; val calm = set.ringMove == 1; when (call) { Calls.RINGS -> play(if (calm) 1900 else 1150, 1, { postDelayed(next, if (calm) 700 else 250) }) { ripple = it; glow = max(0f, 1 - it * 3) * .8f }; Calls.CALL -> { laps++; play(if (calm) 2600 else 1700, 1, { postDelayed(next, if (calm) 6000L else if (laps < 8) 1600L else 6000L) }) { lap = it } } } }
    override fun onDetachedFromWindow() { removeCallbacks(next); anim?.removeAllListeners(); anim?.cancel(); fade?.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) = art.draw(c, width / 2f, height / 2f, seen, if (battery) level else null, drawn, glow, ripple, lap)
}
