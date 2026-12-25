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
    /** A part of an app that shows its news: the words themselves (-1), or one of its buttons. */
    class NewsHit(val key: String, val name: String, val act: Int, val label: String, override val box: RectF) : Hit()
    class ClockHit(override val box: RectF) : Hit()
    class WidgetHit(val slot: WidgetSlot, val what: String, override val box: RectF) : Hit()
    /** A widget that is drawn above home, by its number. */
    class BoardHit(val id: Int, override val box: RectF) : Hit()
    class Prompt(override val box: RectF) : Hit()
    class Empty(override val box: RectF) : Hit()
}
/** One state of home, ready to draw. */
class Snap(val q: Derived, val items: List<Item>, val data: Readings, val now: Now, val picks: Map<String, String>, val clockColor: Int?, val photo: Bitmap?, val dim: Int, val lock: Boolean = false, val nudges: Map<String, Nudge> = emptyMap(), val stretch: Map<String, Stretch> = emptyMap(), val trims: Map<String, Trim> = emptyMap(), val cells: Map<String, Cell> = emptyMap(), val boxes: Boolean = true)

/**
 * The home screen itself. Draws once per change and then stops: when nothing moves, nothing is drawn.
 */
@SuppressLint("ViewConstructor")
class HomeView(ctx: Context, type: Type) : View(ctx) {
    var onTap: (Hit) -> Unit = {}; var onHold: (Hit) -> Unit = {}; var onDouble: () -> Unit = {}
    /** Fingers that swipe over home, wherever they start. */
    var swipes: Swipes? = null
    /** An app was dropped on the place of another one, or on a free spot of the grid. */
    var onMove: (String, String, Int) -> Unit = { _, _, _ -> }; var onPlace: (String, Cell) -> Unit = { _, _ -> }; var onGroup: (String, String, Fuse.Offer) -> Unit = { _, _, _ -> }
    /** What would come out if one app were dropped on another. */
    var offers: (String, String) -> List<Fuse.Offer> = { _, _ -> emptyList() }; var onDragStart: () -> Unit = {}; /** Someone tried to move or resize a piece while home is locked. */ var onLocked: (String) -> Unit = {}
    /** An app was dropped at the top, to take it off home. */
    var onRemove: (String) -> Unit = {}
    private val d = resources.displayMetrics.density; private val painter = HomePainter(Pen(type)); private var snap: Snap? = null; private var t = 1f; private var run: ValueAnimator? = null
    private var topPad = 0f; private var botPad = 0f
    /** While editing, every piece gets an outline and a tap picks it. */
    var editing = false; set(v) { if (field != v) { field = v; if (v) tumble.tidy(true); fall(); snap?.let { submit(it, false) }; invalidate() } }
    var picked: String? = null; set(v) { if (field != v) { field = v; reserve(); invalidate() } }
    /** Off while the look is being tried out in the tray's small preview. */
    var live = true; set(v) { if (field != v) { field = v; beat(); fall() } }
    /** Where widgets go that are drawn above home, in dp: on the tidy grid home itself says where, elsewhere [bands] does. */
    var boxes by mutableStateOf<Map<String, Box>>(emptyMap()); private set
    var bands: Map<String, Box> = emptyMap(); set(v) { if (field != v) { field = v; if (editing) { rebuildNodes(); invalidate() } } }

    init { isFocusable = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES; isHapticFeedbackEnabled = true }

    fun pads(top: Float, bottom: Float) { if (top == topPad && bottom == botPad) return; topPad = top; botPad = bottom; snap?.let { submit(it, false) } }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { snap?.let { submit(it, false) } }

    /** The room a look has, in dp. */
    fun room(): Pair<Double, Double> = (width / d).toDouble() to (height / d).toDouble()

    fun submit(s: Snap, animate: Boolean) {
        snap = s; if (width == 0 || height == 0) return
        val (w, h) = room(); val now = trialSize?.let { (k, z) -> s.items.map { if (it.key == k) it.sized(z) else it } } ?: s.items
        val (arr, items) = painter.compose(s.q, now, s.now, s.trims, s.nudges + trial, s.stretch + trialStretch, trialCells ?: s.cells, w, h, topPad.toDouble(), botPad.toDouble()).let { (a, l) -> laid = a; floated(a, l) to l }; boxes = arr.boxes
        val at = if (run?.isRunning == true) t else 1f; run?.cancel(); stale = true; painter.show(Frame(s.q, arr, items, s.now, s.data, s.picks, s.clockColor, s.trims, s.boxes || editing), at); wall(s, animate); rebuildNodes(); beat()
        painter.held?.let { painter.follow(painter.frame!!, it) }; reserve(); tumble.loose?.let { l -> val now2 = pieces(); if (now2 == null || now2.all.map { Triple(it.key, it.x0, it.y0) } != l.all.map { Triple(it.key, it.x0, it.y0) }) { tumble.forget(); onLoose() } }
        if (animate && isShown) { t = 0f; run = ValueAnimator.ofFloat(0f, 1f).apply { duration = s.q.ms.toLong(); interpolator = Spring(s.q.bounce.toFloat()); addUpdateListener { t = it.animatedValue as Float; invalidate() }; start() } } else t = 1f
        invalidate()
    }
    /** How many apps this look shows at once here. */
    fun capacity(): Int { val s = snap ?: return Int.MAX_VALUE; val (w, h) = room(); return if (w == 0.0) Int.MAX_VALUE else Layouts.arrangeWide(s.q, w, h, 60, topPad.toDouble(), botPad.toDouble()).apps.size }

    // ---- seconds: they tick only while someone can see them ----
    private val seconds get() = snap?.q?.seconds == true && snap?.trims?.get("clock")?.off != true
    private val ticker = Runnable { ticking = false; beat() }; private var ticking = false; private var seen = false
    private fun beat() { val on = seconds && isAttachedToWindow && windowVisibility == VISIBLE && isShown && deep < GONE && seen; if (!on) { removeCallbacks(ticker); ticking = false; return }
        val now = System.currentTimeMillis(); val s = if (snap?.now?.past == true) null else ((now / 1000) % 60).toInt(); if (painter.second != s) { painter.second = s; invalidate() }
        if (!ticking) { ticking = true; postDelayed(ticker, 1000 - now % 1000 + 4) } }
    /** Whether home is in front, so that nothing moves for nobody. */
    fun seen(on: Boolean) { if (seen != on) { seen = on; beat(); fall() } }

    // ---- pieces that lie around ----
    /** Called when pieces were let go, have come to rest or are back in their places. */
    var onLoose: () -> Unit = {}
    val tumble = Tumble(ctx, ::pieces, { painter.loose = it; stale = true; invalidate() }) { rebuildNodes(); onLoose() }
    private fun fall() { tumble.seen = seen && live && !editing && deep == 0f && isAttachedToWindow && windowVisibility == VISIBLE }
    private fun pieces(): Loose? { val f = painter.frame ?: return null; val (w, h) = room(); return Loose(w.toFloat(), topPad - 8, (h - botPad - 4).toFloat(), f.arr.apps.mapIndexedNotNull { i, s -> val x = f.items.getOrNull(i) ?: return@mapIndexedNotNull null; val p = if (x.gap || x.away) null else painter.solid(f.q, x, s); if (p == null) null else { val z = if (s.grow > 0 || s.plate == null) 1.0 else ((x.own?.size ?: 32) / 32.0).let { if (s.tile || s.hex) min(it, 1.44) else it }; Loose.Body(x.key, s.x.toFloat() + p.centerX(), s.y.toFloat() + p.centerY(), p.width() * z.toFloat(), p.height() * z.toFloat()) } }) }
    private var grabbed: Loose.Body? = null; private var holdX = 0f; private var holdY = 0f
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); beat(); fall() }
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

    // while an app is dragged, the top of home takes it off
    private var over = false; private val binBox get() = RectF(width / 2f - 84 * d, topPad + 2 * d, width / 2f + 84 * d, topPad + 54 * d)
    private fun inBin(x: Float, y: Float) = y < topPad + 60 * d && abs(x - width / 2f) < 130 * d
    private fun bin(c: Canvas, q: Derived) { if (dragging == null) return; val b = binBox; val fill = if (over) q.accent else q.ink; ep.pathEffect = null; ep.style = Paint.Style.FILL; ep.color = (0xff shl 24) or fill; val z = min(q.shape.r.toFloat(), .5f) * b.height(); c.drawRoundRect(b, z, z, ep); ep.color = (0xff shl 24) or Engine.textOn(fill, q); ep.textSize = 16 * d; ep.typeface = Typeface.DEFAULT_BOLD; ep.textAlign = Paint.Align.CENTER; val m = ep.fontMetrics; c.drawText("Take off home", b.centerX(), b.centerY() - (m.ascent + m.descent) / 2, ep) }
    // one app held over another: what would come out, one after the other for as long as the finger stays
    private var over2: String? = null; private var choice: List<Fuse.Offer> = emptyList(); private var chosen = 0
    /** What would come out if the finger lifted now. */
    val offered: String? get() = if (over2 == null) null else choice.getOrNull(chosen)?.kind
    private val nextChoice: Runnable = Runnable { if (over2 != null && choice.size > 1) { chosen = (chosen + 1) % choice.size; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); announceForAccessibility(choice[chosen].name); invalidate(); again() } }
    private fun again() { postDelayed(nextChoice, 1100) }
    /** Says what [on] would become, or that it can't, and then it is only a place like any other. */
    private fun aim(key: String, on: String?): String? { if (on == over2) return on; removeCallbacks(nextChoice); chosen = 0; choice = if (on == null) emptyList() else offers(key, on); over2 = on.takeIf { choice.isNotEmpty() }; if (choice.size > 1) again(); return over2 }
    private fun bubble(c: Canvas, q: Derived) { val id = over2 ?: return; val o = choice.getOrNull(chosen) ?: return; val r = hits().find { it is Hit.AppHit && it.key == id }?.box ?: return; ep.pathEffect = null; ep.style = Paint.Style.FILL; ep.textAlign = Paint.Align.LEFT; ep.typeface = Typeface.DEFAULT_BOLD; ep.textSize = 17 * d; val w1 = ep.measureText(o.name); ep.typeface = Typeface.DEFAULT; ep.textSize = 13.5f * d; val says = if (choice.size > 1 && chosen == 0) "Let go, or hold for more" else o.says; val bw = min(max(w1, ep.measureText(says)) + 36 * d, width - 16 * d); val bh = (if (choice.size > 1) 68 else 58) * d
        val x = (r.centerX() - bw / 2).coerceIn(8 * d, max(8 * d, width - 8 * d - bw)); val y = (r.top - bh - 34 * d).let { if (it < topPad + 58 * d) min(r.bottom + 40 * d, height - botPad - bh) else it }; val z = min(q.shape.r.toFloat(), .4f) * bh; ep.color = (0xff shl 24) or q.ink; c.drawRoundRect(x, y, x + bw, y + bh, z, z, ep); val on = Engine.textOn(q.ink, q); ep.color = (0xff shl 24) or on; ep.typeface = Typeface.DEFAULT_BOLD; ep.textSize = 17 * d; c.save(); c.clipRect(x, y, x + bw - 8 * d, y + bh); c.drawText(o.name, x + 18 * d, y + 26 * d, ep); ep.typeface = Typeface.DEFAULT; ep.textSize = 13.5f * d; ep.color = (0xb8 shl 24) or on; c.drawText(says, x + 18 * d, y + 45 * d, ep); c.restore()
        if (choice.size > 1) choice.indices.forEach { i -> ep.color = ((if (i == chosen) 0xff else 0x55) shl 24) or on; c.drawCircle(x + 20 * d + i * 11 * d, y + 57 * d, 3 * d, ep) } }
    /** Where something sat before it was picked up, or will land: a soft shape in its place. */
    private fun ghost(c: Canvas, s: Snap) { val r = if (painter.held != null && grid) (trialCells ?: s.cells)[painter.held]?.let { cellBox(it) } else dragging?.let { g -> landing ?: slotOf(g.key)?.let { x -> (x.plate ?: Box(0.0, 0.0, x.w, x.h)).let { px(x.x + it.x, x.y + it.y, it.w, it.h) } } }
        if (r == null) return; val m = (if (grid) 4 else 0) * d
        val k = min(r.width(), r.height()) - 2 * m; ep.pathEffect = null; ep.style = Paint.Style.FILL; ep.color = (0x3a shl 24) or (s.q.ink and 0xffffff); val z = min(s.q.shape.r.toFloat(), .4f) * k; c.drawRoundRect(r.left + m, r.top + m, r.right - m, r.bottom - m, z, z, ep) }
    /** Over the phone's own wallpaper: soft shade behind the clock and the dock, so they can be read on any picture. The middle stays as it is. */
    private fun shade(c: Canvas, s: Snap) { if (s.q.wall != 11 || s.dim <= 0) { shadeKey = ""; return }; val key = "${s.q.bg} ${s.dim} $width $height"; if (key != shadeKey) { shadeKey = key; val rgb = s.q.bg and 0xffffff; fun a(k: Float) = ((s.dim * 2.55f * k).toInt().coerceIn(0, 255) shl 24) or rgb
            shader.shader = android.graphics.LinearGradient(0f, 0f, 0f, height.toFloat(), intArrayOf(a(1f), a(.8f), a(0f), a(0f), a(.8f)), floatArrayOf(0f, .16f, .42f, .74f, 1f), android.graphics.Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shader) }
    private val shader = Paint(); private var shadeKey = ""
    override fun onDraw(c: Canvas) {
        val s = snap ?: return; if (flat != 0) c.drawColor(flat); if (fade < 1) { wallOld?.let { paint.alpha = 255; c.drawBitmap(it, 0f, 0f, paint) } }; wallNow?.let { paint.alpha = (fade * 255).toInt(); c.drawBitmap(it, 0f, 0f, paint) }
        shade(c, s)
        if (deep > 0) { val g = page; val b = g?.blur ?: 0; if (b > 0) wallNow?.let { soft(c, it, b * .45f * d) }; c.drawColor(((deep * veil(s.q) * (1 - (g?.clear ?: 0) * .0085f) * 255).toInt() shl 24) or (g?.back ?: s.q.bg)) }
        if (deep >= GONE) return; ghost(c, s)
        if (deep == 0f && tugX == 0f && tugY == 0f) { if (seconds && t >= 1f && !editing && dragging == null && shaking == null && Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated) { val n = (rest ?: RenderNode("rest").also { rest = it }); if (staler || !n.hasDisplayList() || n.width != width) { n.setPosition(0, 0, width, height); painter.draw(n.beginRecording(), d, 1f, HomePainter.Part.REST); n.endRecording(); staler = false }; c.drawRenderNode(n); painter.draw(c, d, 1f, HomePainter.Part.CLOCK) } else painter.draw(c, d, t); if (editing) outlines(c, s.q); bin(c, s.q); bubble(c, s.q); return }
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
    private var still: RenderNode? = null; private var stale = true; set(v) { field = v; if (v) staler = true }
    /** Everything but the clock, recorded once, so a second that passes costs no more than drawing the clock. */
    private var rest: RenderNode? = null; private var staler = true
    val sunk get() = deep
    private var deep = 0f; private var slideX = 0f; private var slideY = 0f; private var tugX = 0f; private var tugY = 0f; private var ease: ValueAnimator? = null
    /** How far a page has come over home, 0 to 1, and the side it comes from. The wallpaper stays and dims, so it is one surface all along. */
    fun sink(at: Float, from: Char) { if (at == deep) return; deep = at; slideX = when (from) { 'l' -> -1f; 'r' -> 1f; else -> 0f }; slideY = when (from) { 'u' -> -1f; 'd' -> 1f; else -> 0f }; if (seconds) beat(); fall(); invalidate() }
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
        val col = (0xff shl 24) or (if (Engine.contrast(q.accent, q.bg) > 2) q.accent else q.ink)
        if (grid && snap?.lock != true) { ep.color = (0x66 shl 24) or (q.ink and 0xffffff); ep.style = Paint.Style.STROKE; ep.pathEffect = null; ep.strokeWidth = 1.6f * d; val r = 5 * d; for (x in open()) { val b = cellBox(x); c.drawLine(b.centerX() - r, b.centerY(), b.centerX() + r, b.centerY(), ep); c.drawLine(b.centerX(), b.centerY() - r, b.centerX(), b.centerY() + r, ep) } }
        for (h in hits()) { val id = idOf(h); val on = id == picked; val app = h is Hit.AppHit; ep.color = col; ep.style = Paint.Style.STROKE; ep.strokeWidth = (if (on) 3f else 1.3f) * d; ep.pathEffect = if (on) null else dash; val o = (if (grid) -1f else if (app) 2f else 5f) * d; val r = RectF(h.box).apply { inset(-o, -o); intersect(2f, 2f, width() + left, this@HomeView.height - 2f) }; c.drawRoundRect(r, 8 * d, 8 * d, ep); if (!on) { ep.style = Paint.Style.FILL; ep.pathEffect = null; c.drawCircle(r.right - 2 * d, r.top + 2 * d, (if (app) 4f else 6f) * d, ep) } }
        // the picked piece has grips on its right and lower edge, and one in the corner for both
        val h = hits().find { idOf(it) == picked && sizable(it) && snap?.lock != true } ?: return; val z = 1 / zoom; val l = min(34 * d * z, min(h.box.width(), h.box.height()) * .5f); val w = 6 * d * z; fun grip(x: Float, y: Float, a: Float, b: Float) { ep.pathEffect = null; ep.style = Paint.Style.FILL; ep.color = (0xff shl 24) or q.bg; val e = 2 * d * z; c.drawRoundRect(x - a / 2 - e, y - b / 2 - e, x + a / 2 + e, y + b / 2 + e, w, w, ep); ep.color = col; c.drawRoundRect(x - a / 2, y - b / 2, x + a / 2, y + b / 2, w, w, ep) }
        val r = h.box; if (sizable(h)) { grip(r.right, r.centerY(), w, l); grip(r.centerX(), r.bottom, l, w) }; ep.pathEffect = null; ep.style = Paint.Style.FILL; ep.color = (0xff shl 24) or q.bg; c.drawCircle(r.right, r.bottom, 9 * d * z, ep); ep.color = col; c.drawCircle(r.right, r.bottom, 7 * d * z, ep)
    }
    /** The middle of the clock on the real screen, also while home is drawn smaller. */
    fun clockAt(): Pair<Float, Float> { val at = IntArray(2); getLocationOnScreen(at); val r = hits().firstOrNull { it is Hit.ClockHit }?.box ?: RectF(0f, 0f, width.toFloat(), height * .3f); return at[0] + r.centerX() * zoom to at[1] + r.centerY() * zoom }
    fun idOf(h: Hit) = when (h) { is Hit.AppHit -> h.key; is Hit.NewsHit -> h.key; is Hit.ClockHit -> "clock"; is Hit.WidgetHit -> h.slot.type + h.slot.kind; is Hit.BoardHit -> Grid.board(h.id); is Hit.Prompt -> "prompt"; is Hit.Empty -> "wall" }

    // ---- what is where ----
    private fun px(x: Double, y: Double, w: Double, h: Double) = RectF((x * d).toFloat(), (y * d).toFloat(), ((x + w) * d).toFloat(), ((y + h) * d).toFloat())
    /** An app's own size counts: a large icon can be pressed all over. */
    private fun around(i: Item, s: Slot): RectF { val b = placed(i, s); val o = painter.loose?.get(i.key) ?: return b; val r = painter.frame?.let { painter.solid(it.q, i, s) }?.let { p -> px(s.x + p.left, s.y + p.top, p.width().toDouble(), p.height().toDouble()) } ?: b; val z = (if (s.grow > 0 || s.plate == null) 1f else (i.own?.size ?: 32) / 32f); val k = abs(cos(o[2])); val m = abs(sin(o[2])); val w = (r.width() * k + r.height() * m) * z / 2; val h = (r.width() * m + r.height() * k) * z / 2; val x = r.centerX() + o[0] * d; val y = r.centerY() + o[1] * d; return RectF(x - w, y - h, x + w, y + h) }
    private fun placed(i: Item, s: Slot): RectF { val z = (i.own?.size ?: 32) / 32f; val p = s.plate; val b = px(s.x, s.y, s.w, s.h); if (z <= 1f || p == null || s.band) return b; val r = px(s.x + p.x, s.y + p.y, p.w, p.h); r.inset(-r.width() * (z - 1) / 2, -r.height() * (z - 1) / 2); r.union(b); return r }
    fun hits(): List<Hit> { val f = painter.frame ?: return emptyList(); return f.arr.apps.mapIndexedNotNull { i, s -> f.items.getOrNull(i)?.takeIf { !it.gap || f.boxes }?.let { Hit.AppHit(it.key, it.name, around(it, s)) } } + (if (editing) emptyList() else f.arr.apps.flatMapIndexed { i, s -> f.items.getOrNull(i)?.let { told(f, it, s) } ?: emptyList() }) + (if (f.arr.clock.off) emptyList() else listOf(Hit.ClockHit(f.arr.clock.run { px(x, y, w, h) }))) + f.arr.widgets.map { w -> if (w.type == "prompt") Hit.Prompt(px(w.x, w.y, w.w, w.h)) else Hit.WidgetHit(w, f.shows(w), px(w.x, w.y, w.w, w.h)) } +
        if (!editing) emptyList() else (if (grid) f.arr.boxes else bands).map { (k, b) -> Hit.BoardHit(k.removePrefix(Grid.BOARD).toInt(), px(b.x, b.y, b.w, b.h)) } }
    private fun told(f: Frame, i: Item, s: Slot): List<Hit> { val n = i.news; if (n == null || s.grow == Grow.NONE || painter.loose?.containsKey(i.key) == true) return emptyList(); val r = i.room(f.q, s.w, s.h) ?: return emptyList(); val b = r.words.let { w -> val p = r.picture; if (p == null) w else Box(p.x, min(p.y, w.y), w.x + w.w - p.x, max(p.h, w.h)) }
        return listOf(Hit.NewsHit(i.key, i.name, -1, "${i.name}: ${n.said}", px(s.x + b.x, s.y + b.y, b.w, b.h))) + r.acts.mapIndexed { k, a -> val at = if (n.kind == Grow.SONG) songAct(k, r.acts.size) else k; Hit.NewsHit(i.key, i.name, at, "${n.acts.getOrElse(at) { "" }}, ${i.name}", px(s.x + a.x, s.y + a.y, a.w, a.h)) } }
    fun find(x: Float, y: Float): Hit {
        val all = hits(); val slop = 9 * d
        all.filter { it.box.contains(x, y) }.minByOrNull { it.box.width() * it.box.height() }?.let { return it }
        return all.filter { it is Hit.AppHit || it is Hit.WidgetHit || it is Hit.BoardHit }.map { it to hypot(max(0f, max(it.box.left - x, x - it.box.right)), max(0f, max(it.box.top - y, y - it.box.bottom))) }.filter { it.second < slop }.minByOrNull { it.second }?.first ?: Hit.Empty(RectF(x, y, x, y))
    }

    // ---- moving pieces while editing ----
    /** Called when a piece was moved and let go. */
    var onNudge: (String, Nudge) -> Unit = { _, _ -> }
    private var trial: Map<String, Nudge> = emptyMap(); private var moving: String? = null; private var movingFrom = Nudge(0, 0)
    private fun nudgeKey(id: String) = "${snap?.q?.layout}/$id"
    /** This touch wanted to move something on a locked home, so it does nothing more. */
    private var refused = false; private var shaking: ValueAnimator? = null
    /** An app shakes its head: it stays where it is. */
    private fun nope(key: String?) { performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS); if (key == null) return; shaking?.cancel(); shaking = ValueAnimator.ofFloat(0f, 1f).apply { duration = 380; addUpdateListener { val k = it.animatedValue as Float; painter.lift = key; painter.liftX = 7 * kotlin.math.sin(k * 6 * Math.PI).toFloat() * (1 - k); invalidate() }
        addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { shaking = null; if (dragging == null) { painter.lift = null; painter.liftX = 0f; stale = true; staler = true; invalidate() } } }); start() } }
    private fun startMoving(h: Hit?): Boolean { if (h == null || h is Hit.Empty || (h is Hit.BoardHit && !grid)) return false; val id = idOf(h); if (snap?.lock == true) { refused = true; nope((h as? Hit.AppHit)?.key); onLocked(id); return true }; moving = id; movingFrom = snap?.nudges?.get(nudgeKey(id)) ?: Nudge(0, 0); picked = id; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); parent?.requestDisallowInterceptTouchEvent(true); return true }
    private fun moveTo(dx: Float, dy: Float) { val id = moving ?: return; val s = snap ?: return
        if (grid) { val c = s.cells[id] ?: return; val b = cellBox(c); val (w, h) = room(); float = RectF(b).apply { offset(dx, dy) }; painter.held = id; val n = Grid.at(((b.left + dx) / d).toDouble(), ((b.top + dy) / d).toDouble(), w, h, topPad.toDouble(), botPad.toDouble(), s.q.cols, s.q.rows, c.w, c.h); if (n == (trialCells ?: s.cells)[id]) return follow(); trialCells = Grid.put(s.cells, id, n, s.q.cols, s.q.rows) ?: trialCells; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); submit(s, true); return }
        trial = mapOf(nudgeKey(id) to Nudge(movingFrom.x + (dx * 1000 / width).roundToInt(), movingFrom.y + (dy * 1000 / height).roundToInt())); submit(s, false) }
    private fun stopMoving(keep: Boolean) { val id = moving ?: return; val n = trial[nudgeKey(id)]; val c = trialCells?.get(id); moving = null; float = null; painter.held = null; trialCells = null; trial = emptyMap(); if (keep && c != null) onPlace(id, c) else if (keep && n != null) onNudge(id, n) else snap?.let { submit(it, !keep) } }

    // ---- the tidy grid ----
    private val grid get() = snap?.q?.layout == Grid.LAYOUT
    /** The piece under the finger on the grid, as large and as far as the finger says, whatever spots it will take in the end. */
    private var float: RectF? = null; private var laid: Arrangement? = null
    private fun floated(a: Arrangement, l: List<Item>): Arrangement { val f = float ?: return a; val id = painter.held ?: return a; val s = snap ?: return a; if (!grid) return a; val b = Box((f.left / d).toDouble(), (f.top / d).toDouble(), (f.width() / d).toDouble(), (f.height() / d).toDouble())
        if (id == "clock") return Arrangement(a.clock.copy(x = b.x + 6, y = b.y + 6, w = b.w - 12, h = b.h - 12), a.widgets, a.apps, a.deco, a.boxes)
        if (id.startsWith(Grid.BOARD)) return Arrangement(a.clock, a.widgets, a.apps, a.deco, a.boxes + (id to Box(b.x + 4, b.y + 4, max(20.0, b.w - 8), max(20.0, b.h - 8))))
        val i = l.indexOfFirst { it.key == id }; val c = s.cells[id]; if (i < 0 || c == null) return a; val one = cellBox(Cell(c.x, c.y)); val (w, h) = room(); val big = f.width() > one.width() * 1.12f || f.height() > one.height() * 1.12f
        val slot = if (big) Grid.tile(s.q, b.x + 4, b.y + 4, b.w - 8, b.h - 8) else Grid.slot(s.q, Cell(0, 0), w, h, topPad.toDouble(), botPad.toDouble(), s.q.cols, s.q.rows).copy(x = b.x, y = b.y); return Arrangement(a.clock, a.widgets, a.apps.toMutableList().also { it[i] = slot }, a.deco, a.boxes) }
    /** Moves only the piece under the finger; everything else goes on as it was. */
    private fun follow() { val f = painter.frame ?: return; val id = painter.held ?: return; val a = floated(laid ?: return, f.items); boxes = a.boxes; painter.follow(Frame(f.q, a, f.items, f.now, f.data, f.picks, f.clockColor, f.trims, f.boxes), id); stale = true; invalidate() }
    /** Keeps the phone's back swipe away from the grips while one is on screen. */
    private fun reserve() { if (Build.VERSION.SDK_INT < 29) return; val h = if (editing && zoom > .9f) hits().find { idOf(it) == picked && sizable(it) } else null; systemGestureExclusionRects = if (h == null) emptyList() else { val g = (30 * d).toInt(); val b = h.box; listOf(Rect(b.right.toInt() - g, b.centerY().toInt() - g, b.right.toInt() + g, b.centerY().toInt() + g), Rect(b.right.toInt() - g, b.bottom.toInt() - g, b.right.toInt() + g, b.bottom.toInt() + g)) } }
    private var trialCells: Map<String, Cell>? = null; private var landing: RectF? = null
    private fun cellBox(c: Cell): RectF { val (w, h) = room(); val q = snap!!.q; return Grid.box(c, w, h, topPad.toDouble(), botPad.toDouble(), q.cols, q.rows).let { px(it.x, it.y, it.w, it.h) } }
    /** Spots with nothing on them. */
    private fun open(): List<Cell> { val s = snap ?: return emptyList(); val m = trialCells ?: s.cells; return (0 until s.q.cols * s.q.rows).map { Cell(it % s.q.cols, it / s.q.cols) }.filter { c -> m.values.none { it.hits(c) } } }
    /** The free spot under a point of the view, if there is one. */
    fun spot(x: Float, y: Float): Cell? = if (!grid || snap == null) null else open().find { cellBox(it).contains(x, y) }

    // ---- making pieces larger and smaller by their edges ----
    /** A piece has a new size: in spots on the grid, for a round or square icon in hundredths of its look's size, for anything else in hundredths of its width and height. */
    var onSize: (String, Int, Int) -> Unit = { _, _, _ -> }; var onStretch: (String, Stretch) -> Unit = { _, _ -> }; var onIcon: (String, Int) -> Unit = { _, _ -> }
    private var sizing: String? = null; private var wide = false; private var tall = false; private var trialStretch: Map<String, Stretch> = emptyMap(); private var trialSize: Pair<String, Int>? = null; private var from = RectF(); private var whole = false; private var base: Slot? = null
    /** The free icon that a piece is in this look, if it is one, however it was pulled. */
    private fun plain(id: String): Slot? { val s = snap ?: return null; val i = painter.frame?.items?.indexOfFirst { it.key == id } ?: return null; val (w, h) = room(); return Layouts.arrangeWide(s.q, w, h, s.items.size, topPad.toDouble(), botPad.toDouble()).apps.getOrNull(i)?.takeIf { !it.tile && !it.hex && !it.band && it.plate != null } }
    private fun slotOf(id: String): Slot? = painter.frame?.let { f -> f.items.indexOfFirst { it.key == id }.takeIf { it >= 0 }?.let { f.arr.apps.getOrNull(it) } }
    /** An icon on its own keeps its proportions; tiles, widgets and the clock don't have to. */
    private fun uniform(h: Hit) = h is Hit.AppHit && !grid && slotOf(h.key).let { it != null && !it.tile && !it.hex }
    /** Whether an app is a tile with room for its news. */
    fun roomy(id: String): Boolean = slotOf(id)?.let { it.tile && Grow.level(it.w, it.h) > 0 } == true
    fun sizable(h: Hit) = h !is Hit.Empty && (grid || (h !is Hit.BoardHit && (h !is Hit.AppHit || slotOf(h.key).let { it?.plate != null && !it.band && painter.frame?.items?.find { i -> i.key == h.key }?.gap != true })))
    private fun startSizing(x: Float, y: Float): Boolean { if (snap?.lock == true) return false; val h = hits().find { idOf(it) == picked && sizable(it) } ?: return false; val r = h.box; val near = 24 * d / zoom; if (x < r.left - near || y < r.top - near || x > r.right + near || y > r.bottom + near) return false; val right = abs(x - r.right) < near; val low = abs(y - r.bottom) < near; val one = uniform(h)
        // over a neighbour only its nearest rim belongs to the grip
        val other = down?.takeIf { it !is Hit.Empty && idOf(it) != picked }; if (other != null && max(x - r.right, y - r.bottom) > near * .4f) return false
        // a small piece still has a middle to take hold of for moving
        val inner = min(near, min(r.width(), r.height()) * .3f); if (!(right && x > r.right - inner) && !(low && y > r.bottom - inner)) return false; whole = one && right && low; base = if (h is Hit.AppHit && !grid) plain(h.key) else null
        sizing = idOf(h); wide = right && x > r.right - inner; tall = low && y > r.bottom - inner; if (whole) { wide = true; tall = true }; from = RectF(r); parent?.requestDisallowInterceptTouchEvent(true); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); return true }
    private fun sizeTo(dx: Float, dy: Float) { val id = sizing ?: return; val s = snap ?: return
        if (grid) { val c = s.cells[id] ?: return; val b = cellBox(c); val w = if (wide) ((b.width() + dx) / (b.width() / c.w)).roundToInt().coerceAtLeast(1) else c.w; val h = if (tall) ((b.height() + dy) / (b.height() / c.h)).roundToInt().coerceAtLeast(1) else c.h; val one = cellBox(Cell(c.x, c.y)); float = RectF(b.left, b.top, if (wide) (b.right + dx).coerceIn(b.left + one.width() * .8f, width - 6 * d) else b.right, if (tall) (b.bottom + dy).coerceIn(b.top + one.height() * .8f, height - botPad * .6f) else b.bottom); painter.held = id; val n = Grid.size(s.cells, id, w, h, s.q.cols, s.q.rows); if (n[id] == (trialCells ?: s.cells)[id]) return follow(); trialCells = n; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); submit(s, true); return }
        val item = s.items.find { it.key == id }; if (item != null && whole) { val z = item.own?.size ?: 32; val n = (z * (1 + max(dx, dy) * 2 / from.width())).roundToInt().coerceIn(ICON); if (n == trialSize?.second) return; trialSize = id to n; painter.held = id; submit(s, true); return }
        // a free icon that is pulled one way turns into a tile. It grows from its middle, and near its old size it is an icon again
        base?.let { b -> val p = b.plate!!; val z = Stretch(((from.width() + (if (wide) 2 * dx else 0f)) / d / p.w * 100).roundToInt(), ((from.height() + (if (tall) 2 * dy else 0f)) / d / p.h * 100).roundToInt(), true).safe(); trialStretch = mapOf(nudgeKey(id) to if (z.w in 80..125 && z.h in 80..125) Stretch() else roomFor(id, z)); painter.held = id; submit(s, true); return }
        val was = s.stretch[nudgeKey(id)] ?: Stretch(); val f = painter.frame!!.arr; val mid = if (id == "clock") f.clock.align == 'm' && f.clock.panel == null else f.widgets.find { it.type + it.kind == id }?.align == 'm'; val kx = if (mid) 2f else 1f
        trialStretch = mapOf(nudgeKey(id) to roomFor(id, Stretch(if (wide) (was.w * (1 + dx * kx / from.width())).roundToInt() else was.w, if (tall) (was.h * (1 + dy / from.height())).roundToInt() else was.h, true).safe())); painter.held = id; submit(s, true) }
    /** As large as [want], or as large as the others leave room for. */
    private fun roomFor(id: String, want: Stretch): Stretch { val s = snap ?: return want; val (w, h) = room(); val k = nudgeKey(id); val last = trialStretch[k] ?: s.stretch[k] ?: Stretch(push = true)
        fun full(z: Stretch) = painter.compose(s.q, s.items, s.now, s.trims, s.nudges, s.stretch + (k to z), s.cells, w, h, topPad.toDouble(), botPad.toDouble()).first.crowded
        if (!full(want) || full(last)) return want; var best = last; var lo = 0f; var hi = 1f; repeat(5) { val m = (lo + hi) / 2; val z = Stretch((last.w + (want.w - last.w) * m).roundToInt(), (last.h + (want.h - last.h) * m).roundToInt(), true); if (full(z)) hi = m else { lo = m; best = z } }; return best }
    private fun stopSizing(keep: Boolean) { val id = sizing ?: return; sizing = null; float = null; painter.held = null; val c = trialCells?.get(id); val z = trialSize?.second; val st = trialStretch[nudgeKey(id)]; trialCells = null; trialSize = null; trialStretch = emptyMap(); if (keep && c != null) onSize(id, c.w, c.h) else if (keep && z != null) onIcon(id, z) else if (keep && st != null) onStretch(id, st) else snap?.let { submit(it, true) } }

    // ---- fingers ----
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop; private var x0 = 0f; private var y0 = 0f; private var down: Hit? = null; private var moved = false; private var held = false; private var dragging: Hit.AppHit? = null; private var lastTap = 0L; private var swiped = false; private var track: VelocityTracker = VelocityTracker.obtain()
    // when the phone was busy, touches may still be waiting behind this. They get a moment to arrive, so a quick swipe never turns into a long press
    private val hold = Runnable { postDelayed(sure, 32) }; private fun unhold() { removeCallbacks(hold); removeCallbacks(sure) }
    private val sure = Runnable { val h = (down ?: return@Runnable).let { if (it is Hit.NewsHit) Hit.AppHit(it.key, it.name, it.box) else it }; down = h; if (moved || editing) return@Runnable; held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); onHold(h) }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        // a page opened under the finger: whatever it was doing here ends
        if (!live) { if (e.actionMasked != MotionEvent.ACTION_DOWN) cancelled(); return false }; if (e.actionMasked == MotionEvent.ACTION_DOWN) track.clear(); track.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { if (tumble.loose != null || tumble.shakes) tumble.near(); x0 = e.x; y0 = e.y; moved = false; held = false; swiped = false; refused = false; down = find(e.x, e.y); if (editing && startSizing(e.x, e.y)) return true; postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_POINTER_DOWN -> { unhold(); moved = true }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0; val dy = e.y - y0; val g = dragging; if (refused) return true
                if (sizing != null) { if (moved || hypot(dx, dy) > slop / 2) { moved = true; sizeTo(dx, dy) }; return true }
                if (moving != null) { moveTo(dx, dy); return true }
                grabbed?.let { tumble.pull(it, holdX + dx / d, holdY + dy / d); return true }
                if (g != null) { painter.liftX = dx / d; painter.liftY = dy / d; val on = inBin(e.x, e.y); if (on != over) { over = on; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }; val at = if (on) -1 to null else target(g, e.x, e.y); val key = aim(g.key, at.second); painter.over = key; landing = if (grid && !on && key == null) landAt(g, e.x, e.y)?.let { cellBox(it) } else null; invalidate(); return true }
                if (swiped) { swipes?.move(dx, dy); return true }
                if (hypot(dx, dy) > slop) {
                    val first = !moved; moved = true; unhold(); val h = down; if (editing && first && e.pointerCount == 1 && startMoving(h)) return true
                    val b = if (held && h is Hit.AppHit) tumble.body(h.key) else null; if (b != null) { grabbed = b; holdX = b.x; holdY = b.y; tumble.grab(b); onDragStart(); parent?.requestDisallowInterceptTouchEvent(true) }
                    else if (held && h is Hit.AppHit && tumble.loose == null && !h.key.startsWith(HomeState.GAP) && snap?.lock == true) { refused = true; nope(h.key); onLocked(h.key) }
                    else if (held && h is Hit.AppHit && tumble.loose == null && !h.key.startsWith(HomeState.GAP)) { dragging = h; painter.lift = h.key; onDragStart(); parent?.requestDisallowInterceptTouchEvent(true); invalidate() }
                    else if (!held && !swiped && !editing && e.pointerCount == 1) { swiped = true; swipes?.start(way(dx, dy)) }
                }
            }
            MotionEvent.ACTION_UP -> { unhold(); val g = dragging; val h = down; down = null
                if (sizing != null) { val still = !moved && h != null && h !is Hit.Empty && idOf(h) != picked; stopSizing(moved); if (still) onTap(h!!) } else if (moving != null) stopMoving(true) else if (grabbed != null) { track.computeCurrentVelocity(1000); tumble.toss(grabbed!!, track.xVelocity / d, track.yVelocity / d); grabbed = null } else if (g != null && inBin(e.x, e.y)) { endDrag(); onRemove(g.key) } else if (g != null) { val (i, _) = target(g, e.x, e.y); val on = over2; val pick = choice.getOrNull(chosen); val cell = if (grid) landAt(g, e.x, e.y) else null; val other = painter.frame?.items?.getOrNull(i)?.key; endDrag(); if (on != null && pick != null) onGroup(g.key, on, pick) else if (cell != null) onPlace(g.key, cell) else if (!grid && other != null && other != g.key) onMove(g.key, other, i) }
                else if (swiped) { track.computeCurrentVelocity(1000); swipes?.end(track.xVelocity, track.yVelocity) } else if (!moved && !held && h != null) { val now = e.eventTime; val open = !editing && (h is Hit.Empty || h is Hit.ClockHit); if (open && now - lastTap < ViewConfiguration.getDoubleTapTimeout()) { lastTap = 0; removeCallbacks(later); onDouble() } else { lastTap = if (open) now else 0; playSoundEffect(SoundEffectConstants.CLICK); if (open && h is Hit.ClockHit) { clockAt = h; removeCallbacks(later); postDelayed(later, ViewConfiguration.getDoubleTapTimeout().toLong()) } else onTap(h) } } }
            MotionEvent.ACTION_CANCEL -> cancelled()
        }
        return true
    }
    private fun cancelled() { unhold(); down = null; grabbed?.let { tumble.toss(it, 0f, 0f) }; grabbed = null; if (swiped) { swiped = false; swipes?.end(0f, 0f) }; stopSizing(false); stopMoving(false); if (dragging != null) endDrag() }
    // the clock waits a moment for a second tap, because in some looks it covers nearly all of home
    private var clockAt: Hit? = null; private val later = Runnable { clockAt?.let { onTap(it) } }
    private fun endDrag() { dragging = null; over = false; aim("", null); landing = null; painter.lift = null; painter.over = null; painter.liftX = 0f; painter.liftY = 0f; invalidate() }
    /** The spot of the grid that a dragged app is over. */
    private fun landAt(g: Hit.AppHit, x: Float, y: Float): Cell? { val s = snap ?: return null; val c = s.cells[g.key] ?: return null; val b = cellBox(c); val (w, h) = room(); return Grid.at(((b.left + x - x0) / d).toDouble(), ((b.top + y - y0) / d).toDouble(), w, h, topPad.toDouble(), botPad.toDouble(), s.q.cols, s.q.rows, c.w, c.h) }
    /** Where a dragged app would land: a place in the order, or the app it would join. */
    private fun target(g: Hit.AppHit, x: Float, y: Float): Pair<Int, String?> {
        val f = painter.frame; val all = f?.arr?.apps.orEmpty().mapIndexedNotNull { i, s -> f?.items?.getOrNull(i)?.let { Hit.AppHit(it.key, it.name, px(s.x, s.y, s.w, s.h)) } }; val i = all.indices.minByOrNull { hypot(all[it].box.centerX() - x, all[it].box.centerY() - y) } ?: return -1 to null; val h = all[i]; if (h.key == g.key) return i to null
        val near = if ((snap?.q?.layout ?: -1) in intArrayOf(0, 3, 10)) abs(h.box.centerY() - y) < h.box.height() * .22f else hypot(h.box.centerX() - x, h.box.centerY() - y) < min(h.box.width(), h.box.height()) * .34f
        return if (near && !g.key.startsWith(HomeState.FOLDER) && !h.key.startsWith(HomeState.GAP)) i to h.key else i to null
    }

    // ---- screen readers and tests: every piece is a real, named, pressable thing ----
    /** Whether a piece sits in the lower half, where a card at the bottom would cover it. */
    fun low(id: String) = hits().find { idOf(it) == id }?.let { it.box.centerY() > height * .5f } == true
    private val zoom get() = (parent as? View)?.scaleX ?: 1f
    private var nodes: List<Hit> = emptyList(); private var focusNode = -1
    private fun rebuildNodes() { nodes = hits(); sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) }
    private fun say(h: Hit): String { val f = painter.frame ?: return ""; return when (h) { is Hit.BoardHit -> "Widget"; is Hit.NewsHit -> h.label; is Hit.AppHit -> { val i = f.items.find { it.key == h.key }; if (i?.gap == true) return "Add an app here"; if (i?.away == true) return "An app that is away right now"; h.name + (if (i?.badge != null) ", " + Item.waiting(i.badge) else "") + (if (i?.resting == true) ", not used lately" else "") + (if (i?.frozen == true) ", frozen" else "") }; is Hit.ClockHit -> "${f.now.hour}:${f.now.mm}"; is Hit.Prompt -> "Type an app or a command"; is Hit.Empty -> ""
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
            when (action) { AccessibilityNodeInfo.ACTION_CLICK -> onTap(h); AccessibilityNodeInfo.ACTION_LONG_CLICK -> onHold(if (h is Hit.NewsHit) Hit.AppHit(h.key, h.name, h.box) else h); AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> { focusNode = id; event(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) }; AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> { focusNode = -1; event(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) }; else -> return false }
            return true
        }
        private fun event(id: Int, type: Int) { @Suppress("DEPRECATION") val e = AccessibilityEvent.obtain(type); e.packageName = context.packageName; e.setSource(this@HomeView, id); parent?.requestSendAccessibilityEvent(this@HomeView, e) }
    }
    override fun getAccessibilityNodeProvider() = provider
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(later); removeCallbacks(ticker); ticking = false; run?.cancel(); fader?.cancel(); unhold(); tumble.seen = false }
    companion object { /** How far a page has come when home has faded away behind it. */
        const val GONE = .3f
        /** How small and how large one icon can be; 32 is as the look has it. */
        val ICON = 16..112
         private val THREAD = Executors.newSingleThreadExecutor { Thread(it, "wallpaper") } }
}
