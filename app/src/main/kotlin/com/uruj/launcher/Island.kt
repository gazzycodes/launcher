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
import com.uruj.launcher.ui.Skin
import kotlin.math.*

/** What is playing, as the player itself tells Android. Needs the same access as the notification dots. */
class Playing private constructor(private val c: MediaController) {
    val title: String = (c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "").trim(); val by: String = (c.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "").trim()
    val on get() = c.playbackState?.state == PlaybackState.STATE_PLAYING
    fun toggle() { if (on) c.transportControls.pause() else c.transportControls.play() }; fun next() = c.transportControls.skipToNext(); fun back() = c.transportControls.skipToPrevious()
    fun open() = runCatching { c.sessionActivity?.send() }.isSuccess
    companion object { fun now(x: Context): Playing? { if (!Alerts.allowed(x)) return null; return runCatching { x.service(MediaSessionManager::class.java).getActiveSessions(Alerts.name(x)).filter { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }.maxByOrNull { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) 1 else 0 }?.let { Playing(it) } }.getOrNull() } }
}

/** The camera ring, opened: it grows out of the camera into a card with what is playing and what is next, and goes back on a tap anywhere. */
@SuppressLint("ViewConstructor")
class Island(c: Context, private val k: Skin, private val hole: RectF, face: Typeface?, private val gone: () -> Unit, private val shade: () -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private var out = 0f; private var anim: ValueAnimator? = null; private var play: Playing? = null; private var facts = emptyList<Reading>(); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face }
    private val away = Runnable { gone() }; private val buttons = ArrayList<Pair<RectF, () -> Unit>>(); private var y0 = 0f
    private fun c(x: androidx.compose.ui.graphics.Color) = Color.argb(x.alpha, x.red, x.green, x.blue)
    fun show(pl: Playing?, f: List<Reading>) { play = pl; facts = f; contentDescription = listOfNotNull(pl?.let { "Playing ${it.title} ${it.by}" }, *f.map { "${it.label} ${it.value}${it.unit} ${it.sub}" }.toTypedArray()).joinToString(); go(1f) {}; stay() }
    private fun stay() { removeCallbacks(away); postDelayed(away, 6000) }
    private fun go(to: Float, then: () -> Unit) { anim?.cancel(); anim = ValueAnimator.ofFloat(out, to).apply { duration = if (to > 0) 300 else 200; interpolator = DecelerateInterpolator(2.2f); addUpdateListener { out = it.animatedValue as Float; invalidate() }; addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) = then() }); start() } }
    fun leave(done: () -> Unit) { removeCallbacks(away); go(0f, done) }
    private fun card() = RectF(12 * d, 6 * d, width - 12 * d, max(hole.bottom + 8 * d, 40 * d) + (if (play != null) 122 else 66) * d)
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> y0 = e.y; MotionEvent.ACTION_UP -> { if (e.y - y0 > 40 * d) { gone(); shade() } else { val b = buttons.firstOrNull { it.first.contains(e.x, e.y) }; if (b != null) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); b.second(); stay(); postDelayed({ invalidate() }, 250) } else { if (card().contains(e.x, e.y) && play?.open() == true) Unit; gone() } } } }; return true }
    private fun say(cv: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, room: Float) { words.textSize = size * d; words.color = color; words.alpha = (255 * ((out - .55f) / .45f).coerceIn(0f, 1f)).toInt(); val n = words.breakText(t, true, room, null); cv.drawText(if (n < t.length) t.take(max(0, n - 1)).trimEnd() + "…" else t, x, y, words) }
    override fun onDraw(cv: Canvas) {
        if (out <= 0) return; val to = card(); val from = RectF(hole).apply { inset(-5 * d, -5 * d) }; fun mix(a: Float, b: Float): Float { return a + (b - a) * out }
        val b = RectF(mix(from.left, to.left), mix(from.top, to.top), mix(from.right, to.right), mix(from.bottom, to.bottom)); val r = min(b.height() / 2, mix(from.height() / 2, 30 * d))
        p.color = Color.BLACK; p.alpha = (90 * out).toInt(); cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p); p.color = c(k.tray); cv.drawRoundRect(b, r, r, p); if (out < .5f) return
        buttons.clear(); cv.save(); cv.clipRect(b); val x = to.left + 20 * d; var y = max(hole.bottom + 8 * d, 40 * d) + 18 * d; val room = to.width() - 40 * d
        play?.let { m -> val bw = 44 * d; say(cv, m.title, x, y + 4 * d, 17f, c(k.ink), room - 3 * bw - 8 * d); say(cv, m.by, x, y + 26 * d, 14f, c(k.dim), room - 3 * bw - 8 * d)
            listOf(Glyphs.PREV to m::back, (if (m.on) Glyphs.PAUSE else Glyphs.PLAY) to m::toggle, Glyphs.SKIP to m::next).forEachIndexed { i, (g, f) -> val cx = to.right - 16 * d - bw * (2.5f - i); val cy = y + 7 * d; if (i == 1) { p.color = c(k.pop); cv.drawCircle(cx, cy, 20 * d, p) }; cv.save(); cv.translate(cx - 11 * d, cy - 11 * d); cv.scale(d * 22 / 24, d * 22 / 24); line.color = if (i == 1) c(k.onPop) else c(k.ink); cv.drawPath(Glyphs.path(g).asAndroidPath(), line); cv.restore(); buttons += RectF(cx - bw / 2, cy - bw / 2, cx + bw / 2, cy + bw / 2) to { f() } }; y += 56 * d }
        val n = facts.size.coerceAtLeast(1); val w = room / n; facts.forEachIndexed { i, f -> say(cv, f.value + f.unit, x + i * w, y + 4 * d, 17f, c(k.ink), w - 8 * d); say(cv, f.sub.ifEmpty { f.label }, x + i * w, y + 24 * d, 13f, c(k.dim), w - 8 * d) }; cv.restore()
    }
    override fun onDetachedFromWindow() { removeCallbacks(away); anim?.cancel(); super.onDetachedFromWindow() }
    companion object { /** Three facts that matter in a glance. Whatever isn't allowed or known is left out. */
        fun pick(all: Map<String, Reading>) = listOf("battery", "event", "alarm", "alerts", "storage").mapNotNull { all[it] }.filter { !it.missing && it.value != "None" && it.value != "No events" }.take(3) }
}
