package com.urujlabs.unplain.draw

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.core.Engine.mix
import kotlin.math.*

/** What an app has to show right now, for one that was made large. It lives in memory only. */
data class News(val kind: Int, val rows: List<Row>, /** What its buttons are called. */ val acts: List<String> = emptyList(), val cover: Bitmap? = null, /** Whether a song is playing. */ val on: Boolean = false, /** Whether the newest words are at the end, as in a conversation. */ val tail: Boolean = false, val progress: Float? = null) {
    data class Row(val head: String, val text: String)
    val said get() = rows.joinToString(", ") { "${it.head} ${it.text}".trim() }
}

/** Longer words, broken into lines the way Android does it, so every script comes out right. */
private class Lines { private val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG); private val kept = object : LinkedHashMap<List<Any?>, StaticLayout>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<List<Any?>, StaticLayout>?) = size > 40 }
    fun of(t: String, face: Typeface, size: Float, w: Float, most: Int): StaticLayout = kept.getOrPut(listOf(t, face, size, w.toInt(), most)) { p.typeface = face; p.textSize = size * FINE; val b = StaticLayout.Builder.obtain(t, 0, t.length, TextPaint(p), max(8, (w * FINE).toInt())).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setLineSpacing(size * FINE * Grow.LEAD.toFloat() - p.fontMetrics.let { it.descent - it.ascent }, 1f).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE); if (most > 0) b.setMaxLines(most).setEllipsize(android.text.TextUtils.TruncateAt.END); b.build() }
    companion object { const val FINE = 4f } }
private val lines = java.util.WeakHashMap<Pen, Lines>()

/** Draws [t] from [top] down in at most [rows] lines and says how high it came out. With [tail], it is the last lines that show. */
fun Pen.block(t: String, x: Float, top: Float, w: Float, rows: Int, size: Float, rgb: Int, face: Typeface, tail: Boolean = false): Float {
    if (t.isBlank() || rows < 1 || w < size * 2) return 0f; val z = Lines.FINE; val l = lines.getOrPut(this) { Lines() }.of(t, face, size, w, if (tail) 0 else rows); val from = if (tail) max(0, l.lineCount - rows) else 0; val k = min(l.lineCount, rows); val step = size * Grow.LEAD.toFloat(); val y0 = l.getLineTop(from) / z; val high = max(step * k, l.getLineBottom(from + k - 1) / z - y0)
    l.paint.color = ((alpha * 255).toInt().coerceIn(0, 255) shl 24) or (rgb and 0xffffff); c.save(); c.clipRect(x - 2, top - 1, x + w + 2, top + high + 1); c.translate(x, top - y0); c.scale(1 / z, 1 / z); l.draw(c); c.restore(); return high }

private val way = Path()
/** What an app says, inside its tile. [back] is the tile's own colour and [ink] what is written on it. */
fun Pen.news(q: Derived, n: News, r: Grow.Room, name: String, back: Int, ink: Int, face: Typeface, bold: Typeface) {
    val f = r.size.toFloat(); val soft = mix(back, ink, .74); val x = r.words.x.toFloat(); val y = r.words.y.toFloat(); val w = r.words.w.toFloat(); val step = f * Grow.LEAD.toFloat(); val rows = r.rows; val first = n.rows.firstOrNull() ?: return
    fun one(t: String, row: Int, rgb: Int, b: Boolean) = label(t, x, y + row * step + (step - f * 1.2f) / 2, f, rgb, 's', if (b) bold else face, w)
    n.cover?.let { b -> r.picture?.let { p -> way.reset(); val s = p.w.toFloat(); Outline.add(way, p.x.toFloat(), p.y.toFloat(), s, s, q.shape, .24); picture(b, p.x.toFloat(), p.y.toFloat(), s, s, way) } }
    if (r.level == Grow.LINE) { if (first.head.isEmpty() || first.head == name) block(first.text, x, y, w, 2, f, ink, face) else { one(first.head, 0, ink, true); one(first.text.substringAfterLast('\n').ifEmpty { name }, 1, soft, false) } }
    else if (n.kind == Grow.SONG) { val used = block(first.head, x, y, w, max(1, rows - 1).coerceAtMost(3), f, ink, bold); if (rows > 1) block(first.text, x, y + used, w, max(1, rows - (used / step).roundToInt()).coerceAtMost(2), f, soft, face) }
    else if (n.kind == Grow.EVENTS) { var at = 0; for (e in n.rows) { if (at > 0 && at + 2 > rows) break; one(e.head, at, ink, true); if (at + 1 < rows) one(e.text, at + 1, soft, false); at += 2 } }
    else if (n.rows.size == 1) { val own = first.head.isNotEmpty() && first.head != name; if (own) one(first.head, 0, ink, true); val d = if (own) 1 else 0; if (rows > d) block(first.text, x, y + d * step, w, rows - d, f, if (own) soft else ink, face, n.tail) else if (!own) one(first.text, 0, ink, false) }
    // several of them: a line each, who it is from and how it ends
    else n.rows.take(rows).forEachIndexed { i, e -> val hw = min(width(e.head, bold, f), w * .5f); one(e.head.let { if (width(it, bold, f) > w * .5f) it.take(1 + (it.length * w * .5f / width(it, bold, f)).toInt()).trimEnd() + "…" else it }, i, ink, true); label(e.text.substringAfterLast('\n'), x + hw + 7, y + i * step + (step - f * 1.2f) / 2, f, soft, 's', face, w - hw - 7) }
    n.progress?.let { k -> val top = (r.words.y + r.words.h).toFloat() - 3; rect(x, top, w, 3f, mix(back, ink, .2), 1.5f); rect(x, top, w * k, 3f, ink, 1.5f) }
    r.acts.forEachIndexed { i, b -> val bx = b.x.toFloat(); val by = b.y.toFloat(); val bw = b.w.toFloat(); val bh = b.h.toFloat(); val k = min(q.shape.r, .5).toFloat() * 34f; if (r.level == Grow.PANEL || n.kind != Grow.SONG) rect(bx, by + 3, bw, bh - 6, mix(back, ink, .13), k)
        if (n.kind == Grow.SONG) { val what = songAct(i, r.acts.size); sign(what, n.on, bx + bw / 2, by + bh / 2, ink) } else label(n.acts.getOrElse(i) { "" }, bx + bw / 2, by + bh / 2 - 12.5f * .6f, 12.5f, ink, 'm', bold, bw - 10) }
}
/** Which of a player's three buttons stands at [i] when there is only room for [many]. */
fun songAct(i: Int, many: Int) = if (many == 1) 1 else if (many == 2) i + 1 else i
private fun Pen.sign(what: Int, on: Boolean, x: Float, y: Float, rgb: Int) { way.reset(); val s = 7f; fun tri(x0: Float, d: Float) { way.moveTo(x0 - s * .55f * d, y - s * .85f); way.lineTo(x0 + s * .75f * d, y); way.lineTo(x0 - s * .55f * d, y + s * .85f); way.close() }
    when (what) { 0 -> { tri(x + 1, -1f); path(way, rgb); rect(x - s - .5f, y - s * .85f, 2f, s * 1.7f, rgb, 1f) }; 2 -> { tri(x - 1, 1f); path(way, rgb); rect(x + s - 1.5f, y - s * .85f, 2f, s * 1.7f, rgb, 1f) }; else -> if (on) { rect(x - 5.5f, y - 7f, 4f, 14f, rgb, 1.4f); rect(x + 1.5f, y - 7f, 4f, 14f, rgb, 1.4f) } else { tri(x, 1.15f); path(way, rgb) } } }
