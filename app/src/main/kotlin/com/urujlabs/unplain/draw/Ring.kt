package com.urujlabs.unplain.draw

import android.graphics.*
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import kotlin.math.*

/** The ring round the front camera, in the ways it can look. The same drawing is used on the phone and in settings. */
class Ring(private val d: Float) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }; private val o = RectF(); private val way = Path(); private val wedge = Path(); private val spin = Matrix()
    private var kind = LINE; private var q: Derived? = null; private var one = 0; private var two = 0; private var r = 0f; private var comet: SweepGradient? = null; private var at = -1f
    fun look(q: Derived, kind: Int, tint: Int, own: Int?, wide: Int, radius: Float) { fat = .5f + wide / 100f; this.q = q; this.kind = if (kind == AUTO) of(q) else kind; val a = strong(q.accent); val b = strong(q.second)
        one = when (tint) { 1 -> b; 2 -> 0xffffff; else -> a }.let { x -> if (own != null) strong(own) else x }; two = when (tint) { 1 -> a; 2 -> a; 3 -> b; else -> if (dist(a, b) > 60) b else Engine.mix(a, 0xffffff, .55) }; blend = tint == 3 && own == null; r = radius; at = -1f }
    private var blend = false; private var fat = 1f
    private fun dist(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) + abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255))
    /** It sits beside a black hole, so a colour close to black gets lighter. */
    private fun strong(c: Int): Int { var x = c; var n = 0; while (Engine.lum(x) < .16 && n++ < 6) x = Engine.mix(x, 0xffffff, .25); return x }
    private fun ink(c: Int, a: Float) = (c and 0xffffff) or ((255 * a.coerceIn(0f, 1f)).toInt() shl 24)

    /** One full, even turn of the ring at radius [r] with strength [a]. */
    private fun turn(cv: Canvas, x: Float, y: Float, r: Float, c: Int, a: Float, more: Float = 1f, light: Shader? = null) { val wide = more * fat
        p.shader = light ?: if (blend && c == one) SweepGradient(x, y, intArrayOf(ink(one, 1f), ink(two, 1f), ink(one, 1f)), null) else null; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT; p.color = ink(c, a); if (p.shader != null) p.alpha = (255 * a.coerceIn(0f, 1f)).toInt(); o.set(x - r, y - r, x + r, y + r)
        when (kind) {
            DOUBLE -> { p.strokeWidth = 1.5f * d * wide; cv.drawCircle(x, y, r - .6f * d, p); p.alpha = p.alpha * 6 / 10; p.strokeWidth = 1f * d * wide; cv.drawCircle(x, y, r + 2.6f * d, p) }
            GAPS -> { p.strokeWidth = 2.6f * d * wide; for (i in 0 until 4) cv.drawArc(o, -90f + i * 90 + 7, 76f, false, p) }
            DOTS -> { p.style = Paint.Style.FILL; val n = 20; for (i in 0 until n) { val g = i * 2 * PI / n - PI / 2; cv.drawCircle(x + (cos(g) * r).toFloat(), y + (sin(g) * r).toFloat(), 1.15f * d * wide, p) } }
            FRAME -> { val h = r + .6f * d; way.reset(); Outline.add(way, x - h, y - h, 2 * h, 2 * h, q!!.shape); p.strokeWidth = 2f * d * wide; p.strokeJoin = Paint.Join.MITER; cv.drawPath(way, p) }
            HALO -> { val s = p.alpha; for (i in 8 downTo 1) { p.alpha = (s * (.03f + .012f * (8 - i))).toInt(); p.strokeWidth = (2f + i * 1.15f) * d * wide; cv.drawCircle(x, y, r + i * .25f * d, p) }; p.alpha = s; p.strokeWidth = 1.9f * d * wide; cv.drawCircle(x, y, r, p) }
            else -> { p.strokeWidth = 2.2f * d * wide; cv.drawCircle(x, y, r, p) } }
        p.shader = null
    }
    /** The part of the ring from the top round to [share] of it. */
    private inline fun part(cv: Canvas, x: Float, y: Float, share: Float, f: () -> Unit) { if (share >= .999f) return f(); if (share <= 0f) return; val R = r + 16 * d; wedge.reset(); wedge.moveTo(x, y); wedge.arcTo(x - R, y - R, x + R, y + R, -90f, 360 * share, false); wedge.close(); cv.save(); cv.clipPath(wedge); f(); cv.restore() }

    /**
     * [level] is the battery, or null for a plain ring. [drawn] is how much of the ring is there. [glow] lights it up, [ripple] sends a ring outwards,
     * and [lap] is where a light runs round, all from 0 to 1. [lap] below 0 means no light.
     */
    fun draw(cv: Canvas, x: Float, y: Float, seen: Float, level: Float?, drawn: Float = 1f, glow: Float = 0f, ripple: Float = -1f, lap: Float = -1f) {
        if (r <= 0f) return
        if (seen > 0f) part(cv, x, y, drawn) { if (level == null) turn(cv, x, y, r, one, seen) else { turn(cv, x, y, r, one, .3f * seen); part(cv, x, y, level) { turn(cv, x, y, r, if (level <= .15f) 0xff5a4f else one, seen) } } }
        if (glow > 0f) { turn(cv, x, y, r, two, glow, 1f + .5f * glow); p.shader = null; p.style = Paint.Style.STROKE; p.color = ink(two, .15f * glow); p.strokeWidth = 7 * d; cv.drawCircle(x, y, r + 1.5f * d, p) }
        if (ripple >= 0f) { val e = 1 - (1 - ripple) * (1 - ripple); turn(cv, x, y, r + 11 * d * e, two, (1 - ripple) * .9f, 1 - .5f * ripple) }
        if (lap >= 0f) { if (comet == null || at != x) { at = x; comet = SweepGradient(x, y, intArrayOf(ink(two, 0f), ink(two, 0f), ink(two, .9f), ink(Engine.mix(two, 0xffffff, .7), 1f)), floatArrayOf(0f, .5f, .95f, 1f)) }
            val k = lap * lap * (3 - 2 * lap); spin.setRotate(-90f + 360 * k, x, y); comet!!.setLocalMatrix(spin); val a = min(1f, min(lap, 1 - lap) * 7); turn(cv, x, y, r, two, a, 1.35f, comet)
            if (kind == LINE || kind == DOUBLE || kind == HALO) { val g = 2 * PI * k - PI / 2; p.style = Paint.Style.FILL; p.color = ink(Engine.mix(two, 0xffffff, .7), a); cv.drawCircle(x + (cos(g) * r).toFloat(), y + (sin(g) * r).toFloat(), 1.5f * d * fat, p) } }
    }
    companion object { const val AUTO = 0; const val LINE = 1; const val DOUBLE = 2; const val GAPS = 3; const val DOTS = 4; const val FRAME = 5; const val HALO = 6
        /** The one that suits a look best. */
        fun of(q: Derived) = when (q.layout) { 5 -> DOUBLE; 9, 10, 3 -> GAPS; 7, 8 -> FRAME; 6 -> HALO; else -> LINE } }
}
