package com.urujlabs.unplain

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.view.animation.DecelerateInterpolator
import androidx.compose.ui.graphics.asAndroidPath
import com.urujlabs.unplain.data.Alerts
import com.urujlabs.unplain.draw.Reading
import com.urujlabs.unplain.ui.Glyphs
import com.urujlabs.unplain.ui.follow
import com.urujlabs.unplain.ui.Skin
import kotlin.math.*

/** What is playing, as the player itself tells Android. Needs the same access as the notification dots. */
class Playing private constructor(private val c: MediaController) {
    val title: String = (c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "").trim(); val by: String = (c.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "").trim()
    /** The cover, small enough to keep. */
    fun cover(): Bitmap? = runCatching { c.metadata?.let { m -> m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) }?.let { b -> val s = min(b.width, b.height); Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s), min(s, 320), min(s, 320), true).let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it } } }.getOrNull()
    val on get() = c.playbackState?.state == PlaybackState.STATE_PLAYING
    fun toggle() { if (on) c.transportControls.pause() else c.transportControls.play() }; fun next() = c.transportControls.skipToNext(); fun back() = c.transportControls.skipToPrevious()
    val pkg: String get() = c.packageName
    /** Opens the player: the page its notification stands for, as Android's own shade does, or the one it names itself, or else simply the app. */
    fun open(desk: Desk): Boolean { val (note, user) = Alerts.player(pkg); return desk.follow(listOfNotNull(note, c.sessionActivity).firstOrNull { android.os.Build.VERSION.SDK_INT < 31 || it.isActivity }, pkg, user) }
    companion object { fun now(x: Context): Playing? { if (!Alerts.allowed(x)) return null; return runCatching { x.service(MediaSessionManager::class.java).getActiveSessions(Alerts.name(x)).filter { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }.maxByOrNull { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) 1 else 0 }?.let { Playing(it) } }.getOrNull() } }
}

/** Keeps up with what is playing for as long as it is watched: another song, a pause from elsewhere, another player, or none any more. */
class Player(private val c: Context, private val changed: (Playing?) -> Unit) {
    private val hand = android.os.Handler(android.os.Looper.getMainLooper()); private val all = ArrayList<MediaController>(); private var on = false; private val m = c.service(MediaSessionManager::class.java)
    // players change song in several small steps, so it waits for them to finish
    private val tell = Runnable { if (on) changed(Playing.now(c)) }; private fun soon() { hand.removeCallbacks(tell); hand.postDelayed(tell, 120) }
    private val each = object : MediaController.Callback() { override fun onMetadataChanged(x: MediaMetadata?) = soon(); override fun onPlaybackStateChanged(x: PlaybackState?) = soon(); override fun onSessionDestroyed() = soon() }
    private val list = MediaSessionManager.OnActiveSessionsChangedListener { l -> hook(l ?: emptyList()); soon() }
    private fun hook(l: List<MediaController>) { all.forEach { it.unregisterCallback(each) }; all.clear(); l.forEach { it.registerCallback(each, hand); all += it } }
    fun start() { if (on || !Alerts.allowed(c)) return; on = true; runCatching { m.addOnActiveSessionsChangedListener(list, Alerts.name(c), hand); hook(m.getActiveSessions(Alerts.name(c))) } }
    fun stop() { if (!on) return; on = false; hand.removeCallbacks(tell); runCatching { m.removeOnActiveSessionsChangedListener(list) }; hook(emptyList()) }
}

/** A part of a view drawn in one go that takes a press of its own. With [stays], what it is on stays open. */
class Press(val box: RectF, val name: String, val stays: Boolean = false, val run: () -> Unit)
/** Says to TalkBack, and to whatever else can't see, what can be pressed on such a view and where. */
class Presses(private val v: View, private val all: () -> List<Press>, private val go: (Press) -> Unit) : AccessibilityNodeProvider() {
    private var at = -1
    override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? { if (id == HOST_VIEW_ID) return AccessibilityNodeInfo.obtain(v).also { n -> v.onInitializeAccessibilityNodeInfo(n); all().indices.forEach { n.addChild(v, it) } }
        val p = all().getOrNull(id) ?: return null; val n = AccessibilityNodeInfo.obtain(v, id); n.setParent(v); n.packageName = v.context.packageName; n.className = "android.widget.Button"; n.contentDescription = p.name; n.isEnabled = true; n.isClickable = true; n.isFocusable = true; n.isVisibleToUser = v.isShown
        val o = IntArray(2); v.getLocationOnScreen(o); val r = Rect(); p.box.roundOut(r); @Suppress("DEPRECATION") n.setBoundsInParent(Rect(r)); r.offset(o[0], o[1]); n.setBoundsInScreen(r); n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK); n.isAccessibilityFocused = at == id; n.addAction(if (at == id) AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS else AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS); return n }
    override fun performAction(id: Int, action: Int, x: android.os.Bundle?): Boolean { if (id == HOST_VIEW_ID) return v.performAccessibilityAction(action, x); val p = all().getOrNull(id) ?: return false
        when (action) { AccessibilityNodeInfo.ACTION_CLICK -> go(p); AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> { at = id; tell(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) }; AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> { at = -1; tell(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) }; else -> return false }; return true }
    @Suppress("DEPRECATION") private fun tell(id: Int, type: Int) { val e = AccessibilityEvent.obtain(type); e.packageName = v.context.packageName; e.setSource(v, id); v.parent?.requestSendAccessibilityEvent(v, e) }
}

/**
 * The camera ring, opened: it grows out of the camera into a card with what is playing, what waits and what is next.
 * Everything on it opens its own thing: the player, the very notification, the battery page, the event, the alarm. A tap beside the card closes it.
 */
@SuppressLint("ViewConstructor")
class Island(c: Context, private val k: Skin, private val hole: RectF, face: Typeface?, private val gone: () -> Unit, private val shade: () -> Unit, private val change: () -> Unit = {}, private val sample: Boolean = false, private val open: (Playing) -> Unit = {}) : View(c) {
    /** An app with something waiting. [sub] is what it says, where that is allowed. */
    class Line(val key: String, val title: String, val sub: String, val n: Int, val pic: Bitmap?, val run: () -> Unit)
    /** One reading, and what it opens. */
    class Fact(val key: String, val r: Reading, val run: () -> Unit = {})
    /** What the card holds besides the player. [more] is how many other apps wait. */
    class Inside(val lines: List<Line>, val more: Int, val facts: List<Fact>) { val high get() = lines.size * 54f + (if (more > 0) 42f else 0f) + (if (facts.isEmpty()) 0f else 58f); val words get() = lines.map { it.key + it.title + it.sub + it.n } + facts.map { it.r.label + it.r.value + it.r.sub } + more.toString() }
    private val d = resources.displayMetrics.density; private val u = d * k.scale; private var out = 0f; private var anim: ValueAnimator? = null; private var play: Playing? = null; private var inside = Inside(emptyList(), 0, emptyList()); private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val away = Runnable { gone() }; private var x0 = 0f; private var y0 = 0f; private val way = Path(); private var down: String? = null
    private fun c(x: androidx.compose.ui.graphics.Color) = Color.argb(x.alpha, x.red, x.green, x.blue)
    private fun told() { contentDescription = (listOf(play?.let { "Playing ${it.title} ${it.by}" } ?: "Nothing is playing") + inside.lines.map { "${it.title}, ${it.n} waiting" } + inside.facts.map { f -> "${f.r.label} ${f.r.value}${f.r.unit} ${f.r.sub}".trim() }).joinToString(); sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) }
    fun show(pl: Playing?, i: Inside) { play = pl; tall = if (pl != null) 1f else 0f; inside = i; high = i.high; told(); go(1f) {}; stay() }
    private var oldTitle = ""; private var oldBy = ""; private var swap = 1f; private var tall = 0f; private var high = 0f; private var turn: ValueAnimator? = null; private var grow: ValueAnimator? = null
    /** Something changed while the card is open. The words change over instead of jumping, and the card makes room. */
    fun update(pl: Playing?) { val was = play; val same = was?.title == pl?.title && was?.by == pl?.by; if (!same && was != null) { oldTitle = was.title; oldBy = was.by }; play = pl; told(); if (same) return invalidate(); if (pl != null) stay()
        val from = tall; val to = if (pl != null) 1f else 0f; turn?.cancel(); turn = ValueAnimator.ofFloat(0f, 1f).apply { duration = 320; interpolator = DecelerateInterpolator(1.8f); addUpdateListener { swap = it.animatedValue as Float; tall = from + (to - from) * swap; invalidate() }; start() } }
    fun fill(i: Inside) { val was = inside; inside = i; if (i.words == was.words) return; told(); if (i.lines.size > was.lines.size) stay(); if (i.high == high) return invalidate(); grow?.cancel(); grow = ValueAnimator.ofFloat(high, i.high).apply { duration = 280; interpolator = DecelerateInterpolator(1.8f); addUpdateListener { high = it.animatedValue as Float; invalidate() }; start() } }
    private fun stay() { if (sample) return; removeCallbacks(away); postDelayed(away, if (inside.lines.isEmpty()) 6000 else 9000) }
    private var held = false; private val long = Runnable { held = true; down = null; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); gone(); change() }
    private fun go(to: Float, then: () -> Unit) { anim?.cancel(); anim = ValueAnimator.ofFloat(out, to).apply { duration = ((if (to > 0) 300 else 200) * k.slow).toLong(); interpolator = DecelerateInterpolator(2.2f); addUpdateListener { out = it.animatedValue as Float; invalidate() }; addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) = then() }); start() } }
    fun leave(done: () -> Unit) { removeCallbacks(away); go(0f, done) }

    // ---- what is where ----
    private val top get() = max(hole.bottom + 8 * d, 40 * d)
    private fun card() = RectF(12 * d, 6 * d, width - 12 * d, top + (12 + 60 * tall + high) * u)
    /** Everything that can be pressed, from top to bottom. The same list is drawn, touched and read out. */
    private fun spots(): List<Press> { val b = card(); val l = b.left + 12 * d; val r = b.right - 12 * d; var y = top + 4 * u; val s = ArrayList<Press>()
        play?.let { m -> val bw = 46 * u; listOf(Triple("Previous song", m::back, 2), Triple(if (m.on) "Pause" else "Play", m::toggle, 1), Triple("Next song", m::next, 0)).forEach { (n, f, i) -> val x = r - bw * (i + 1); s += Press(RectF(x, y + 3 * u, x + bw, y + 49 * u), n, true) { f() } }; s += Press(RectF(l, y, r - bw * 3, y + 54 * u), "Open ${m.title}") { open(m) } }; y += 60 * u * tall
        inside.lines.forEach { x -> s += Press(RectF(l, y, r, y + 48 * u), x.title + (if (x.sub.isEmpty()) "" else ", ${x.sub}") + ", ${x.n} waiting") { x.run() }; y += 54 * u }
        if (inside.more > 0) { s += Press(RectF(l, y, r, y + 36 * u), more()) { shade() }; y += 42 * u }
        val n = inside.facts.size; val g = 6 * u; val w = (r - l - g * (n - 1)) / max(1, n); inside.facts.forEachIndexed { i, f -> s += Press(RectF(l + i * (w + g), y, l + i * (w + g) + w, y + 54 * u), "${f.r.label} ${f.r.value}${f.r.unit} ${f.r.sub}".trim()) { f.run() } }; return s }
    private fun more() = "${inside.more} more ${if (inside.more == 1) "app" else "apps"}"
    private fun press(x: Press) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); x.run(); if (x.stays) { stay(); postDelayed({ told(); invalidate() }, 250) } else gone() }
    private val provider by lazy { Presses(this, ::spots, ::press) }
    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider? = if (sample) null else provider

    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (sample) return false; when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; held = false; down = spots().firstOrNull { it.box.contains(e.x, e.y) }?.name; if (card().contains(e.x, e.y)) { postDelayed(long, 480); removeCallbacks(away) }; invalidate() }
        MotionEvent.ACTION_MOVE -> if (hypot(e.x - x0, e.y - y0) > 12 * d) { removeCallbacks(long); if (down != null) { down = null; invalidate() } }
        MotionEvent.ACTION_CANCEL -> { removeCallbacks(long); down = null; stay(); invalidate() }
        MotionEvent.ACTION_UP -> { removeCallbacks(long); val on = down; down = null; invalidate(); if (held) return true; stay(); if (e.y - y0 > 40 * d) { gone(); shade() } else if (y0 - e.y > 24 * d) gone() else { val s = spots().firstOrNull { it.name == on && it.box.contains(e.x, e.y) }; if (s != null) press(s) else if (!card().contains(e.x, e.y)) gone() } } }; return true }

    // ---- drawing ----
    private fun say(cv: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, room: Float, a: Float = 1f) { if (t.isEmpty() || a <= 0f || room <= 0f) return; words.textSize = size * d * k.size; words.color = color; words.alpha = (Color.alpha(color) * a * ((out - .55f) / .45f).coerceIn(0f, 1f)).toInt(); val n = words.breakText(t, true, room, null); cv.drawText(if (n < t.length) t.take(max(0, n - 1)).trimEnd() + "…" else t, x, y, words) }
    /** The ground of something that can be pressed, in the outline of the look. */
    private fun plate(cv: Canvas, r: RectF, on: Boolean, most: Float = 18f) { way.reset(); com.urujlabs.unplain.draw.Outline.add(way, r.left, r.top, r.width(), r.height(), k.q.shape, (most * d / min(r.width(), r.height())).toDouble()); p.color = c(if (on) k.soft2 else k.soft); p.alpha = (p.alpha * ((out - .5f) * 2).coerceIn(0f, 1f)).toInt(); cv.drawPath(way, p); if (k.lined) { p.style = Paint.Style.STROKE; p.strokeWidth = k.stroke * d; p.color = c(k.soft2); cv.drawPath(way, p); p.style = Paint.Style.FILL } }
    private fun glyph(cv: Canvas, g: String, cx: Float, cy: Float, size: Float, color: Int) { cv.save(); cv.translate(cx - size / 2, cy - size / 2); cv.scale(size / 24, size / 24); line.color = color; cv.drawPath(Glyphs.path(g).asAndroidPath(), line); cv.restore() }
    override fun onDraw(cv: Canvas) {
        if (out <= 0) return; val to = card(); val from = RectF(hole).apply { inset(-5 * d, -5 * d) }; fun mix(a: Float, b: Float): Float { return a + (b - a) * out }
        val b = RectF(mix(from.left, to.left), mix(from.top, to.top), mix(from.right, to.right), mix(from.bottom, to.bottom)); val r = min(b.height() / 2, mix(from.height() / 2, 30 * d))
        if (!sample) { p.color = Color.BLACK; p.alpha = (90 * out).toInt(); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p) }; p.color = c(k.tray); way.reset(); com.urujlabs.unplain.draw.Outline.add(way, b.left, b.top, b.width(), b.height(), k.q.shape, if (out < .6f) .5 else (r / min(b.width(), b.height())).toDouble()); cv.drawPath(way, p); if (k.lined) { p.style = Paint.Style.STROKE; p.strokeWidth = k.stroke * d; p.color = c(k.soft2); cv.drawPath(way, p); p.style = Paint.Style.FILL }; if (out < .5f) return
        cv.save(); cv.clipRect(b); val s = spots(); var i = 0; val ink = c(k.ink); val dim = c(k.dim); fun lit(x: Press) = down == x.name
        play?.let { m -> val name = s[3].box; if (lit(s[3])) plate(cv, name, true); val x = name.left + 8 * d; val y = name.top + 23 * u; val wide = name.width() - 14 * d; val up = 10 * d; if (swap < 1f) { say(cv, oldTitle, x, y - up * swap, 17f, ink, wide, 1 - swap * 2); say(cv, oldBy, x, y + 20 * u - up * swap, 14f, dim, wide, 1 - swap * 2) }; val a = if (swap < 1f) (swap * 2 - 1).coerceIn(0f, 1f) else 1f; say(cv, m.title, x, y + up * (1 - swap), 17f, ink, wide, a); say(cv, m.by, x, y + 20 * u + up * (1 - swap), 14f, dim, wide, a)
            listOf(Glyphs.PREV, if (m.on) Glyphs.PAUSE else Glyphs.PLAY, Glyphs.SKIP).forEachIndexed { n, g -> val o = s[n].box; val cx = o.centerX(); val cy = o.centerY(); if (n == 1 || lit(s[n])) { p.color = c(if (n == 1) k.pop else k.soft2); cv.drawCircle(cx, cy, 20 * u, p) }; glyph(cv, g, cx, cy, 22 * u, if (n == 1) c(k.onPop) else ink) }; i = 4 }
        for (x in inside.lines) { val o = s[i].box; plate(cv, o, lit(s[i])); i++; val z = 32 * u; val px = o.left + 9 * u; val a = ((out - .55f) / .45f).coerceIn(0f, 1f); if (x.pic != null) { p.color = Color.WHITE; p.alpha = (255 * a).toInt(); cv.drawBitmap(x.pic, null, RectF(px, o.centerY() - z / 2, px + z, o.centerY() + z / 2), p) } else glyph(cv, Glyphs.BELL, px + z / 2, o.centerY(), 22 * u, ink)
            val n = if (x.n > 99) "99+" else "${x.n}"; words.textSize = 13 * d * k.size; val w = max(22 * u, words.measureText(n) + 13 * d); val cx = o.right - 26 * u - w; p.color = c(k.pop); p.alpha = (p.alpha * a).toInt(); cv.drawRoundRect(cx, o.centerY() - 11 * u, cx + w, o.centerY() + 11 * u, 11 * u, 11 * u, p); say(cv, n, cx + (w - words.measureText(n)) / 2, o.centerY() + 4.6f * u, 13f, c(k.onPop), w); glyph(cv, Glyphs.NEXT, o.right - 15 * u, o.centerY(), 13 * u, dim)
            val tx = px + z + 11 * u; val room = cx - tx - 8 * d; if (x.sub.isEmpty()) say(cv, x.title, tx, o.centerY() + 6 * u, 16f, ink, room) else { say(cv, x.title, tx, o.centerY() - 3 * u, 15f, ink, room); say(cv, x.sub, tx, o.centerY() + 14.5f * u, 13f, dim, room) } }
        if (inside.more > 0) { val o = s[i].box; plate(cv, o, lit(s[i])); i++; say(cv, more(), o.left + 14 * u, o.centerY() + 5 * u, 14f, ink, o.width() - 44 * u); glyph(cv, Glyphs.DOWN, o.right - 18 * u, o.centerY(), 15 * u, dim) }
        for (f in inside.facts) { val o = s[i].box; plate(cv, o, lit(s[i])); i++; val x = o.left + 11 * u; val room = o.width() - 18 * u; val g = GLYPHS[f.key]; if (g != null) glyph(cv, g, o.right - 14 * u, o.top + 18 * u, 13 * u, dim); say(cv, f.r.value + f.r.unit, x, o.top + 24 * u, 17f, ink, room - (if (g != null) 14 * u else 0f)); say(cv, f.r.sub.ifEmpty { f.r.label }, x, o.top + 43 * u, 13f, dim, room) }; cv.restore()
    }
    override fun onDetachedFromWindow() { removeCallbacks(away); removeCallbacks(long); anim?.cancel(); turn?.cancel(); grow?.cancel(); super.onDetachedFromWindow() }
    companion object { private val GLYPHS = mapOf("battery" to Glyphs.BOLT, "alarm" to Glyphs.CLOCKG, "storage" to Glyphs.SAVE)
        /** Three facts that matter in a glance. Whatever isn't allowed or known is left out. */
        fun pick(all: Map<String, Reading>, n: Int = 3) = listOf("battery", "event", "alarm", "storage").mapNotNull { k -> all[k]?.let { k to it } }.filter { (_, r) -> !r.missing && r.value != "None" && r.value != "No events" }.take(n) }
}
