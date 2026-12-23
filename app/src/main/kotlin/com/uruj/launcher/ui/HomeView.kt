package com.uruj.launcher.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.Interpolator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.uruj.launcher.core.*
import com.uruj.launcher.draw.*
import java.util.concurrent.Executors
import kotlin.math.*

/** What is under a finger. [box] is in pixels of the view. */
sealed class Hit { abstract val box: RectF
    class AppHit(val key: String, val name: String, override val box: RectF) : Hit()
    class ClockHit(override val box: RectF) : Hit()
    class WidgetHit(val slot: WidgetSlot, val what: String, override val box: RectF) : Hit()
    class Prompt(override val box: RectF) : Hit()
    class Empty(override val box: RectF) : Hit()
}
/** One state of home, ready to draw. */
class Snap(val q: Derived, val items: List<Item>, val data: Readings, val now: Now, val picks: Map<String, String>, val clockColor: Int?, val photo: Bitmap?, val dim: Int, val lock: Boolean = false, val nudges: Map<String, Nudge> = emptyMap())

/**
 * The home screen itself. Draws once per change and then stops: when nothing moves, nothing is drawn.
 */
@SuppressLint("ViewConstructor")
class HomeView(ctx: Context, type: Type) : View(ctx) {
    var onTap: (Hit) -> Unit = {}; var onHold: (Hit) -> Unit = {}; var onDouble: () -> Unit = {}
    /** Fingers that swipe over home, wherever they start. */
    var swipes: Swipes? = null
    var onMove: (String, Int) -> Unit = { _, _ -> }; var onGroup: (String, String) -> Unit = { _, _ -> }; var onDragStart: () -> Unit = {}
    private val d = resources.displayMetrics.density; private val painter = HomePainter(Pen(type)); private var snap: Snap? = null; private var t = 1f; private var run: ValueAnimator? = null
    private var topPad = 0f; private var botPad = 0f
    /** While editing, every piece gets an outline and a tap picks it. */
    var editing = false; set(v) { if (field != v) { field = v; invalidate() } }
    var picked: String? = null; set(v) { if (field != v) { field = v; invalidate() } }
    /** Off while the look is being tried out in the tray's small preview. */
    var live = true

    init { isFocusable = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES; isHapticFeedbackEnabled = true }

    fun pads(top: Float, bottom: Float) { if (top == topPad && bottom == botPad) return; topPad = top; botPad = bottom; snap?.let { submit(it, false) } }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { snap?.let { submit(it, false) } }

    /** The room a look has, in dp. */
    fun room(): Pair<Double, Double> = (width / d).toDouble() to (height / d).toDouble()

    fun submit(s: Snap, animate: Boolean) {
        snap = s; if (width == 0 || height == 0) return
        val (w, h) = room(); val arr = Layouts.moved(painter.settle(s.q, Layouts.arrangeWide(s.q, w, h, s.items.size, topPad.toDouble(), botPad.toDouble()), s.now), s.q.layout, s.items.map { it.key }, s.nudges + trial, w, h)
        val at = if (run?.isRunning == true) t else 1f; run?.cancel(); stale = true; painter.show(Frame(s.q, arr, s.items, s.now, s.data, s.picks, s.clockColor), at); wall(s, animate); rebuildNodes()
        if (animate && isShown) { t = 0f; run = ValueAnimator.ofFloat(0f, 1f).apply { duration = s.q.ms.toLong(); interpolator = Spring(s.q.bounce.toFloat()); addUpdateListener { t = it.animatedValue as Float; invalidate() }; start() } } else t = 1f
        invalidate()
    }
    /** Eases out, and for soft, lively looks goes a little past and comes back. */
    class Spring(private val b: Float) : Interpolator { private val calm = DecelerateInterpolator(2.2f); override fun getInterpolation(x: Float) = if (b < .12f) calm.getInterpolation(x) else 1 - exp(-6.2f * x) * cos(x * 7f * b.coerceAtMost(.6f) * 2) * (1 - x) }

    // ---- wallpaper: drawn on another thread, then faded in ----
    private var wallKey = ""; private var wallNow: Bitmap? = null; private var wallOld: Bitmap? = null; private var fade = 1f; private var fader: ValueAnimator? = null; private val paint = Paint(Paint.FILTER_BITMAP_FLAG); private var asked = 0
    private fun wall(s: Snap, animate: Boolean) {
        val q = s.q; val key = listOf(q.wall, q.bg, q.wash, q.accent, q.second, q.seed, width, height, (q.e * 14).roundToInt(), q.s > .75, System.identityHashCode(s.photo).takeIf { q.wall == 12 }, s.dim).joinToString(); if (key == wallKey) return; wallKey = key; val n = ++asked; val w = width; val h = height
        if (q.wall == 11) { flat = 0; swap(null, animate); return }
        fun make(): Bitmap? = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> val c = Canvas(b); if (q.wall == 12 && s.photo != null) Wall.photo(c, s.photo, q, w.toFloat(), h.toFloat(), s.dim) else { c.scale(d, d); Wall.draw(c, q, w / d, h / d) } } }.getOrNull()
        if (wallNow == null) { swap(make(), false); return } // the very first one, so home never starts blank
        // when the picture takes a moment, the plain background comes first, so words never sit on the last look's wallpaper
        var here = false; postDelayed({ if (n == asked && !here && wallNow != null) { flat = q.bg or (0xff shl 24); swap(null, animate) } }, 110)
        THREAD.execute { if (n != asked) return@execute; val b = make(); post { if (n == asked) { here = true; if (wallNow != null) flat = 0; swap(b, animate) } } }
    }
    /** The plain background under a wallpaper that is still being drawn. Zero when the phone's own wallpaper should show. */
    private var flat = 0
    private fun swap(b: Bitmap?, animate: Boolean) { fader?.cancel(); wallOld = wallNow; wallNow = b; if (animate && isShown) { fade = 0f; fader = ValueAnimator.ofFloat(0f, 1f).apply { duration = 260; addUpdateListener { fade = it.animatedValue as Float; if (fade == 1f) wallOld = null; invalidate() }; start() } } else { fade = 1f; wallOld = null }; invalidate() }

    override fun onDraw(c: Canvas) {
        val s = snap ?: return; if (flat != 0) c.drawColor(flat); if (fade < 1) { wallOld?.let { paint.alpha = 255; c.drawBitmap(it, 0f, 0f, paint) } }; wallNow?.let { paint.alpha = (fade * 255).toInt(); c.drawBitmap(it, 0f, 0f, paint) }
        if (deep > 0) { val g = page; val b = g?.blur ?: 0; if (b > 0) wallNow?.let { soft(c, it, b * .45f * d) }; c.drawColor(((deep * veil(s.q) * (1 - (g?.clear ?: 0) * .0085f) * 255).toInt() shl 24) or (g?.back ?: s.q.bg)) }
        if (deep >= GONE) return
        if (deep == 0f && tugX == 0f && tugY == 0f) { painter.draw(c, d, t); if (editing) outlines(c, s.q); return }
        // while a page is being pulled over it, home sinks back. Its drawing is recorded once and only moved, so every frame is cheap
        val z = 1 - deep * .16f; val dx = tugX + slideX * deep * width * .3f; val dy = tugY + slideY * deep * height * .16f; val a = (1 - deep / GONE).coerceIn(0f, 1f)
        if (Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated && t >= 1f) {
            val n = (still ?: RenderNode("home").also { still = it }); if (stale || !n.hasDisplayList()) { n.setPosition(0, 0, width, height); painter.draw(n.beginRecording(), d, t); n.endRecording(); stale = false }
            n.setPivotX(width / 2f); n.setPivotY(height * .45f); n.setScaleX(z); n.setScaleY(z); n.setTranslationX(dx); n.setTranslationY(dy); n.setAlpha(a); c.drawRenderNode(n)
        } else { val k = if (a < 1) c.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (a * 255).toInt()) else c.save(); c.translate(dx, dy); c.scale(z, z, width / 2f, height * .45f); painter.draw(c, d, t); c.restoreToCount(k) }
    }
    /** How the pages over home look, where someone changed that. */
    var page: com.uruj.launcher.core.Piece? = null; set(v) { if (v != field) { field = v; mist = null; invalidate() } }
    private var mist: RenderNode? = null; private var mistOf: Bitmap? = null
    /** The wallpaper, blurred once and faded in with the page. */
    private fun soft(c: Canvas, w: Bitmap, r: Float) { if (Build.VERSION.SDK_INT < 31 || !c.isHardwareAccelerated) return; val n = mist?.takeIf { mistOf === w && it.hasDisplayList() && it.width == width } ?: RenderNode("mist").also { it.setPosition(0, 0, width, height); it.beginRecording().drawBitmap(w, 0f, 0f, null); it.endRecording(); it.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)); mist = it; mistOf = w }; n.setAlpha(deep.coerceIn(0f, 1f)); c.drawRenderNode(n) }
    private var still: RenderNode? = null; private var stale = true
    val sunk get() = deep
    private var deep = 0f; private var slideX = 0f; private var slideY = 0f; private var tugX = 0f; private var tugY = 0f; private var ease: ValueAnimator? = null
    /** How far a page has come over home, 0 to 1, and the side it comes from. The wallpaper stays and dims, so it is one surface all along. */
    fun sink(at: Float, from: Char) { if (at == deep) return; deep = at; slideX = when (from) { 'l' -> -1f; 'r' -> 1f; else -> 0f }; slideY = when (from) { 'u' -> -1f; 'd' -> 1f; else -> 0f }; invalidate() }
    /** How much of the wallpaper a page covers: less when it is plain anyway, most over a photo or the phone's own. */
    private fun veil(q: Derived) = if (q.wall >= 11) .8f else .84f
    /** Lets home give a little under a swipe that has no page to pull, then lets it go. */
    var given by mutableStateOf(0f to 0f); private set
    fun tug(dir: Char, px: Float) { ease?.cancel(); val far = 46 * d * (1 - exp(-px.coerceAtLeast(0f) / (110 * d))); tugX = when (dir) { 'l' -> -far; 'r' -> far; else -> 0f }; tugY = when (dir) { 'u' -> -far; 'd' -> far; else -> 0f }; given = tugX to tugY; invalidate() }
    /** Nothing pulls any more. */
    fun rest() { if ((tugX != 0f || tugY != 0f) && ease?.isRunning != true) untug() }
    fun untug() { val x = tugX; val y = tugY; if (x == 0f && y == 0f) return; ease = ValueAnimator.ofFloat(1f, 0f).apply { duration = 340; interpolator = Spring(.3f); addUpdateListener { val k = it.animatedValue as Float; tugX = x * k; tugY = y * k; given = tugX to tugY; invalidate() }; start() } }
    private val ep = Paint(Paint.ANTI_ALIAS_FLAG); private val dash = DashPathEffect(floatArrayOf(5 * d, 4 * d), 0f)
    private fun outlines(c: Canvas, q: Derived) {
        val col = (0xff shl 24) or (if (Engine.contrast(q.accent, q.bg) > 2) q.accent else q.ink); for (h in hits()) { val id = idOf(h); val on = id == picked; val app = h is Hit.AppHit; ep.color = col; ep.style = Paint.Style.STROKE; ep.strokeWidth = (if (on) 3f else 1.3f) * d; ep.pathEffect = if (on) null else dash; val o = (if (app) 2f else 5f) * d; val r = RectF(h.box).apply { inset(-o, -o); intersect(2f, 2f, width() + left, this@HomeView.height - 2f) }; c.drawRoundRect(r, 8 * d, 8 * d, ep); if (!on) { ep.style = Paint.Style.FILL; ep.pathEffect = null; c.drawCircle(r.right - 2 * d, r.top + 2 * d, (if (app) 4f else 6f) * d, ep) } }
    }
    fun idOf(h: Hit) = when (h) { is Hit.AppHit -> h.key; is Hit.ClockHit -> "clock"; is Hit.WidgetHit -> h.slot.type + h.slot.kind; is Hit.Prompt -> "prompt"; is Hit.Empty -> "wall" }

    // ---- what is where ----
    private fun px(x: Double, y: Double, w: Double, h: Double) = RectF((x * d).toFloat(), (y * d).toFloat(), ((x + w) * d).toFloat(), ((y + h) * d).toFloat())
    fun hits(): List<Hit> { val f = painter.frame ?: return emptyList(); return f.arr.apps.mapIndexedNotNull { i, s -> f.items.getOrNull(i)?.let { Hit.AppHit(it.key, it.name, px(s.x, s.y, s.w, s.h)) } } + Hit.ClockHit(f.arr.clock.run { px(x, y, w, h) }) + f.arr.widgets.map { w -> if (w.type == "prompt") Hit.Prompt(px(w.x, w.y, w.w, w.h)) else Hit.WidgetHit(w, f.shows(w), px(w.x, w.y, w.w, w.h)) } }
    fun find(x: Float, y: Float): Hit {
        val all = hits(); val slop = 9 * d
        all.filter { it.box.contains(x, y) }.minByOrNull { it.box.width() * it.box.height() }?.let { return it }
        return all.filter { it is Hit.AppHit || it is Hit.WidgetHit }.map { it to hypot(max(0f, max(it.box.left - x, x - it.box.right)), max(0f, max(it.box.top - y, y - it.box.bottom))) }.filter { it.second < slop }.minByOrNull { it.second }?.first ?: Hit.Empty(RectF(x, y, x, y))
    }

    // ---- moving pieces while editing ----
    /** Called when a piece was moved and let go. */
    var onNudge: (String, Nudge) -> Unit = { _, _ -> }
    private var trial: Map<String, Nudge> = emptyMap(); private var moving: String? = null; private var movingFrom = Nudge(0, 0)
    private fun nudgeKey(id: String) = "${snap?.q?.layout}/$id"
    private fun startMoving(h: Hit?): Boolean { if (h == null || h is Hit.Empty) return false; val id = idOf(h); moving = id; movingFrom = snap?.nudges?.get(nudgeKey(id)) ?: Nudge(0, 0); picked = id; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); parent?.requestDisallowInterceptTouchEvent(true); return true }
    private fun moveTo(dx: Float, dy: Float) { val id = moving ?: return; val s = snap ?: return; trial = mapOf(nudgeKey(id) to Nudge(movingFrom.x + (dx * 1000 / width).roundToInt(), movingFrom.y + (dy * 1000 / height).roundToInt())); submit(s, false) }
    private fun stopMoving(keep: Boolean) { val id = moving ?: return; val n = trial[nudgeKey(id)]; moving = null; if (keep && n != null) onNudge(id, n); trial = emptyMap(); if (!keep) snap?.let { submit(it, false) } }

    // ---- fingers ----
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop; private var x0 = 0f; private var y0 = 0f; private var down: Hit? = null; private var moved = false; private var held = false; private var dragging: Hit.AppHit? = null; private var lastTap = 0L; private var swiped = false; private var track: VelocityTracker = VelocityTracker.obtain()
    // when the phone was busy, touches may still be waiting behind this. They get a moment to arrive, so a quick swipe never turns into a long press
    private val hold = Runnable { postDelayed(sure, 32) }; private fun unhold() { removeCallbacks(hold); removeCallbacks(sure) }
    private val sure = Runnable { val h = down ?: return@Runnable; if (moved || editing) return@Runnable; held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); onHold(h) }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        // a page opened under the finger: whatever it was doing here ends
        if (!live) { if (e.actionMasked != MotionEvent.ACTION_DOWN) cancelled(); return false }; if (e.actionMasked == MotionEvent.ACTION_DOWN) track.clear(); track.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; moved = false; held = false; swiped = false; down = find(e.x, e.y); postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_POINTER_DOWN -> { unhold(); moved = true }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0; val dy = e.y - y0; val g = dragging
                if (moving != null) { moveTo(dx, dy); return true }
                if (g != null) { painter.liftX = dx / d; painter.liftY = dy / d; painter.over = target(g, e.x, e.y).second; invalidate(); return true }
                if (swiped) { swipes?.move(dx, dy); return true }
                if (hypot(dx, dy) > slop) {
                    val first = !moved; moved = true; unhold(); val h = down; if (editing && first && e.pointerCount == 1 && startMoving(h)) return true
                    if (held && h is Hit.AppHit && snap?.lock != true) { dragging = h; painter.lift = h.key; onDragStart(); parent?.requestDisallowInterceptTouchEvent(true); invalidate() }
                    else if (!held && !swiped && !editing && e.pointerCount == 1) { swiped = true; swipes?.start(way(dx, dy)) }
                }
            }
            MotionEvent.ACTION_UP -> { unhold(); val g = dragging; val h = down; down = null
                if (moving != null) stopMoving(true) else if (g != null) { val (i, on) = target(g, e.x, e.y); endDrag(); if (on != null) onGroup(g.key, on) else if (i >= 0) onMove(g.key, i) }
                else if (swiped) { track.computeCurrentVelocity(1000); swipes?.end(track.xVelocity, track.yVelocity) } else if (!moved && !held && h != null) { val now = e.eventTime; val open = !editing && (h is Hit.Empty || h is Hit.ClockHit); if (open && now - lastTap < ViewConfiguration.getDoubleTapTimeout()) { lastTap = 0; removeCallbacks(later); onDouble() } else { lastTap = if (open) now else 0; playSoundEffect(SoundEffectConstants.CLICK); if (open && h is Hit.ClockHit) { clockAt = h; removeCallbacks(later); postDelayed(later, ViewConfiguration.getDoubleTapTimeout().toLong()) } else onTap(h) } } }
            MotionEvent.ACTION_CANCEL -> cancelled()
        }
        return true
    }
    private fun cancelled() { unhold(); down = null; if (swiped) { swiped = false; swipes?.end(0f, 0f) }; stopMoving(false); if (dragging != null) endDrag() }
    // the clock waits a moment for a second tap, because in some looks it covers nearly all of home
    private var clockAt: Hit? = null; private val later = Runnable { clockAt?.let { onTap(it) } }
    private fun endDrag() { dragging = null; painter.lift = null; painter.over = null; painter.liftX = 0f; painter.liftY = 0f; invalidate() }
    /** Where a dragged app would land: a place in the order, or the app it would join. */
    private fun target(g: Hit.AppHit, x: Float, y: Float): Pair<Int, String?> {
        val all = hits().filterIsInstance<Hit.AppHit>(); val i = all.indices.minByOrNull { hypot(all[it].box.centerX() - x, all[it].box.centerY() - y) } ?: return -1 to null; val h = all[i]; if (h.key == g.key) return i to null
        val near = if ((snap?.q?.layout ?: -1) in intArrayOf(0, 3, 10)) abs(h.box.centerY() - y) < h.box.height() * .22f else hypot(h.box.centerX() - x, h.box.centerY() - y) < min(h.box.width(), h.box.height()) * .34f
        return if (near && !g.key.startsWith(HomeState.FOLDER)) i to h.key else i to null
    }

    // ---- screen readers and tests: every piece is a real, named, pressable thing ----
    private val zoom get() = (parent as? View)?.scaleX ?: 1f
    private var nodes: List<Hit> = emptyList(); private var focusNode = -1
    private fun rebuildNodes() { nodes = hits(); sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) }
    private fun say(h: Hit): String { val f = painter.frame ?: return ""; return when (h) { is Hit.AppHit -> { val i = f.items.find { it.key == h.key }; h.name + (if (i?.badge != null) ", " + Item.waiting(i.badge) else "") + (if (i?.resting == true) ", not used lately" else "") + (if (i?.frozen == true) ", frozen" else "") }; is Hit.ClockHit -> "${f.now.hour}:${f.now.mm}"; is Hit.Prompt -> "Type an app or a command"; is Hit.Empty -> ""
        is Hit.WidgetHit -> when (h.slot.type) { "date" -> f.now.date; "radar" -> "Most used apps"; "graph" -> "Screen time by hour"; "text" -> listOf("battery", "storage", "memory").mapNotNull { k -> f.data.of[k]?.let { "${it.label} ${it.value}${it.unit}" } }.joinToString(); else -> f.data.of[h.what]?.let { if (it.missing) "${it.label}, tap to allow" else "${it.label} ${it.value} ${it.unit} ${it.sub}".trim() } ?: h.what } } }
    private val provider = object : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
            if (id == HOST_VIEW_ID) return AccessibilityNodeInfo.obtain(this@HomeView).also { n -> onInitializeAccessibilityNodeInfo(n); nodes.indices.forEach { n.addChild(this@HomeView, it) } }
            val h = nodes.getOrNull(id) ?: return null; val n = AccessibilityNodeInfo.obtain(this@HomeView, id); n.setParent(this@HomeView); n.packageName = context.packageName; n.className = "android.widget.Button"; n.contentDescription = say(h); n.isEnabled = true; n.isClickable = true; n.isLongClickable = h is Hit.AppHit; n.isFocusable = true; n.isVisibleToUser = isShown
            val at = IntArray(2); getLocationOnScreen(at); val r = Rect(); h.box.roundOut(r); @Suppress("DEPRECATION") n.setBoundsInParent(Rect(r)); n.setBoundsInScreen(Rect((r.left * zoom).toInt() + at[0], (r.top * zoom).toInt() + at[1], (r.right * zoom).toInt() + at[0], (r.bottom * zoom).toInt() + at[1])); n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK); if (h is Hit.AppHit) n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK)
            n.isAccessibilityFocused = focusNode == id; n.addAction(if (focusNode == id) AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS else AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS); return n
        }
        override fun performAction(id: Int, action: Int, args: Bundle?): Boolean {
            val h = nodes.getOrNull(id) ?: return if (id == HOST_VIEW_ID) performAccessibilityAction(action, args) else false
            when (action) { AccessibilityNodeInfo.ACTION_CLICK -> onTap(h); AccessibilityNodeInfo.ACTION_LONG_CLICK -> onHold(h); AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> { focusNode = id; event(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) }; AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> { focusNode = -1; event(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) }; else -> return false }
            return true
        }
        private fun event(id: Int, type: Int) { @Suppress("DEPRECATION") val e = AccessibilityEvent.obtain(type); e.packageName = context.packageName; e.setSource(this@HomeView, id); parent?.requestSendAccessibilityEvent(this@HomeView, e) }
    }
    override fun getAccessibilityNodeProvider() = provider
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(later); run?.cancel(); fader?.cancel(); unhold() }
    companion object { /** How far a page has come when home has faded away behind it. */
        const val GONE = .3f
         private val THREAD = Executors.newSingleThreadExecutor { Thread(it, "wallpaper") } }
}
