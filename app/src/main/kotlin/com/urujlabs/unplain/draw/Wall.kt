package com.urujlabs.unplain.draw

import android.graphics.*
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.Engine.lerp
import com.urujlabs.unplain.core.Engine.mix
import kotlin.math.*

/** Wallpapers drawn from the look's own colours. Drawn once into a picture, never while the screen is idle. */
object Wall {
    private const val A = 0xff000000.toInt()
    fun draw(c: Canvas, q: Derived, wd: Float, hd: Float) {
        val w = wd.toDouble(); val h = hd.toDouble(); val p = Paint(Paint.ANTI_ALIAS_FLAG); fun r(i: Int) = q.rand(31, i)
        fun fill(col: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = col or A }; fun line(col: Int, lw: Double) { p.shader = null; p.style = Paint.Style.STROKE; p.color = col or A; p.strokeWidth = lw.toFloat() }
        val soft = mix(q.bg, q.wash, .5); val strong = Engine.safeMix(q.bg, q.second, lerp(.12, .5, q.e), q.ink, 4.5); val acc = Engine.safeMix(q.bg, q.accent, lerp(.25, .8, q.e), q.ink, 3.6)
        fill(q.bg); c.drawRect(0f, 0f, wd, hd, p)
        when (q.wall) {
            1 -> { val R = w * lerp(.34, .6, q.e); val x = w * lerp(.3, .8, r(1)); val y = h * lerp(.42, .62, r(2)); fill(acc); p.shader = LinearGradient(0f, (y - R).toFloat(), 0f, (y + R).toFloat(), acc or A, mix(q.bg, acc, .08) or A, Shader.TileMode.CLAMP); c.drawCircle(x.toFloat(), y.toFloat(), R.toFloat(), p) }
            2 -> for (k in 0 until 5) { fill(mix(q.bg, if (k % 2 == 1) q.wash else strong, .25 + k * .17)); val b = h * (.52 + k * .11); val ph = r(k) * 6; val z = Path(); z.moveTo(0f, hd); var x = 0.0; while (x <= w + 8) { z.lineTo(x.toFloat(), (b + sin(x / w * 3.2 + ph) * h * .05 + sin(x / w * 7 + ph * 2) * h * .014).toFloat()); x += 8 }; z.lineTo(wd + 8, hd); c.drawPath(z, p) }
            3 -> { val cx = w * r(1); val cy = h * lerp(.2, .8, r(2)); for (k in 1 until 34 + max(0, ((h - 850) / 19).toInt())) { line(if (k % 5 != 0) q.wash else strong, if (k % 5 != 0) 1.0 else 1.6); val z = Path(); var a = 0.0; while (a <= 6.3) { val v = k * 19 * (1 + .28 * sin(a * 2 + r(3) * 6 + k * .045) + .16 * sin(a * 3 + r(4) * 6 - k * .06)); val X = (cx + cos(a) * v).toFloat(); val Y = (cy + sin(a) * v * 1.15).toFloat(); if (a == 0.0) z.moveTo(X, Y) else z.lineTo(X, Y); a += .07 }; z.close(); c.drawPath(z, p) } }
            4 -> { val cx = w * (if (r(1) > .5) 1 else 0); val cy = h * lerp(.15, .9, r(2)); for (k in 11 downTo 1) { fill(if (k % 2 == 1) q.bg else mix(q.bg, if (k % 4 != 0) q.wash else strong, .9)); c.drawCircle(cx.toFloat(), cy.toFloat(), (k * w * .105).toFloat(), p) } }
            5 -> { val g = 15.0; val up = r(1) > .5; fill(mix(q.bg, q.wash, .95)); var row = 0; var y = 0.0; while (y < h + g) { val o = (row % 2) * g / 2; var x = 0.0; while (x < w + g) { val t = if (up) y / h else 1 - y / h; val v = (Engine.clamp(t * 1.25 - .3 + sin(x / w * 3 + r(2) * 6) * .16) * g * .62).toFloat(); val X = (x + o).toFloat(); val Y = y.toFloat(); if (v > .5) { if (q.s > .75) c.drawRect(X - v * .8f, Y - v * .8f, X + v * .8f, Y + v * .8f, p) else c.drawCircle(X, Y, v, p) }; x += g }; y += g; row++ } }
            6 -> { val g = w / 12; for (i in 0..12) { line(if (i % 4 != 0) soft else q.wash, 1.0); c.drawLine((i * g).toFloat(), 0f, (i * g).toFloat(), hd, p) }; var i = 0; while (i * g < h) { line(if (i % 4 != 0) soft else q.wash, 1.0); c.drawLine(0f, (i * g).toFloat(), wd, (i * g).toFloat(), p); i++ }; line(strong, 1.5); for (k in 0 until 7) { val x = (Engine.lerp(0.0, 12.0, r(k)).roundToInt() * g).toFloat(); val y = ((r(k + 9) * h / g).roundToInt() * g).toFloat(); c.drawLine(x - 6, y, x + 6, y, p); c.drawLine(x, y - 6, x, y + 6, p) } }
            7 -> { val nx = 5; val ny = 9; fun P(i: Int, j: Int) = doubleArrayOf((i + (if (i % nx != 0) r(i * 31 + j) - .5 else 0.0) * .8) * w / nx, (j + (if (j % ny != 0) r(i * 17 + j * 7 + 90) - .5 else 0.0) * .8) * h / ny)
                for (j in 0 until ny) for (i in 0 until nx) { val a = P(i, j); val d = P(i + 1, j + 1); listOf(P(i + 1, j), P(i, j + 1)).forEachIndexed { k, m -> val v = r(i * 5 + j * 13 + k * 3 + 200); fill(mix(q.bg, if (v > .82) strong else q.wash, v)); p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = .6f; val z = Path(); z.moveTo(a[0].toFloat(), a[1].toFloat()); z.lineTo(m[0].toFloat(), m[1].toFloat()); z.lineTo(d[0].toFloat(), d[1].toFloat()); z.close(); c.drawPath(z, p) } } }
            8 -> { c.save(); c.translate(wd / 2, hd / 2); c.rotate(if (r(1) > .5) -34.4f else 34.4f); var x = -h; var k = 0; while (x < h) { val b = lerp(14.0, 86.0, r(k + 3)); fill(intArrayOf(q.bg, q.wash, q.bg, strong, q.wash)[k % 5]); c.drawRect(x.toFloat(), -hd, (x + b + .5).toFloat(), hd, p); x += b; k++ }; c.restore() }
            9 -> listOf(Triple(acc, .2, .2), Triple(strong, .85, .45), Triple(q.wash, .2, .75), Triple(acc, .9, .95)).forEachIndexed { k, (col, x, y) -> val R = (w * lerp(.45, .85, r(k + 5))).toFloat(); val f = mix(q.bg, col, .85); p.style = Paint.Style.FILL; p.color = A; p.shader = RadialGradient((w * (x + (r(k) - .5) * .4)).toFloat(), (h * (y + (r(k + 2) - .5) * .2)).toFloat(), R, intArrayOf(f or A, f or (0x99 shl 24), f and 0xffffff), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, wd, hd, p) }
            10 -> { val n = 18; val g = wd / n; for (i in 0 until n) { val v = .12 + .5 * abs(sin(i * .5 + r(1) * 6) * .6 + r(i + 4) * .5); fill(if (i % 5 == 2) strong else q.wash); c.drawRect(i * g + 1, (h - h * v).toFloat(), i * g + g - 1, hd, p) } }
        }
    }
    /** A picture of the person's own, cropped to fill, dimmed just enough for the look's text to read. */
    fun photo(c: Canvas, b: Bitmap, q: Derived, w: Float, h: Float, dim: Int) {
        val s = max(w / b.width, h / b.height); val m = Matrix().apply { setScale(s, s); postTranslate((w - b.width * s) / 2, (h - b.height * s) / 2) }
        c.drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG)); if (dim > 0) c.drawColor((dim * 255 / 100 shl 24) or q.bg)
    }
}
