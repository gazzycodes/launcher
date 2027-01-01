package com.urujlabs.unplain.draw

import android.graphics.*
import android.text.TextPaint
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.FontPair
import com.urujlabs.unplain.core.Shape

/** A picture in two colours: its own background becomes [ground], and what stands on it [mark]. [at] is how light that background is, [up] whether the rest is lighter, and [far] by how much. */
data class Tones(val ground: Int, val mark: Int, val at: Float, val up: Boolean, val far: Float)
/** A canvas in dp with the few marks everything here is made of. */
class Pen(val type: Type) {
    lateinit var c: Canvas
    var alpha = 1f
    /** A soft glow of this colour behind words, so they can be read on a picture nobody knows beforehand. */
    var halo: Int? = null
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path(); private val oval = RectF()

    private fun col(rgb: Int, a: Float = 1f) = ((alpha * a * 255).toInt().coerceIn(0, 255) shl 24) or (rgb and 0xffffff)
    private fun fill(rgb: Int, a: Float = 1f) { p.style = Paint.Style.FILL; p.color = col(rgb, a); p.pathEffect = null }
    private fun line(rgb: Int, w: Float, round: Boolean = false, a: Float = 1f) { p.style = Paint.Style.STROKE; p.color = col(rgb, a); p.strokeWidth = w; p.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT; p.strokeJoin = if (round) Paint.Join.ROUND else Paint.Join.MITER; p.pathEffect = null }

    fun rect(x: Float, y: Float, w: Float, h: Float, rgb: Int, r: Float = 0f, a: Float = 1f) { if (w <= 0 || h <= 0) return; fill(rgb, a); if (r > 0) c.drawRoundRect(x, y, x + w, y + h, r, r, p) else c.drawRect(x, y, x + w, y + h, p) }
    fun dot(x: Float, y: Float, r: Float, rgb: Int, a: Float = 1f) { fill(rgb, a); c.drawCircle(x, y, r, p) }
    fun ring(x: Float, y: Float, r: Float, rgb: Int, w: Float = 1f, dash: DashPathEffect? = null) { line(rgb, w); p.pathEffect = dash; c.drawCircle(x, y, r, p); p.pathEffect = null }
    fun stroke(x0: Float, y0: Float, x1: Float, y1: Float, rgb: Int, w: Float, round: Boolean = false) { line(rgb, w, round); c.drawLine(x0, y0, x1, y1, p) }
    /** Share of a circle, clockwise from the top. */
    fun arc(x: Float, y: Float, r: Float, share: Float, rgb: Int, w: Float, round: Boolean = false, from: Float = 0f, a: Float = 1f) { if (share <= 0) return; line(rgb, w, round, a); oval.set(x - r, y - r, x + r, y + r); c.drawArc(oval, from * 360 - 90, share.coerceAtMost(1f) * 360, false, p) }
    fun path(z: Path, rgb: Int, a: Float = 1f) { fill(rgb, a); c.drawPath(z, p) }
    fun pathLine(z: Path, rgb: Int, w: Float, dash: DashPathEffect? = null) { line(rgb, w); p.pathEffect = dash; c.drawPath(z, p); p.pathEffect = null }
    fun shape(x: Float, y: Float, w: Float, h: Float, s: Shape, fill: Int?, stroke: Int? = null, sw: Float = 1.3f, maxR: Double = 1.0) { path.reset(); Outline.add(path, x, y, w, h, s, maxR); fill?.let { path(path, it) }; stroke?.let { pathLine(path, it, sw) } }

    private val edge = Rect()
    /** How far [t] reaches below its line. */
    fun below(t: String, face: Typeface, size: Float): Float { p.typeface = face; p.textSize = size; p.getTextBounds(t, 0, t.length, edge); return edge.bottom.toFloat().coerceAtLeast(0f) }
    fun width(t: String, face: Typeface, size: Float): Float { p.typeface = face; p.textSize = size; return p.measureText(t) }
    /** Text on a baseline, shrunk a little and then cut with an ellipsis where it would pass [max]. */
    fun text(t: String, x: Float, y: Float, size: Float, rgb: Int, align: Char, face: Typeface, max: Float = 0f, sx: Float = 1f) {
        if (t.isEmpty() || alpha <= 0 || (max > 0 && max < size * 1.3f && t.length > 2)) return // no room to say anything
        fill(rgb); p.typeface = face; p.textSize = size; p.textScaleX = sx; var s = t; var w = p.measureText(t)
        if (max > 0 && w > max) { p.textSize = size * (max / w).coerceAtLeast(.78f); w = p.measureText(t); if (w > max) { val n = p.breakText(t, true, max - p.measureText("…"), null).let { if (it > 0 && it < t.length && t[it].isLowSurrogate()) it - 1 else it }; s = t.substring(0, n.coerceAtLeast(0)).trimEnd() + "…"; w = p.measureText(s) } }
        halo?.let { p.setShadowLayer((size * .3f).coerceIn(3f, 7f), 0f, .5f, col(it, .85f)) }
        c.drawText(s, if (align == 'm') x - w / 2 else if (align == 'e') x - w else x, y, p); p.textScaleX = 1f; if (halo != null) p.clearShadowLayer()
    }
    /** Text centred in a line box that starts at [top] and is 1.2 sizes high, as a browser sets it. */
    fun label(t: String, x: Float, top: Float, size: Float, rgb: Int, align: Char, face: Typeface, max: Float = 0f) { p.typeface = face; p.textSize = size; val m = p.fontMetrics; text(t, x, top + size * .6f - (m.ascent + m.descent) / 2, size, rgb, align, face, max) }

    private val tints = HashMap<Int, PorterDuffColorFilter>()
    /** A one-colour picture (an app's symbol) in any colour. */
    fun symbol(b: Bitmap, x: Float, y: Float, s: Float, rgb: Int, a: Float = 1f) { fill(rgb, a); p.color = col(0xffffff, a); if (tints.size > 64) tints.clear(); p.colorFilter = tints.getOrPut(rgb) { PorterDuffColorFilter(rgb or (0xff shl 24), PorterDuff.Mode.SRC_IN) }; oval.set(x, y, x + s, y + s); c.drawBitmap(b, null, oval, p); p.colorFilter = null }
    var tones: Tones? = null
    private val duo = HashMap<Tones, ColorMatrixColorFilter>()
    private fun duotone(t: Tones) = duo.getOrPut(t) { if (duo.size > 64) duo.clear(); fun row(i: Int): FloatArray { val lo = (t.ground shr (16 - 8 * i) and 255).toFloat(); val k = ((t.mark shr (16 - 8 * i) and 255) - lo) / 255 / t.far * (if (t.up) 1f else -1f); return floatArrayOf(.3f * k, .59f * k, .11f * k, 0f, lo - t.at * 255 * k) }; ColorMatrixColorFilter(row(0) + row(1) + row(2) + floatArrayOf(0f, 0f, 0f, 1f, 0f)) }
    fun picture(b: Bitmap, x: Float, y: Float, w: Float, h: Float, clip: Path?, a: Float = 1f) { fill(0xffffff, a); tones?.let { p.colorFilter = duotone(it) }; oval.set(x, y, x + w, y + h); if (clip != null) { p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(w / b.width, h / b.height); postTranslate(x, y) }) }; c.drawPath(clip, p); p.shader = null } else c.drawBitmap(b, null, oval, p); p.colorFilter = null }
}

fun Derived.pair(): FontPair = own ?: Engine.FONTS[font]
fun Pen.display(q: Derived): Typeface = q.pair().let { type.face(it.name, it.weight) }
fun Pen.words(q: Derived): Typeface = q.pair().let { type.face(it.text, it.textWeight) }
fun ink(q: Derived, t: Double) = Engine.mix(q.bg, q.ink, t)
