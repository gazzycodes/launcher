package com.urujlabs.unplain.data

import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.*

/** Turns any app icon into one clean symbol the look can colour, and keeps the real icon for looks that want it. */
object Symbols {
    const val SIZE = 144
    private const val RAW = 192

    fun full(d: Drawable): Bitmap = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        if (d is AdaptiveIconDrawable) layers(d, c, 168, d.background, d.foreground) else { val e = render(d, 48); c.drawColor(edge(e)); val i = (168 * .12f).toInt(); d.setBounds(i, i, 168 - i, 168 - i); d.draw(c) }
    }
    /** Adaptive layers are 108 wide and show their middle 72. */
    private fun layers(d: AdaptiveIconDrawable, c: Canvas, size: Int, vararg l: Drawable?) { val o = (size * .25f).toInt(); l.filterNotNull().forEach { it.setBounds(-o, -o, size + o, size + o); it.draw(c) }; d.setBounds(0, 0, size, size) }
    private fun render(d: Drawable, n: Int) = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, n, n); d.draw(Canvas(it)) }
    /** A plate for an old icon with see-through corners: white or near-black, whichever it stands out from. */
    private fun edge(b: Bitmap): Int { val p = pixels(b); var l = 0.0; var n = 0; for (x in p) if (Color.alpha(x) > 200) { l += light(x); n++ }; return if (n > 0 && l / n > 200) 0xff202124.toInt() else Color.WHITE }

    /** The symbol as a white mask, or null when the icon holds none (a photo, say) and a letter is better. */
    fun mono(d: Drawable): Bitmap? {
        if (d is AdaptiveIconDrawable) {
            if (Build.VERSION.SDK_INT >= 33) d.monochrome?.let { m -> val b = Bitmap.createBitmap(RAW, RAW, Bitmap.Config.ARGB_8888); layers(d, Canvas(b), RAW, m); trim(FloatArray(RAW * RAW).also { a -> pixels(b).forEachIndexed { i, x -> a[i] = Color.alpha(x) / 255f } }, 0.01f, .98f, true)?.let { return it } }
            val back = Bitmap.createBitmap(RAW, RAW, Bitmap.Config.ARGB_8888); layers(d, Canvas(back), RAW, d.background)
            val all = Bitmap.createBitmap(RAW, RAW, Bitmap.Config.ARGB_8888); layers(d, Canvas(all), RAW, d.background, d.foreground)
            return fromPixels(pixels(all), pixels(back))
        }
        return fromPixels(pixels(render(d, RAW)), null)
    }
    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    private fun light(c: Int) = .3 * Color.red(c) + .59 * Color.green(c) + .11 * Color.blue(c)
    private fun far(a: Int, b: Int): Float { val r = (Color.red(a) - Color.red(b)).toFloat(); val g = (Color.green(a) - Color.green(b)).toFloat(); val z = (Color.blue(a) - Color.blue(b)).toFloat(); return sqrt(.3f * r * r + .59f * g * g + .11f * z * z) / 255f }
    private fun step(v: Float, lo: Float, hi: Float): Float { val t = ((v - lo) / (hi - lo)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /**
     * Finds the symbol in a finished icon. Tries, in order: what differs from the icon's own background layer; what differs from its
     * main colour; its shape, when it isn't a plain tile. A try only counts if it leaves a sensible amount of ink.
     */
    fun fromPixels(p: IntArray, back: IntArray?): Bitmap? {
        val n = sqrt(p.size.toDouble()).toInt(); val solid = p.count { Color.alpha(it) > 128 }; if (solid < p.size * .02) return null
        if (back != null) ink(p, n, back != null) { i -> step(far(p[i], over(back[i])), .10f, .30f) }?.let { return it }
        if (back == null && isShape(p, n)) { val inner = tone(p); if (inner == null || p.count { Color.alpha(it) > 128 && far(it, inner) < .14f } > solid * .86) ink(p, n, back != null) { i -> Color.alpha(p[i]) / 255f }?.let { return it } }
        var main = tone(p); repeat(2) { // the plate, then a second plate inside it
            val m = main ?: return@repeat; ink(p, n, back != null) { i -> step(far(p[i], m), .16f, .34f) * Color.alpha(p[i]) / 255f }?.let { return it }
            main = tone(p.map { if (far(it, m) < .2f) 0 else it }.toIntArray())
        }
        return if (back == null) ink(p, n, false, .85f) { i -> Color.alpha(p[i]) / 255f } else null
    }
    private fun over(c: Int) = if (Color.alpha(c) > 250) c else { val a = Color.alpha(c) / 255f; Color.rgb((Color.red(c) * a + 255 * (1 - a)).toInt(), (Color.green(c) * a + 255 * (1 - a)).toInt(), (Color.blue(c) * a + 255 * (1 - a)).toInt()) }
    /** The colour that covers the most, or null when nothing is common enough to be a plate. */
    private fun tone(p: IntArray): Int? { val h = HashMap<Int, IntArray>(); var all = 0; for (c in p) if (Color.alpha(c) > 200) { all++; val k = (Color.red(c) shr 5 shl 6) or (Color.green(c) shr 5 shl 3) or (Color.blue(c) shr 5); val z = h.getOrPut(k) { IntArray(4) }; z[0]++; z[1] += Color.red(c); z[2] += Color.green(c); z[3] += Color.blue(c) }
        val b = h.values.maxByOrNull { it[0] } ?: return null; return if (b[0] < all * .16) null else Color.rgb(b[1] / b[0], b[2] / b[0], b[3] / b[0]) }
    /** True for an icon with its own outline, false for a circle or a (rounded) square that is only a plate. */
    private fun isShape(p: IntArray, n: Int): Boolean { var x0 = n; var x1 = 0; var y0 = n; var y1 = 0; var c = 0; for (i in p.indices) if (Color.alpha(p[i]) > 128) { val x = i % n; val y = i / n; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y); c++ }; val w = x1 - x0 + 1; val h = y1 - y0 + 1; return c < w * h * .72 || w > h * 1.25 || h > w * 1.25 }
    private inline fun ink(p: IntArray, n: Int, cut: Boolean, most: Float = .66f, f: (Int) -> Float): Bitmap? = trim(FloatArray(p.size) { f(it) }, .025f, most, cut)

    /**
     * True for a mask nobody would call a symbol: a grey texture, a scatter of specks, or a block that the icon's edge cuts off.
     * Better to show the real icon in the look's colours than one of those.
     */
    fun messy(a: FloatArray, n: Int, cut: Boolean): Boolean {
        var ink = 0; var mid = 0; var rim = 0
        for (y in 1 until n - 1) for (x in 1 until n - 1) { val i = y * n + x; val v = a[i]; if (v < .15f) continue; ink++; if (v < .85f) mid++; if (a[i - 1] < .15f || a[i + 1] < .15f || a[i - n] < .15f || a[i + n] < .15f) rim++ }
        if (ink == 0) return true; if (mid - rim * 1.7f > ink * .2f) return true
        // how much of each side of the icon is ink: a symbol keeps clear of the edge, and only an old icon may be drawn right up to it
        if (cut) { fun side(at: (Int) -> Int) = (0 until n).count { a[at(it)] > .5f } / n.toFloat()
        val sides = listOf(side { it }, side { (n - 1) * n + it }, side { it * n }, side { it * n + n - 1 }); if (sides.any { it > .3f } || sides.sum() > .45f) return true }
        // specks of ink, and pinholes in it
        val s = 3; val m = n / s; val on = BooleanArray(m * m) { i -> a[(i / m * s + 1) * n + i % m * s + 1] > .5f }; val seen = BooleanArray(m * m); val todo = IntArray(m * m); var specks = 0; val tiny = max(3, m * m / 900)
        for (i in on.indices) { if (seen[i]) continue; var c = 0; var k = 0; todo[c++] = i; seen[i] = true; while (k < c) { val p = todo[k++]; val x = p % m; val y = p / m; fun go(q: Int) { if (!seen[q] && on[q] == on[i]) { seen[q] = true; todo[c++] = q } }
            if (x > 0) go(p - 1); if (x < m - 1) go(p + 1); if (y > 0) go(p - m); if (y < m - 1) go(p + m) }; if (c < tiny) specks++ }
        return specks > 14
    }
    /** Cuts the mask to its ink and fits it to the same size as every other symbol. */
    private fun trim(a: FloatArray, least: Float, most: Float, cut: Boolean): Bitmap? {
        val n = sqrt(a.size.toDouble()).toInt(); var sum = 0f; var x0 = n; var x1 = -1; var y0 = n; var y1 = -1
        for (i in a.indices) { val v = a[i]; if (v > .3f) { val x = i % n; val y = i / n; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }; sum += v }
        val cover = sum / a.size; if (x1 < x0 || cover < least || cover > most) return null
        val w = x1 - x0 + 1; val h = y1 - y0 + 1; if (max(w, h) < n * .16) return null
        if (sum > w * h * .93 && most < .9f) return null // a plain block says nothing
        if (messy(a, n, cut)) return null
        val src = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); src.setPixels(IntArray(a.size) { (a[it] * 255).toInt() shl 24 or 0xffffff }, 0, n, 0, 0, n, n)
        // a solid block looks heavier than line work, so it gets a little less room
        val room = SIZE * (if (sum / (w * h) > .7f) .86f else .98f); val s = room / max(w, h); val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, Rect(x0, y0, x1 + 1, y1 + 1), RectF((SIZE - w * s) / 2, (SIZE - h * s) / 2, (SIZE + w * s) / 2, (SIZE + h * s) / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}
