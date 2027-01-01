package com.urujlabs.unplain.draw

import android.graphics.*
import android.os.Build
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.Prefs
import kotlin.math.*

/**
 * Lights along the edges of the screen, in the ways they can look. The same drawing is used over apps, on the dark screen and in settings.
 * It is one band round the screen whose every spot has its own strength, so a light can run, breathe or fill up.
 */
class Lights(private val d: Float) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var kind = GLOW; private var where = 0; private var one = 0; private var two = 0; private var fat = 1f; private var calm = 0
    private var w = 0f; private var h = 0f; private var n = 0; private var xs = FloatArray(0); private var ys = FloatArray(0); private var made = ""; private var rows = FloatArray(0); private var bright = FloatArray(0)
    private var at = FloatArray(0); private var ink = IntArray(0); private var shade = IntArray(0); private var power = FloatArray(0); private var tones = IntArray(0); private val quads = HashMap<String, ShortArray>()
    fun look(q: Derived, s: Prefs, app: Int? = null) { kind = if (s.lightKind == AUTO) of(q) else s.lightKind; where = s.lightWhere; fat = .5f + s.lightWide / 100f; calm = s.lightMove; val a = strong(q.accent); val b = strong(q.second); val x = if (s.lightColor != null) strong(s.lightColor!!) else when (s.lightTint) { 1 -> b; 2 -> 0xffffff; 4 -> app?.let { strong(it) } ?: a; else -> a }
        one = x; two = if (s.lightColor != null || s.lightTint == 2 || s.lightTint == 4) Engine.mix(x, 0xffffff, .55) else if (s.lightTint == 1) a else if (dist(a, b) > 60) b else Engine.mix(a, 0xffffff, .55) }
    private fun dist(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) + abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255))
    /** On a dark screen a colour close to black gets lighter. */
    private fun strong(c: Int): Int { var x = c and 0xffffff; var k = 0; while (Engine.lum(x) < .16 && k++ < 6) x = Engine.mix(x, 0xffffff, .25); return x }
    /** How deep the lights reach in from the edge. */
    val depth get() = (if (kind == GLOW) 22f else 15f) * fat * d + 2 * d

    /** Lays the band round a screen of [w] by [h] with corners of radius [r]: clockwise from the middle of the top. */
    fun fit(w: Float, h: Float, r: Float) { val key = "$w $h $r $fat $kind"; if (key == made || w <= 0 || h <= 0) return; made = key; this.w = w; this.h = h; quads.clear(); val c = max(r, depth).coerceAtMost(min(w, h) / 2 - 1)
        val path = Path().apply { moveTo(w / 2, 0f); lineTo(w - c, 0f); arcTo(w - 2 * c, 0f, w, 2 * c, -90f, 90f, false); lineTo(w, h - c); arcTo(w - 2 * c, h - 2 * c, w, h, 0f, 90f, false); lineTo(c, h); arcTo(0f, h - 2 * c, 2 * c, h, 90f, 90f, false); lineTo(0f, c); arcTo(0f, 0f, 2 * c, 2 * c, 180f, 90f, false); close() }
        // how far in each row lies, and how strong it is there: a soft fall for the glow, a crisp line with a little shine for the rest
        val x = fat * d; if (kind == GLOW) { rows = floatArrayOf(0f, 2.2f * x, 5.5f * x, 11f * x, 22f * x); bright = floatArrayOf(1f, .9f, .5f, .18f, 0f) } else { val px = .6f; rows = floatArrayOf(1.4f * d - px, 1.4f * d + px, 1.4f * d + 2.8f * x - px, 1.4f * d + 2.8f * x + px, 7f * x, 15f * x); bright = floatArrayOf(0f, 1f, 1f, .4f, .14f, 0f) }
        val m = PathMeasure(path, false); n = (m.length / ((if (kind == DOTS) 11f else 6f) * d)).toInt().coerceIn(40, 700); if (kind == DASHES) n = n / 8 * 8; xs = FloatArray(n + 1); ys = FloatArray(n + 1); at = FloatArray((n + 1) * rows.size * 2); ink = IntArray(at.size) /* half would do, but Android 9 and older stop the app when there are fewer colours than numbers in [at] */; shade = IntArray(ink.size); power = FloatArray(n + 1); tones = IntArray(n + 1); val o = FloatArray(2); val g = FloatArray(2)
        for (k in 0..n) { m.getPosTan(m.length * k / n, o, g); xs[k] = o[0]; ys[k] = o[1]; for (i in rows.indices) { val v = (k * rows.size + i) * 2; at[v] = o[0] - g[1] * rows[i]; at[v + 1] = o[1] + g[0] * rows[i] } } }

    private fun soft(x: Float, a: Float, b: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun wave(x: Float) = .5f + .5f * sin(2 * PI.toFloat() * x)
    /** Whether the lights run here at all, for the ones that leave a side out. They fade towards their ends. */
    private fun here(x: Float, y: Float) = when (where) { 1 -> if (min(x, w - x) > .5f) 0f else soft(min(y, h - y), h * .06f, h * .22f); 2 -> if (min(y, h - y) > .5f) 0f else soft(min(x, w - x), w * .06f, w * .28f); else -> 1f }

    /**
     * Works out how strong every spot is. [act] is what they show, [t] how far that is, from 0 to 1. While the phone rings, [t] starts over again and again and [all] fades it in and out.
     */
    fun light(act: Int, t: Float, all: Float = 1f, charge: Float = 1f) { if (n == 0) return; val env = all * if (act == RINGS) 1f else soft(t, 0f, .16f) * (1 - soft(t, if (act == POWER) .74f else .7f, 1f)); val red = act == POWER && charge <= .15f; val z = rows.size
        for (k in 0..n) { val s = k / n.toFloat(); val m = min(s, 1 - s) * 2; val a = if (env <= 0f) 0f else (strength(act, m, t, k, charge) * here(xs[k], ys[k]) * env).coerceIn(0f, 1f); val c = (if (red) 0xff5a4f else tone(s, m, t)) and 0xffffff; power[k] = a; tones[k] = c
            for (i in 0 until z) { ink[k * z + i] = ((255 * a * bright[i]).toInt() shl 24) or c; shade[k * z + i] = (255 * .13f * a * (if (i == 0 || i == z - 1) 0f else 1f)).toInt() shl 24 } } }
    /** Draws what [light] worked out, or only what lies in [part]. */
    fun draw(cv: Canvas, part: RectF? = null) { if (n == 0) return; p.style = Paint.Style.FILL; p.shader = null
        if (kind == DOTS) { val y = 3.6f * d + fat * d; for (k in 0 until n) { val a = power[k]; if (a < .01f) continue; val v = k * rows.size * 2; val dx = (at[v + 2] - at[v]) / 1.2f; val dy = (at[v + 3] - at[v + 1]) / 1.2f; val x0 = xs[k] + dx * y; val y0 = ys[k] + dy * y; if (part != null && !part.contains(x0, y0)) { if (x0 < part.left - y || x0 > part.right + y || y0 < part.top - y || y0 > part.bottom + y) continue }
            p.color = (255 * .2f * a).toInt() shl 24; cv.drawCircle(x0, y0, 2.9f * d * fat, p); p.color = ((255 * .3f * a).toInt() shl 24) or tones[k]; cv.drawCircle(x0, y0, 4.2f * d * fat, p); p.color = ((255 * a).toInt() shl 24) or tones[k]; cv.drawCircle(x0, y0, 2.1f * d * fat, p) }; return }
        if (Build.VERSION.SDK_INT >= 29 || !cv.isHardwareAccelerated) { val q = quads.getOrPut(part?.toShortString() ?: "") { join(part) }; if (q.isEmpty()) return; p.color = Color.WHITE; if (kind != GLOW) cv.drawVertices(Canvas.VertexMode.TRIANGLES, at.size, at, 0, null, 0, shade, 0, q, 0, q.size, p); cv.drawVertices(Canvas.VertexMode.TRIANGLES, at.size, at, 0, null, 0, ink, 0, q, 0, q.size, p); return }
        // before Android 10 a screen canvas can't do that, so the band is made of short lines there
        p.style = Paint.Style.STROKE; p.isAntiAlias = false; val z = rows.size; for (i in 0 until z - 1) { p.strokeWidth = rows[i + 1] - rows[i]; for (k in 0 until n) { val a = power[k] * (bright[i] + bright[i + 1]) / 2; if (a < .01f) continue; val v = (k * z + i) * 2; val u = v + z * 2; p.color = ((255 * a).toInt() shl 24) or tones[k]; cv.drawLine((at[v] + at[v + 2]) / 2, (at[v + 1] + at[v + 3]) / 2, (at[u] + at[u + 2]) / 2, (at[u + 1] + at[u + 3]) / 2, p) } }; p.isAntiAlias = true }
    private fun join(part: RectF?): ShortArray { val z = rows.size; val l = ArrayList<Short>(n * z * 6); val b = depth * 2; for (k in 0 until n) { val x = xs[k]; val y = ys[k]; if (part != null && (x < part.left - b || x > part.right + b || y < part.top - b || y > part.bottom + b)) continue
        for (i in 0 until z - 1) { val a = k * z + i; for (v in intArrayOf(a, a + 1, a + z, a + 1, a + z + 1, a + z)) l += v.toShort() } }; return l.toShortArray() }
    private fun tone(s: Float, m: Float, t: Float) = when (kind) { GLOW -> Engine.mix(one, two, wave(s * 2 - t * (if (calm > 0) .5f else 1f)).toDouble()); COMETS -> one; else -> Engine.mix(one, two, (m * .8f).toDouble()) }
    /** How bright a spot is that lies [m] of the way down from the top. */
    private fun strength(act: Int, m: Float, t: Float, k: Int, level: Float): Float { val slow = calm > 0; if (kind == DASHES && k % 8 > 4) return 0f
        if (act == POWER) { val up = level.coerceIn(.04f, 1f) * soft(t, .02f, .58f); val from = 1 - m; return soft(up - from, -.012f, .02f) * (.7f + .3f * soft(from, up - .14f, up)) + .09f }
        if (calm == 2) return if (act == RINGS) .35f + .65f * wave(t - .25f) else .9f
        return when (kind) {
            GLOW -> if (act == RINGS) .3f + .7f * wave(m * .8f - t - .1f) else .5f + .5f * wave(m * 1.2f - t * (if (slow) 1f else 2f))
            COMETS -> { val turns = if (act == RINGS || slow) 1f else 2f; val back = (t * turns * 1.35f) % 1.35f - m; .1f + (if (back < 0) 0f else soft(back, 0f, .02f) * (1 - (back / .38f).coerceAtMost(1f)).pow(1.7f)) }
            LINE -> if (act == RINGS) .25f + .75f * wave(m * .5f - t) else soft(soft(t, 0f, if (slow) .5f else .3f) * 1.1f - m, 0f, .1f) * (if (slow) 1f else .72f + .28f * wave(t * 3))
            else -> { val x = ((m * 2.5f - t * (if (act == RINGS || slow) 2f else 4f)) % 1f + 1f) % 1f; .28f + .72f * (1 - x).pow(2.2f) } } }
    companion object { const val AUTO = 0; const val GLOW = 1; const val LINE = 2; const val COMETS = 3; const val DASHES = 4; const val DOTS = 5; const val NOTE = 0; const val RINGS = 1; const val POWER = 2
        fun of(q: Derived) = when (q.layout) { 9, 10, 3 -> DASHES; 7, 8 -> LINE; 4 -> DOTS; 2, 6 -> COMETS; else -> GLOW }
        /** How long one showing lasts, in ms. A ring is one round of many. */
        fun time(act: Int, move: Int) = when (act) { RINGS -> if (move == 2) 3000L else if (move == 1) 2400L else 1500L; POWER -> 2600L; else -> if (move == 2) 2200L else if (move == 1) 3400L else 2900L }
        /** The radius of the screen's own corners. */
        fun corner(v: android.view.View): Float { val i = if (Build.VERSION.SDK_INT >= 31) v.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0 else 0; if (i > 0) return i.toFloat(); val r = v.resources; val id = r.getIdentifier("rounded_corner_radius", "dimen", "android"); return if (id > 0) r.getDimensionPixelSize(id).toFloat() else 0f } }
}
