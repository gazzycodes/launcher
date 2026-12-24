package com.uruj.launcher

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
import android.view.animation.DecelerateInterpolator
import androidx.compose.ui.graphics.asAndroidPath
import com.uruj.launcher.data.Alerts
import com.uruj.launcher.draw.Reading
import com.uruj.launcher.ui.Glyphs
import com.uruj.launcher.ui.follow
import com.uruj.launcher.ui.Skin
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

/** The camera ring, opened: it grows out of the camera into a card with what is playing and what is next, and goes back on a tap anywhere. */
@SuppressLint("ViewConstructor")
class Island(c: Context, private val k: Skin, private val hole: RectF, face: Typeface?, private val gone: () -> Unit, private val shade: () -> Unit, private val change: () -> Unit = {}, private val sample: Boolean = false, private val open: (Playing) -> Unit = {}) : View(c) {
    private val real = resources.displayMetrics.density; private val d = real; private var out = 0f; private var anim: ValueAnimator? = null; private var play: Playing? = null; private var facts = emptyList<Reading>(); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val away = Runnable { gone() }; private val buttons = ArrayList<Pair<RectF, () -> Unit>>(); private var y0 = 0f; private val way = Path()
    private fun c(x: androidx.compose.ui.graphics.Color) = Color.argb(x.alpha, x.red, x.green, x.blue)
    fun show(pl: Playing?, f: List<Reading>) { play = pl; tall = if (pl != null) 1f else 0f; facts = f; contentDescription = listOfNotNull(pl?.let { "Playing ${it.title} ${it.by}" }, *f.map { "${it.label} ${it.value}${it.unit} ${it.sub}" }.toTypedArray()).joinToString(); go(1f) {}; stay() }
    private var oldTitle = ""; private var oldBy = ""; private var swap = 1f; private var tall = 0f; private var turn: ValueAnimator? = null
    /** Something changed while the card is open. The words change over instead of jumping, and the card makes room. */
    fun update(pl: Playing?) { val was = play; val same = was?.title == pl?.title && was?.by == pl?.by; if (!same && was != null) { oldTitle = was.title; oldBy = was.by }; play = pl; contentDescription = pl?.let { "Playing ${it.title} ${it.by}" } ?: "Nothing is playing"; if (same) return invalidate(); if (pl != null) stay()
        val from = tall; val to = if (pl != null) 1f else 0f; turn?.cancel(); turn = ValueAnimator.ofFloat(0f, 1f).apply { duration = 320; interpolator = DecelerateInterpolator(1.8f); addUpdateListener { swap = it.animatedValue as Float; tall = from + (to - from) * swap; invalidate() }; start() } }
    fun facts(f: List<Reading>) { if (f.map { it.label + it.value + it.sub } != facts.map { it.label + it.value + it.sub }) { facts = f; invalidate() } }
    private fun stay() { if (sample) return; removeCallbacks(away); postDelayed(away, 6000) }
    private var held = false; private val long = Runnable { held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); gone(); change() }
    private fun go(to: Float, then: () -> Unit) { anim?.cancel(); anim = ValueAnimator.ofFloat(out, to).apply { duration = ((if (to > 0) 300 else 200) * k.slow).toLong(); interpolator = DecelerateInterpolator(2.2f); addUpdateListener { out = it.animatedValue as Float; invalidate() }; addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) = then() }); start() } }
    fun leave(done: () -> Unit) { removeCallbacks(away); go(0f, done) }
    private fun card() = RectF(12 * d, 6 * d, width - 12 * d, max(hole.bottom + 8 * d, 40 * d) + (66 + 56 * tall) * d * k.scale)
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (sample) return false; when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { y0 = e.y; held = false; if (card().contains(e.x, e.y)) postDelayed(long, 480) }; MotionEvent.ACTION_MOVE -> if (abs(e.y - y0) > 12 * d) removeCallbacks(long); MotionEvent.ACTION_CANCEL -> removeCallbacks(long); MotionEvent.ACTION_UP -> { removeCallbacks(long); if (held) Unit else if (e.y - y0 > 40 * d) { gone(); shade() } else { val b = buttons.firstOrNull { it.first.contains(e.x, e.y) }; if (b != null) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); b.second(); stay(); postDelayed({ invalidate() }, 250) } else { if (card().contains(e.x, e.y)) play?.let(open); gone() } } } }; return true }
    private fun say(cv: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, room: Float, a: Float = 1f) { if (t.isEmpty() || a <= 0f) return; words.textSize = size * d * k.size; words.color = color; words.alpha = (255 * a * ((out - .55f) / .45f).coerceIn(0f, 1f)).toInt(); val n = words.breakText(t, true, room, null); cv.drawText(if (n < t.length) t.take(max(0, n - 1)).trimEnd() + "…" else t, x, y, words) }
    override fun onDraw(cv: Canvas) {
        if (out <= 0) return; val to = card(); val from = RectF(hole).apply { inset(-5 * d, -5 * d) }; fun mix(a: Float, b: Float): Float { return a + (b - a) * out }
        val b = RectF(mix(from.left, to.left), mix(from.top, to.top), mix(from.right, to.right), mix(from.bottom, to.bottom)); val r = min(b.height() / 2, mix(from.height() / 2, 30 * d))
        if (!sample) { p.color = Color.BLACK; p.alpha = (90 * out).toInt(); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p) }; p.color = c(k.tray); way.reset(); com.uruj.launcher.draw.Outline.add(way, b.left, b.top, b.width(), b.height(), k.q.shape, if (out < .6f) .5 else (r / min(b.width(), b.height())).toDouble()); cv.drawPath(way, p); if (k.lined) { p.style = Paint.Style.STROKE; p.strokeWidth = k.stroke * d; p.color = c(k.soft2); cv.drawPath(way, p); p.style = Paint.Style.FILL }; if (out < .5f) return
        buttons.clear(); cv.save(); cv.clipRect(b); val x = to.left + 20 * d; var y = max(hole.bottom + 8 * d, 40 * d) + 18 * d; val room = to.width() - 40 * d
        play?.let { m -> val bw = 44 * d; val wide = room - 3 * bw - 8 * d; val up = 10 * d; if (swap < 1f) { say(cv, oldTitle, x, y + 4 * d - up * swap, 17f, c(k.ink), wide, 1 - swap * 2); say(cv, oldBy, x, y + 26 * d - up * swap, 14f, c(k.dim), wide, 1 - swap * 2) }; val a = if (swap < 1f) (swap * 2 - 1).coerceIn(0f, 1f) else 1f; say(cv, m.title, x, y + 4 * d + up * (1 - swap), 17f, c(k.ink), wide, a); say(cv, m.by, x, y + 26 * d + up * (1 - swap), 14f, c(k.dim), wide, a)
            listOf(Glyphs.PREV to m::back, (if (m.on) Glyphs.PAUSE else Glyphs.PLAY) to m::toggle, Glyphs.SKIP to m::next).forEachIndexed { i, (g, f) -> val cx = to.right - 16 * d - bw * (2.5f - i); val cy = y + 7 * d; if (i == 1) { p.color = c(k.pop); cv.drawCircle(cx, cy, 20 * d, p) }; cv.save(); cv.translate(cx - 11 * d, cy - 11 * d); cv.scale(d * 22 / 24, d * 22 / 24); line.color = if (i == 1) c(k.onPop) else c(k.ink); cv.drawPath(Glyphs.path(g).asAndroidPath(), line); cv.restore(); buttons += RectF(cx - bw / 2, cy - bw / 2, cx + bw / 2, cy + bw / 2) to { f() } } }; y += 56 * d * tall
        val n = facts.size.coerceAtLeast(1); val w = room / n; facts.forEachIndexed { i, f -> say(cv, f.value + f.unit, x + i * w, y + 4 * d, 17f, c(k.ink), w - 8 * d); say(cv, f.sub.ifEmpty { f.label }, x + i * w, y + 24 * d, 13f, c(k.dim), w - 8 * d) }; cv.restore()
    }
    override fun onDetachedFromWindow() { removeCallbacks(away); removeCallbacks(long); anim?.cancel(); turn?.cancel(); super.onDetachedFromWindow() }
    companion object { /** Three facts that matter in a glance. Whatever isn't allowed or known is left out. */
        fun pick(all: Map<String, Reading>) = listOf("battery", "event", "alarm", "alerts", "storage").mapNotNull { all[it] }.filter { !it.missing && it.value != "None" && it.value != "No events" }.take(3) }
}
