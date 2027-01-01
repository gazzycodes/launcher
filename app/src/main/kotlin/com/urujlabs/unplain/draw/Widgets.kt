package com.urujlabs.unplain.draw

import android.graphics.DashPathEffect
import android.graphics.Path
import com.urujlabs.unplain.core.Deco
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.WidgetSlot
import kotlin.math.*

/**
 * One thing the phone reported. [share] is 0..1 where it has a natural full, else null.
 * [missing] means the phone hasn't allowed it yet: it is drawn as an invitation to tap, never as a made-up number.
 */
data class Reading(val label: String, val value: String, val unit: String = "", val share: Float? = null, val sub: String = "", val missing: Boolean = false)

/** Everything widgets can show. Hourly screen use has 24 values, or is null without usage access. */
class Readings(val of: Map<String, Reading> = emptyMap(), val hours: FloatArray? = null, val apps: List<AppUse> = emptyList(), val hour: Int = 0) { class AppUse(val share: Float, val alerts: Boolean, val key: String) }

object Widgets {
    /** What each place in a layout shows until someone picks something else. */
    val DEFAULTS = mapOf("weather" to "screen", "event" to "event", "battery" to "battery", "storage" to "storage", "steps" to "steps", "net" to "net", "mem" to "memory", "temp" to "temp", "screen" to "screen")
    val CHOICES = listOf("battery", "storage", "memory", "screen", "steps", "event", "alarm", "alerts", "net", "temp", "unlocks")
    /** Places whose content can be chosen. */
    fun choosable(type: String) = type in DEFAULTS

    fun draw(pen: Pen, q: Derived, b: WidgetSlot, now: Now, data: Readings, what: String, corner: Double = .34, /** The look's own text size, to tell how much larger this piece wants its big figure. */ plain: Double = q.textSize) {
        val w = b.w.toFloat(); val h = b.h.toFloat(); val tx = pen.words(q); val mu = if (pen.halo != null) Engine.mix(q.ink, q.bg, .08) else q.muted; val ts = q.textSize.toFloat(); val rd = q.roundCaps
        when (b.type) {
            "date" -> { pen.text(if (q.layout == 10) now.date.lowercase() else now.date, if (b.align == 'e') w else if (b.align == 'm') w / 2 else 0f, 14f, 15 * ts, mu, b.align, tx, w); return }
            "radar" -> return radar(pen, q, w, data); "graph" -> return graph(pen, q, w, h, data, ts); "text" -> return lines(pen, q, w, data, ts)
            "prompt" -> { pen.shape(.5f, .5f, w - 1, h - 1, q.shape, q.surface, Engine.mix(q.bg, q.accent, .6)); pen.text("›", 14f, h / 2 + 5, 18f, q.accent, 's', tx); pen.text("Type an app or a command", 30f, h / 2 + 5, 13.5f * ts, mu, 's', tx, w - 40); return }
        }
        val r = data.of[if (what == "steps" && data.of.isNotEmpty() && what !in data.of) "screen" else what] ?: Reading(what.replaceFirstChar { it.uppercase() }, "–"); val p = if (b.panel) min(18f, w * .14f) else 0f
        if (b.panel) pen.shape(0f, 0f, w, h, q.shape, if (q.icon <= 1) null else q.surface, if (q.icon == 1 || q.icon == 6) ink(q, .4) else null, maxR = corner)
        val value = if (r.missing) "Allow" else r.value; val share = r.share ?: 0f
        when {
            b.kind == "num" -> if (!r.missing) { // it says what it is, and gets a little smaller for that. Only where there is no room at all the number stands alone
                val v = r.value + r.unit.let { if (it.length > 1) " $it" else it }; val t = (if (v.startsWith(r.label)) v else "${r.label} $v").let { if (q.layout == 10) it.lowercase() else it }; val room = if (b.align == 'e') w + 30 else w; val z = min(1f, room / pen.width(t, tx, 15 * ts)); pen.text(if (z >= .72f) t else v, if (b.align == 'e') w else 0f, 14f, 15 * ts * (if (z >= .72f) z else 1f), mu, b.align, tx, room + 1) }
            b.kind == "stat" -> {
                val vw = pen.width(value, tx, 18 * ts); pen.text(value, 0f, 15f, 18 * ts, if (r.missing) q.accent else q.ink, 's', tx, w - 6); if (!r.missing && r.unit.isNotEmpty() && vw < w - 22) pen.text(r.unit, vw + 3, 15f, 11 * ts, mu, 's', tx, w - vw - 8)
                pen.text(r.label, 0f, 33f, 12 * ts, mu, 's', tx, w - 6); pen.rect(w - 2, 2f, 1f, h - 10, ink(q, .25))
            }
            b.kind == "ring" || (b.kind == "bar" && b.panel && w < h * 1.4f) -> {
                val R = min(w, h) * .3f; val wide = w > h * 1.4f; val cx = if (wide) h / 2 else w / 2; val cy = h / 2 - (if (wide) 0f else 6f)
                pen.ring(cx, cy, R, ink(q, .16), 5f); if (r.share != null && !r.missing) pen.arc(cx, cy, R, share, q.accent, 5f, rd); pen.text(if (r.missing) "Allow" else r.value + r.unit.takeIf { it == "%" }.orEmpty(), cx, cy + 5, min(14f, R * .62f) * ts * min(1f, 1.62f * R / pen.width(if (r.missing) "Allow" else r.value + r.unit.takeIf { it == "%" }.orEmpty(), tx, min(14f, R * .62f) * ts)), if (r.missing) q.accent else q.ink, 'm', tx)
                if (wide) pen.text(r.label, h - 2, h / 2 + 5, 14 * ts, mu, 's', tx, w - h - 8) else pen.text(r.label, w / 2, h - 8, 11 * ts, mu, 'm', tx, w - 6)
            }
            b.kind == "bar" -> {
                val y = if (b.panel) h / 2 + 8 else h - 9; val bh = if (q.s > .75) 5f else 8f; val bw = w - 2 * p; val v = value + (if (r.missing) "" else r.unit.let { if (it.length > 1) " $it" else it }); val vw = pen.width(v, tx, 15 * ts)
                val room = bw - vw - 8 > 30 // squeezed, the number alone is worth more than half a word
                if (room) pen.text(r.label, p, y - 9, 13 * ts, mu, 's', tx, bw - vw - 8); pen.text(v, w - p, y - 9, 15 * ts, if (r.missing) q.accent else q.ink, 'e', tx, if (room) bw * .6f else bw); pen.rect(p, y, bw, bh, ink(q, .16), if (rd) bh / 2 else 0f); if (r.share != null && !r.missing) pen.rect(p, y, max(bw * share, if (share > 0) bh else 0f), bh, q.accent, if (rd) bh / 2 else 0f)
            }
            b.type == "weather" -> { // the big tile
                val cr = min(w * .13f, h * .15f); val f = q.pair(); val dp = pen.display(q); val e = pen.type.edges(value, f.name, f.weight); val z = (q.textSize / plain).toFloat().coerceIn(.5f, 1.6f); val fs = min(h * .42f * z / e.up, (w - 2 * p - (if (w > h * 1.15f) 2 * cr + 12 else 0f)) / e.advance * min(z, 1f))
                if (r.share != null && !r.missing) { pen.ring(w - p - cr, p + cr, cr - 3, ink(q, .16), 5f); pen.arc(w - p - cr, p + cr, cr - 3, share, q.accent, 5f, rd) } else pen.dot(w - p - cr, p + cr, cr, ink(q, .14)) // an ornament. In the accent colour it would look like something that waits
                pen.text(value, p - e.l * fs * .5f, h * .5f + e.up * fs * .45f, fs, if (r.missing) q.accent else q.ink, 's', dp); pen.text(listOf(r.label, r.sub).filter { it.isNotEmpty() }.joinToString(", "), p, h - p + 2, 13 * ts, mu, 's', tx, w - 2 * p)
            }
            else -> { // two lines beside a mark, for an event
                val y = if (b.panel) h / 2 - 4 else 20f; pen.rect(p, y - 15, 4f, 40f, q.second, if (rd) 2f else 0f)
                val one = if (what == "event" || what == "alarm") value else "$value ${r.unit}".trim(); pen.text(if (r.missing) "Allow" else one, p + 13, y, min(19f, w * .115f) * ts, if (r.missing) q.accent else q.ink, 's', tx, w - 2 * p - 14); pen.text(if (what == "event" || what == "alarm") r.sub.ifEmpty { r.label } else r.label, p + 13, y + 21, 13 * ts, mu, 's', tx, w - 2 * p - 14)
            }
        }
    }

    /** The launcher's own widgets, for the widgets page and home: a name, how many columns, how tall in dp, and "type:what:kind". */
    class Mine(val name: String, val cols: Int, val height: Int, val kind: String)
    val MINE = listOf(Mine("Clock", 4, 182, "clock::"), Mine("Screen time", 2, 182, "weather:screen:"), Mine("Next event", 4, 86, "event:event:"), Mine("Hours of the day", 4, 182, "graph::"), Mine("Most used", 2, 182, "radar::"), Mine("Battery", 2, 86, "battery:battery:bar"), Mine("Storage", 2, 86, "storage:storage:bar"), Mine("Memory", 2, 86, "memory:memory:bar"), Mine("Steps", 1, 86, "steps:steps:ring"), Mine("Next alarm", 2, 86, "event:alarm:"), Mine("Notifications", 1, 86, "alerts:alerts:ring"))
    private val nowhere by lazy { android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ALPHA_8)) }
    fun own(pen: Pen, q: Derived, kind: String, w: Float, h: Float, now: Now, data: Readings) {
        val (type, what, k) = (kind.split(':') + listOf("", "", "")).take(3); fun plate() = pen.shape(0f, 0f, w, h, q.shape, if (q.icon <= 1) Engine.mix(q.bg, q.ink, .05) else q.surface, if (q.icon == 1 || q.icon == 6) ink(q, .4) else null, maxR = min(.34, 27.0 / min(w, h)))
        val p = 16f; pen.alpha = 1f; when (type) {
            "clock" -> { plate(); val c = pen.c; val b = com.urujlabs.unplain.core.ClockSlot(0.0, 0.0, (w - 2 * p).toDouble(), (h - 2 * p).toDouble(), 'm'); pen.c = nowhere; val low = Clock.draw(pen, q, b, now, q.accent); pen.c = c; c.save(); c.translate(p, p + max(0f, h - 2 * p - low) / 2); Clock.draw(pen, q, b, now, q.accent); c.restore() }
            "graph" -> { plate(); pen.c.save(); pen.c.translate(p, p); graph(pen, q, w - 2 * p, h - 2 * p, data, q.textSize.toFloat() * 1.1f); pen.c.restore() }
            "radar" -> { plate(); val s = min(w - 2 * p, h - 2 * p - 14); pen.c.save(); pen.c.translate((w - s) / 2, p); radar(pen, q, s, data); pen.c.restore() }
            else -> draw(pen, q, WidgetSlot(type, 0.0, 0.0, w.toDouble(), h.toDouble(), k, panel = true), now, data, what, min(.34, 27.0 / min(w, h)))
        }
    }
    private fun radar(pen: Pen, q: Derived, w: Float, data: Readings) {
        val c = w / 2; val r = c - 3; val l = ink(q, .28); for (k in listOf(1f, .66f, .33f)) pen.ring(c, c, r * k, l); pen.stroke(c, 3f, c, w - 3, l, 1f); pen.stroke(3f, c, w - 3, c, l, 1f)
        // the wedge points at the hour on a 24-hour dial
        val z = Path(); z.moveTo(c, c); z.arcTo(c - r, c - r, c + r, c + r, data.hour * 15f - 90, 15f, false); z.close(); pen.path(z, q.accent, .22f)
        data.apps.forEachIndexed { i, a -> val g = q.rand(40, i) * 2 * PI; val v = r * (1 - a.share * .78f) * .94f; pen.dot(c + (cos(g) * v).toFloat(), c + (sin(g) * v).toFloat(), 2.2f + a.share * 4, if (a.alerts) q.second else q.accent) }
        pen.text(if (data.hours == null) "Allow usage" else "Most used", 0f, w + 1, 11f * q.textSize.toFloat(), if (data.hours == null) q.accent else q.muted, 's', pen.words(q), w)
    }
    private fun graph(pen: Pen, q: Derived, w: Float, h: Float, data: Readings, ts: Float) {
        val tx = pen.words(q); val v = data.hours; pen.text(if (v == null) "Screen time: tap to allow" else "Screen time by hour", 0f, 11f, 11.5f * ts, if (v == null) q.accent else q.muted, 's', tx, w)
        val n = 24; val g = w / n; val top = h - 22; if (top < 6) return
        for (i in 0 until n) { val s = v?.getOrNull(i)?.coerceIn(0f, 1f) ?: 0f; pen.rect(i * g, h - 2 - max(top * s, 1.5f), g - 1.6f, max(top * s, 1.5f), if (i == data.hour) q.accent else ink(q, if (s > 0) .42 else .2)) }
    }
    private fun lines(pen: Pen, q: Derived, w: Float, data: Readings, ts: Float) {
        val tx = pen.words(q); val f = min(13.5f, w / 26) * ts
        listOf("battery", "storage", "memory").forEachIndexed { i, k -> val r = data.of[k]; val y = 15f + i * 23; pen.text(k, 0f, y, f, q.muted, 's', tx); val s = r?.share ?: 0f; val x0 = w * .3f; val bw = w * .5f; val n = 20; for (j in 0 until n) pen.rect(x0 + j * bw / n, y - f * .72f, bw / n - 1.5f, f * .86f, if (j < s * n) q.accent else ink(q, .16)); pen.text((r?.value ?: "–") + (r?.unit ?: ""), w, y, f, q.ink, 'e', tx) }
    }

    private val dash = DashPathEffect(floatArrayOf(2f, 7f), 0f)
    fun deco(pen: Pen, q: Derived, d: Deco, battery: Float) {
        val c = ink(q, .3); val x = d.x.toFloat(); val y = d.y.toFloat(); val w = d.w.toFloat(); val h = d.h.toFloat(); val r = d.r.toFloat()
        when (d.type) {
            "arc" -> pen.ring(x, y, r, c)
            "orbit" -> if (d.faint) pen.ring(x, y, r, ink(q, .14), 1f, dash) else { pen.ring(x, y, r, c); pen.arc(x, y, r, battery, q.accent, 2.5f) } // the ring is the battery
            "dock" -> pen.rect(x, y, w, h, if (q.wall >= 11) Engine.mix(q.bg, q.ink, .12) else q.ink, min(q.shape.r.toFloat() * h, 30f), if (q.wall >= 11) .5f else .09f)
            "line" -> pen.rect(x, y, 1f, h, c)
            "ticks" -> for (i in 0..40) pen.rect(x + i * w / 40, y, 1f, if (i % 5 == 0) 7f else 3f, c)
            "corners" -> { val a = q.accent; val s = 14f; for ((cx, sx) in listOf(x to 1f, x + w to -1f)) for ((cy, sy) in listOf(y to 1f, y + h to -1f)) { pen.stroke(cx, cy, cx + s * sx, cy, a, 1.5f); pen.stroke(cx, cy, cx, cy + s * sy, a, 1.5f) } }
        }
    }
}
