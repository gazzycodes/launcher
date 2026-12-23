package com.uruj.launcher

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
import com.uruj.launcher.core.Engine
import com.uruj.launcher.core.HomeState
import com.uruj.launcher.data.Alerts
import com.uruj.launcher.ui.Glyphs
import com.uruj.launcher.ui.Skin
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*

/**
 * What the launcher draws over other apps: a panel at the edge and a ring around the front camera.
 * Both are still pictures that change only when something happens, and everything stops while the screen is off.
 */
class Over(private val s: Hands) {
    private val desk = (s.application as LauncherApp).desk; private val scope = MainScope(); private val wm = s.service(WindowManager::class.java); private val d = s.resources.displayMetrics.density
    private var strip: View? = null; private var panel: EdgePanel? = null; private var ring: RingView? = null; private var island: Island? = null; private var top: View? = null; private var shade: ShadeWindow? = null; private var on = true; private var listening = false; private val minis by lazy { Minis(desk) }
    private val screen = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { when (i?.action) { Intent.ACTION_SCREEN_OFF -> { on = false; fold(); shut(); shade?.gone(); fit() }; Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> { on = true; fit() } } } }
    private val power = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { when (i?.action) { Intent.ACTION_BATTERY_CHANGED -> ring?.level(i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1).toFloat()); Intent.ACTION_POWER_CONNECTED -> ring?.sweep() } } }

    fun start() {
        on = s.service(PowerManager::class.java).isInteractive; s.registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) })
        scope.launch { combine(desk.store.state, desk.worn) { h, w -> listOf(h.prefs.edge, h.prefs.edgeLeft, h.prefs.edgeAt, h.prefs.ring, h.prefs.ringSize, h.prefs.ringDown, h.prefs.shade, h.seen(w).look) }.distinctUntilChanged().collect { fit() } }
        scope.launch { var last = Alerts.live.value; Alerts.live.collect { n -> if (n.any { (p, c) -> c > (last[p] ?: 0) }) ring?.glow(); last = n } }
    }
    fun stop() { scope.cancel(); runCatching { s.unregisterReceiver(screen) }; listen(false); shade?.gone(); drop(top); top = null; drop(strip); drop(panel); drop(ring); drop(island); strip = null; island = null; panel = null; ring = null }
    /** The phone was turned. The ring only makes sense upright. */
    fun turned() { fold(); shut(); fit() }
    private fun drop(v: View?) { v?.let { runCatching { wm.removeViewImmediate(it) } } }
    private fun listen(want: Boolean) { if (want == listening) return; listening = want; if (want) s.registerReceiver(power, IntentFilter().apply { addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_POWER_CONNECTED) }) else runCatching { s.unregisterReceiver(power) } }
    private fun window(w: Int, h: Int, flags: Int) = LP(w, h, LP.TYPE_ACCESSIBILITY_OVERLAY, flags or LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply { if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0 }

    private fun fit() {
        val p = desk.store.state.value.prefs; val upright = s.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT; val skin = Skin(desk.derived())
        // the top left corner, never over the lock screen: notifications are private
        if (!on || !p.shade || s.service(android.app.KeyguardManager::class.java).isKeyguardLocked) { drop(top); top = null } else if (top == null) { val id = s.resources.getIdentifier("status_bar_height", "dimen", "android"); val h = if (id > 0) s.resources.getDimensionPixelSize(id) else (28 * d).toInt()
            top = Corner(s).also { v -> v.moved = ::reach; val lp = window((size().x * .42f).toInt(), h, 0).apply { gravity = Gravity.TOP or Gravity.LEFT; title = "Shade corner" }; v.full = { f -> val want = if (f) lp.flags or LP.FLAG_NOT_TOUCHABLE else lp.flags and LP.FLAG_NOT_TOUCHABLE.inv(); if (want != lp.flags) { lp.flags = want; v.post { runCatching { wm.updateViewLayout(v, lp) } } } }; runCatching { wm.addView(v, lp) } } }
        // the edge
        if (!on || !p.edge) { drop(strip); strip = null; fold() } else {
            val h = (150 * d).toInt(); val full = size().y; val lp = window((16 * d).toInt(), h, 0).apply { gravity = Gravity.TOP or (if (p.edgeLeft) Gravity.LEFT else Gravity.RIGHT); y = ((full - h) * p.edgeAt.coerceIn(0, 100) / 100) }
            val v = strip as? EdgeStrip; if (v == null) strip = EdgeStrip(s, ::pull).also { it.look(p.edgeLeft, ink(skin)); runCatching { wm.addView(it, lp) } } else { v.look(p.edgeLeft, ink(skin)); runCatching { wm.updateViewLayout(v, lp) } } }
        // the ring
        val hole = if (on && p.ring && upright) hole(s) else null
        if (hole == null) { drop(ring); ring = null; listen(false) } else {
            val r = hole.width() / 2f + (3 + p.ringSize * .12f) * d; val side = ((r + 5 * d) * 2).toInt(); val lp = window(side, side, 0).apply { gravity = Gravity.TOP or Gravity.LEFT; x = (hole.centerX() - side / 2f).toInt(); y = (hole.centerY() + (p.ringDown - 50) * .12f * d - side / 2f).toInt() }
            val v = ring; if (v == null) ring = RingView(s, { open(hole) }, ::shade).also { it.look(r, desk.derived().accent, desk.derived().second); runCatching { wm.addView(it, lp) } } else { v.look(r, desk.derived().accent, desk.derived().second); runCatching { wm.updateViewLayout(v, lp) } }; listen(true) }
    }
    private fun ink(k: Skin) = (if (Engine.lum(desk.derived().accent) > .12) desk.derived().accent else 0xffffff) or (0xff shl 24)
    private fun size() = Point().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(it) }

    /** A finger on the top left corner: it pulls the shade down with it. */
    private fun reach(e: MotionEvent, dy: Float, v: Float) { when (e.actionMasked) { MotionEvent.ACTION_MOVE -> { val w = shade ?: ShadeWindow(s, desk) { shade = null }.also { w -> shade = w; runCatching { wm.addView(w.view, window(LP.MATCH_PARENT, LP.MATCH_PARENT, 0).apply { flags = flags and LP.FLAG_NOT_FOCUSABLE.inv(); softInputMode = LP.SOFT_INPUT_ADJUST_RESIZE }) }.onFailure { shade = null; return } }; w.follow(dy) }; else -> shade?.let { it.letGo(if (e.actionMasked == MotionEvent.ACTION_UP) v else 0f) } } }
    private fun shade() { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
    private fun open(hole: RectF) { if (island != null) return shut(); val v = Island(s, Skin(desk.derived()), hole, desk.type.face("Hanken Grotesk", 600), ::shut, ::shade); island = v; runCatching { wm.addView(v, window(LP.MATCH_PARENT, LP.MATCH_PARENT, 0)) }.onFailure { island = null; return }
        scope.launch { val f = withContext(Dispatchers.IO) { Island.pick(desk.phone.quick()) }; v.show(Playing.now(s), f) } }
    private fun shut() { val v = island ?: return; island = null; v.leave { drop(v) } }

    // ---- the edge panel: pull it out, slide to an app and let go, or let go early and tap ----
    private fun pull(e: MotionEvent) { val p = panel; when (e.actionMasked) { MotionEvent.ACTION_DOWN -> unfold(e.rawY); MotionEvent.ACTION_MOVE -> p?.drag(e.rawX, e.rawY); MotionEvent.ACTION_UP -> p?.let { it.drag(e.rawX, e.rawY); if (!it.letGo()) fold() }; MotionEvent.ACTION_CANCEL -> fold() } }
    private fun unfold(at: Float) { fold(); val p = desk.store.state.value.prefs; val q = desk.derived(); val v = EdgePanel(s, Skin(q), p.edgeLeft, at, desk.type.face("Hanken Grotesk", 600)) { fold() }; panel = v; runCatching { wm.addView(v, window(LP.MATCH_PARENT, LP.MATCH_PARENT, 0)) }.onFailure { panel = null; return }
        val st = desk.seen; val keys = st.home.filter { !it.startsWith(HomeState.FOLDER) }.take(6); val apps = keys.mapNotNull { desk.app(it) }.filter { !it.frozen }
        fun tools() = listOfNotNull(if (Build.VERSION.SDK_INT >= 28) EdgeItem("Screenshot", Glyphs.SHOT) { scope.launch { delay(350); s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) } } else null, EdgeItem("Quick settings", Glyphs.GEAR) { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) }, if (Build.VERSION.SDK_INT >= 28) EdgeItem("Lock", Glyphs.LOCK) { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) } else null)
        v.items(apps.map { a -> EdgeItem(a.name, null) { if (!desk.apps.open(a, null)) Unit } } + tools()); scope.launch { apps.forEachIndexed { i, a -> val b = minis.icon(a, q, st.own[a.key], desk.apps.all.value?.indexOf(a) ?: 0); v.icon(i, b) } }
    }
    private fun fold() { val v = panel ?: return; panel = null; v.leave { drop(v) } }

    companion object {
        /** Where the front camera sits in the screen, or null when there is no hole, or a wide notch that a ring can't go round. */
        fun hole(c: Context): RectF? { if (Build.VERSION.SDK_INT < 29) return null; val cut = c.service(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout ?: return null; val m = c.resources.displayMetrics
            if (Build.VERSION.SDK_INT >= 31) cut.cutoutPath?.let { p -> val r = RectF().also { @Suppress("DEPRECATION") p.computeBounds(it, true) }; if (r.width() > 0 && r.top < 200 * m.density && abs(r.width() - r.height()) < r.width() * .35f && r.width() < 60 * m.density) return r }
            val t = cut.boundingRectTop; if (t.isEmpty || t.width() > 60 * m.density) return null; val w = min(t.width(), t.height()).toFloat(); return RectF(t.exactCenterX() - w / 2, t.bottom - w, t.exactCenterX() + w / 2, t.bottom.toFloat()) }
    }
}

/** A thin line at the edge, to be pulled inwards. */
private class EdgeStrip(c: Context, val pull: (MotionEvent) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var left = false; init { contentDescription = "Edge panel. Pull inwards to open." }
    fun look(l: Boolean, ink: Int) { left = l; p.color = ink; p.alpha = 150; invalidate() }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, width, height)) }
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; val x = if (left) 1.5f * d else width - 4.5f * d; c.drawRoundRect(x, height * .16f, x + 3 * d, height * .84f, 2 * d, 2 * d, p) }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { pull(e); return true }
}
private class EdgeItem(val name: String, val glyph: String?, val run: () -> Unit)

@Suppress("ViewConstructor") private class EdgePanel(c: Context, val k: Skin, val left: Boolean, val at: Float, face: Typeface?, val gone: () -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private var list = emptyList<EdgeItem>(); private var pics = arrayOfNulls<Bitmap>(0); private var out = 0f; private var pick = -1; private var from = -1f; private var fromY = 0f; private var chose = false; private var anim: ValueAnimator? = null; private var pulled = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 17 * d }
    private val row = 60 * d; private val wide = 76 * d; private fun c(x: androidx.compose.ui.graphics.Color) = android.graphics.Color.argb(x.alpha, x.red, x.green, x.blue)
    fun items(l: List<EdgeItem>) { list = l; pics = arrayOfNulls(l.size); contentDescription = "Edge panel: " + l.joinToString { it.name }; invalidate() }
    fun icon(i: Int, b: Bitmap?) { if (i < pics.size) { pics[i] = b; invalidate() } }
    private fun box(): RectF { val h = list.size * row + 16 * d; val t = (at - h / 2).coerceIn(40 * d, max(40 * d, height - h - 40 * d)); val x = if (left) -wide - 14 * d + out * (wide + 24 * d) else width + 14 * d - out * (wide + 24 * d); return RectF(x, t, x + wide, t + h) }
    private fun slide(to: Float, then: () -> Unit = {}) { anim?.cancel(); anim = ValueAnimator.ofFloat(out, to).apply { duration = 190; interpolator = DecelerateInterpolator(2f); addUpdateListener { out = it.animatedValue as Float; invalidate() }; addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = then() }); start() } }
    /** The finger that pulled the panel out is still down. */
    fun drag(x: Float, y: Float) { if (from < 0) { from = x; fromY = y }; val way = if (left) x - from else from - x; if (way > 14 * d && !pulled) { pulled = true; performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); slide(1f) }; if (abs(y - fromY) > 22 * d) chose = true; if (pulled && chose) choose(if (way > 20 * d) find(y) else -1) }
    private fun find(y: Float): Int { val b = box(); return if (y < b.top || y > b.bottom) -1 else ((y - b.top - 8 * d) / row).toInt().coerceIn(0, list.size - 1) }
    private fun choose(i: Int) { if (i == pick) return; pick = i; if (i >= 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); invalidate() }
    /** True when the panel stays open for a tap. */
    fun letGo(): Boolean { val i = pick; if (i >= 0) { list[i].run(); return false }; return pulled }
    fun leave(done: () -> Unit) { slide(0f, done) }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { val inside = box().contains(e.x, e.y); when (e.actionMasked) { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> choose(if (inside) find(e.y) else -1); MotionEvent.ACTION_UP -> { val i = pick; if (i >= 0) list[i].run(); gone() } }; return true }
    override fun onDraw(cv: Canvas) { if (out <= 0f || list.isEmpty()) return; val b = box(); p.color = Color.BLACK; p.alpha = (70 * out).toInt(); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); p.color = c(k.tray); cv.drawRoundRect(b, 26 * d, 26 * d, p)
        list.forEachIndexed { i, it -> val cy = b.top + 8 * d + row * (i + .5f); val cx = b.centerX(); val s = (if (i == pick) 25 else 21) * d; if (i == pick) { p.color = c(k.soft2); cv.drawRoundRect(cx - 32 * d, cy - 28 * d, cx + 32 * d, cy + 28 * d, 20 * d, 20 * d, p) }
            val pic = pics.getOrNull(i); if (it.glyph != null) { cv.save(); cv.translate(cx - 12 * d, cy - 12 * d); cv.scale(d, d); line.strokeWidth = 2f; line.color = c(k.ink); cv.drawPath(Glyphs.path(it.glyph).asAndroidPath(), line); cv.restore() } else if (pic != null) { p.color = Color.WHITE; cv.drawBitmap(pic, null, RectF(cx - s, cy - s, cx + s, cy + s), p) } else { p.color = c(k.soft); cv.drawCircle(cx, cy, s, p) }
            if (i == pick) { val w = words.measureText(it.name) + 28 * d; val x0 = if (left) b.right + 10 * d else b.left - 10 * d - w; p.color = c(k.pop); cv.drawRoundRect(x0, cy - 20 * d, x0 + w, cy + 20 * d, 20 * d, 20 * d, p); words.color = c(k.onPop); cv.drawText(it.name, x0 + 14 * d, cy + 6 * d, words) } } }
}

/** The battery as a ring around the front camera. It glows when a notification arrives and runs round once when the charger goes in. */
@Suppress("ViewConstructor") private class RingView(c: Context, val tap: () -> Unit, val pull: () -> Unit) : View(c) {
    private var y0 = 0f; init { contentDescription = "Camera ring. Opens what is playing and what is next." }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> y0 = e.y; MotionEvent.ACTION_UP -> { performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); if (e.y - y0 > 24 * resources.displayMetrics.density) pull() else tap() } }; return true }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }; private var r = 0f; private var a = 0; private var b = 0; private var level = 1f; private var part = 1f; private var glow = 0f; private var anim: ValueAnimator? = null
    fun look(radius: Float, one: Int, two: Int) { r = radius; a = one or (0xff shl 24); b = two or (0xff shl 24); invalidate() }
    fun level(v: Float) { if (v != level) { level = v; invalidate() } }
    private fun play(ms: Long, times: Int, f: (Float) -> Unit) { anim?.end(); anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = ms; repeatCount = times - 1; addUpdateListener { f(it.animatedValue as Float); invalidate() }; start() } }
    fun sweep() = play(1100, 1) { part = it }; fun glow() = play(900, 3) { part = 1f; glow = sin(it * PI).toFloat() }
    override fun onDetachedFromWindow() { anim?.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; val x = width / 2f; val o = RectF(x - r, x - r, x + r, x + r); p.strokeWidth = 2.6f * d; p.color = a; p.alpha = 60; c.drawOval(o, p); p.alpha = 255; if (level <= .15f) p.color = 0xffff5a4f.toInt(); c.drawArc(o, -90f, 360 * level * part, false, p); if (glow > 0) { p.color = b; p.alpha = (255 * glow).toInt(); p.strokeWidth = 4.5f * d; c.drawOval(o, p) } }
}
