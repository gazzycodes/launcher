package com.uruj.launcher.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import com.uruj.launcher.core.*
import com.uruj.launcher.core.Engine.mix
import kotlin.math.*

/** An app's picture: [mono] is its symbol as a white mask, [full] its real icon as a square picture. */
class Art(val mono: Bitmap?, val full: Bitmap?)
/** One thing on the home screen, with what the phone said about it. Shares are 0..1; null = not known. */
class Item(val key: String, val name: String, val art: Art?, val own: Own?, val used: Float? = null, val grew: Float? = null, val idleDays: Int? = null, val alerts: Boolean = false, val frozen: Boolean = false, val members: List<Art?> = emptyList(), val meta: String = "")

/** Everything needed to draw one state of the home screen. */
class Frame(val q: Derived, val arr: Arrangement, val items: List<Item>, val now: Now, val data: Readings, val picks: Map<String, String> = emptyMap(), val clockColor: Int? = null) {
    val clockAccent get() = clockColor?.let { q.spectrum.getOrNull(it) } ?: q.accent
    fun shows(w: WidgetSlot) = picks[w.type + w.kind] ?: Widgets.DEFAULTS[w.type] ?: w.type
}

/**
 * Draws the home screen. Apps are kept from look to look and moved, never swapped, so a change flies into place.
 * Nothing here runs a clock of its own: [t] goes from 0 to 1 while something changes and then stays put.
 */
class HomePainter(private val pen: Pen) {
    private class Vis(var item: Item) { lateinit var slot: Slot; val a = FloatArray(N); val b = FloatArray(N); val ca = IntArray(4); val cb = IntArray(4); var going = false }
    private companion object { const val N = 25; const val X = 0; const val Y = 1; const val W = 2; const val H = 3; const val PX = 4; const val PY = 5; const val PW = 6; const val PH = 7; const val GX = 8; const val GY = 9; const val GS = 10; const val NX = 11; const val NY = 12; const val NS = 13; const val AL = 14; const val PA = 15; const val GA = 16; const val NA = 17; const val RX = 18; const val RY = 19; const val RC = 20; const val RR = 21; const val LA = 22; const val LIVE = 23; const val FULL = 24 }
    private val vis = LinkedHashMap<String, Vis>(); private var cur: Frame? = null; private var old: Frame? = null
    val frame get() = cur
    /** An app being dragged, and how far from its place. */
    var lift: String? = null; var liftX = 0f; var liftY = 0f
    /** The app under the dragged one, about to become a folder. */
    var over: String? = null
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun ease(v: Vis, i: Int, t: Float) = lerp(v.a[i], v.b[i], t)

    private val nowhere by lazy { Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8)) }
    /** Tucks the date up under the clock where the clock came out smaller than its box. */
    fun settle(q: Derived, arr: Arrangement, now: Now): Arrangement {
        if (q.layout !in intArrayOf(0, 1, 4, 6, 8)) return arr
        pen.c = nowhere; pen.alpha = 1f; val low = arr.clock.y + Clock.draw(pen, q, arr.clock, now, q.accent) + 14; val y = arr.widgets.firstOrNull { it.type == "date" }?.y ?: return arr
        return if (low >= y) arr else Arrangement(arr.clock, arr.widgets.map { if (kotlin.math.abs(it.y - y) < 1) it.copy(y = low) else it }, arr.apps, arr.deco)
    }

    /** Starts from what is on screen at [t] and heads for [f]. */
    fun show(f: Frame, t: Float = 1f) {
        val u = t.coerceIn(0f, 1f); for (v in vis.values) { for (i in 0 until N) v.a[i] = ease(v, i, t); for (i in 0..3) v.ca[i] = mix(v.ca[i], v.cb[i], u.toDouble()) }
        vis.values.removeAll { it.going }; vis.values.forEach { it.going = true }
        f.arr.apps.forEachIndexed { i, s -> val it = f.items.getOrNull(i) ?: return@forEachIndexed; val fresh = it.key !in vis; val v = vis.getOrPut(it.key) { Vis(it) }; v.item = it; v.slot = s; v.going = false; aim(v, f.q, it, i, s); if (fresh) { v.b.copyInto(v.a); v.cb.copyInto(v.ca); v.a[AL] = 0f; v.a[Y] += 26f } }
        vis.values.forEach { if (it.going) { it.a.copyInto(it.b); it.ca.copyInto(it.cb); it.b[AL] = 0f; it.b[Y] += 14f } }
        old = cur; cur = f
    }

    private fun aim(v: Vis, q: Derived, item: Item, i: Int, s: Slot) {
        val b = v.b; val o = item.own ?: Own(); val z = if (s.band || s.plate == null) 1f else (o.size ?: 32) / 32f; val w = s.w.toFloat(); val h = s.h.toFloat()
        b[X] = s.x.toFloat(); b[Y] = s.y.toFloat(); b[W] = w; b[H] = h; val p = s.plate ?: Box(0.0, 0.0, s.w, s.h)
        val pw = p.w.toFloat() * z; val ph = p.h.toFloat() * z; b[PX] = p.x.toFloat() + (p.w.toFloat() - pw) / 2; b[PY] = p.y.toFloat() + (p.h.toFloat() - ph) / 2; b[PW] = pw; b[PH] = ph
        val g = s.glyph ?: Box(s.w / 2, s.h / 2, 0.0, 0.0); b[GS] = g.w.toFloat() * z; b[GX] = w / 2 + (g.x.toFloat() - w / 2) * z; b[GY] = h / 2 + (g.y.toFloat() - h / 2) * z
        val n = s.name; if (n != null) { b[NX] = n.x.toFloat(); b[NY] = n.y.toFloat(); b[NS] = n.size.toFloat() } else { b[NX] = w / 2; b[NY] = h; b[NS] = 11f }
        b[AL] = if (item.frozen) .38f else if (q.living > .1 && (item.idleDays ?: 0) > 14 && !s.band) .5f else 1f; b[PA] = if (s.plate != null) 1f else 0f; b[GA] = if (s.glyph != null) 1f else 0f; b[NA] = if (n != null) 1f else 0f
        val shape = if (s.band) Shape(0.0, 0.0, 0.0) else o.shape?.let { Engine.shape(it / 127.0) } ?: q.shape; val m = min(pw, ph); val r = min(shape.r, if (s.tile) .4 else 1.0).toFloat() * m
        if (s.hex) { b[RX] = pw / 2; b[RY] = ph / 4; b[RC] = shape.c.toFloat(); b[RR] = 0f } else { b[RX] = min(pw / 2, r); b[RY] = min(ph / 2, r); b[RC] = shape.c.toFloat(); b[RR] = shape.round.toFloat() }
        b[LIVE] = if (q.living > .05 && s.plate != null && !s.band && !s.tile && !s.hex && q.layout != 6) min(1f, (q.living * 1.3).toFloat()) else 0f
        val full = (o.icon ?: q.icon) == 7 || (item.art?.mono == null && item.art?.full != null && item.members.isEmpty()); b[FULL] = if (full && item.members.isEmpty() && item.art?.full != null) 1f else 0f
        paint(v.cb, q, i, s, o); b[LA] = if (v.cb[1] >= 0 && s.plate != null) 1f else 0f; if (v.cb[1] < 0) v.cb[1] = v.cb[0].coerceAtLeast(0); if (v.cb[0] < 0) { b[PA] = 0f; v.cb[0] = q.bg }
        if (b[FULL] == 1f && !s.band && !s.tile && !s.hex) { b[PA] = 0f; b[LA] = 0f }
    }

    /** fill, line, glyph, name. Below zero = none. */
    private fun paint(c: IntArray, q: Derived, i: Int, s: Slot, o: Own) {
        val ic = o.icon ?: q.icon; val own = o.color?.let { q.spectrum.getOrNull(it) }; val tile = s.tile || s.hex; var fill = -1; var line = -1; var glyph = q.ink
        if (s.band) { val set = intArrayOf(q.wash, q.accent, q.surface, q.second, mix(q.bg, q.ink, .92), mix(q.accent, q.bg, .45)); fill = own ?: if (ic <= 1) mix(q.bg, if (i % 2 == 1) q.wash else q.surface, .4 + i * .1) else set[(i + q.seed % 6) % 6]; glyph = Engine.textOn(fill, q); c[0] = fill; c[1] = -1; c[2] = glyph; c[3] = glyph; return }
        when (ic) {
            0 -> { fill = if (tile) mix(q.bg, q.ink, .05) else -1; glyph = own ?: q.ink }
            1 -> { line = own ?: mix(q.bg, q.ink, .55); glyph = own ?: q.ink }
            3 -> { fill = own ?: q.ink; glyph = Engine.textOn(fill, q) }
            4 -> { fill = own ?: q.accent; glyph = Engine.textOn(fill, q) }
            5 -> { fill = own ?: q.spectrum[(i * 5 + q.seed) % 6]; glyph = Engine.textOn(fill, q) }
            6 -> { fill = mix(q.bg, own ?: q.ink, .1); line = mix(q.bg, own ?: q.ink, .34); glyph = own ?: q.ink }
            else -> { fill = if (own != null) mix(q.bg, own, .3) else q.surface; glyph = own ?: q.ink }
        }
        c[0] = fill; c[1] = line; c[2] = glyph; c[3] = if (s.name?.inside == true) glyph else q.ink
    }

    private val z = Path(); private val z2 = Path()
    fun draw(canvas: Canvas, density: Float, t: Float) {
        val f = cur ?: return; val u = t.coerceIn(0f, 1f); pen.c = canvas; canvas.save(); canvas.scale(density, density)
        val o = old.takeIf { u < 1 }; val same = o != null && o.q.layout == f.q.layout
        if (o != null && !same) under(o, f, (1 - u * 2).coerceAtLeast(0f), 1f, null); under(f, f, if (o == null || same) 1f else (u * 2 - 1).coerceAtLeast(0f), u, if (same) o else null)
        for (pass in 0..1) for (v in vis.values) if (v.slot.band == (pass == 0) && v.item.key != lift) item(f.q, v, t, u)
        vis[lift]?.let { item(f.q, it, t, u) }
        clock(f, o, u); pen.alpha = 1f; canvas.restore()
    }

    /** Lines, widgets and panels behind the apps. With [from], widgets slide from where they were. */
    private fun under(f: Frame, now: Frame, a: Float, u: Float, from: Frame?) {
        if (a <= 0) return; pen.alpha = a; val q = f.q; f.arr.deco.forEach { Widgets.deco(pen, q, it, now.data.of["battery"]?.share ?: 0f) }
        f.arr.clock.panel?.let { pen.shape(it.x.toFloat(), it.y.toFloat(), it.w.toFloat(), it.h.toFloat(), q.shape, if (q.icon <= 1) null else q.wash, if (q.icon == 1 || q.icon == 6) ink(q, .4) else null, maxR = .22) }
        f.arr.widgets.forEach { w -> val p = from?.arr?.widgets?.find { it.type == w.type && it.kind == w.kind } ?: w; pen.c.save(); pen.c.translate(lerp(p.x.toFloat(), w.x.toFloat(), u), lerp(p.y.toFloat(), w.y.toFloat(), u)); Widgets.draw(pen, q, w, now.now, now.data, now.shows(w)); pen.c.restore() }
    }
    private fun clock(f: Frame, o: Frame?, u: Float) {
        fun put(k: Frame, a: Float, x: Double, y: Double) { if (a <= 0) return; pen.alpha = a; pen.c.save(); pen.c.translate(x.toFloat(), y.toFloat()); Clock.draw(pen, k.q, k.arr.clock, f.now, k.clockAccent); pen.c.restore() }
        val c = f.arr.clock; if (o == null) return put(f, 1f, c.x, c.y); val p = o.arr.clock; val x = Engine.lerp(p.x, c.x, u.toDouble()); val y = Engine.lerp(p.y, c.y, u.toDouble())
        if (o.q.clock == f.q.clock && o.q.font == f.q.font) put(f, 1f, x, y) else { put(o, (1 - u * 2).coerceAtLeast(0f), x, y); put(f, (u * 2 - 1).coerceAtLeast(0f), x, y) }
    }

    private fun item(q: Derived, v: Vis, t: Float, u: Float) {
        val a = ease(v, AL, u).coerceIn(0f, 1f); if (a <= .01f) return; val up = v.item.key == lift; val x = ease(v, X, t) + (if (up) liftX else 0f); val y = ease(v, Y, t) + (if (up) liftY else 0f); val c = pen.c; c.save(); c.translate(x, y); if (up || v.item.key == over) c.scale(1.12f, 1.12f, v.b[W] / 2, v.b[H] / 2); pen.alpha = a; val i = v.item
        fun col(k: Int) = if (u >= 1) v.cb[k] else mix(v.ca[k], v.cb[k], u.toDouble())
        val px = ease(v, PX, t); val py = ease(v, PY, t); val pw = max(1f, ease(v, PW, t)); val ph = max(1f, ease(v, PH, t))
        val pa = ease(v, PA, u); val la = ease(v, LA, u); val full = ease(v, FULL, u); z.reset(); Outline.add(z, px, py, pw, ph, ease(v, RX, t).coerceIn(0f, pw / 2), ease(v, RY, t).coerceIn(0f, ph / 2), ease(v, RC, u), ease(v, RR, u))
        if (pa > 0) { pen.alpha = a * pa; pen.path(z, col(0)) }; if (la > 0 && pa + la > 0) { pen.alpha = a * la; pen.pathLine(z, col(1), 1.4f) }
        val gs = ease(v, GS, t); val ga = ease(v, GA, u); pen.alpha = a * ga
        if (ga > 0 && gs > 1) {
            val gx = ease(v, GX, t); val gy = ease(v, GY, t)
            if (i.members.isNotEmpty()) { val s = gs * .46f; i.members.take(4).forEachIndexed { k, m -> val mx = gx + (k % 2) * (gs - s); val my = gy + (k / 2) * (gs - s); m?.mono?.let { pen.symbol(it, mx, my, s, col(2)) } ?: m?.full?.let { pen.picture(it, mx, my, s, s, null) } ?: pen.dot(mx + s / 2, my + s / 2, s * .3f, col(2)) } }
            else {
                val art = i.art; val mono = art?.mono; val pic = art?.full
                if (full > 0 && pic != null) { pen.alpha = a * ga * full; val inside = v.b[PA] > .5f || max(pw, ph) > min(pw, ph) * 1.3f; if (inside) { z2.reset(); Outline.add(z2, gx - gs * .15f, gy - gs * .15f, gs * 1.3f, gs * 1.3f, q.shape); pen.picture(pic, gx - gs * .15f, gy - gs * .15f, gs * 1.3f, gs * 1.3f, z2) } else pen.picture(pic, px, py, pw, ph, z) }
                if (full < 1) { pen.alpha = a * ga * (1 - full); if (mono != null) pen.symbol(mono, gx, gy, gs, col(2)) else letter(q, i, gx, gy, gs, col(2)) }
            }
        }
        val lv = ease(v, LIVE, u); if (lv > 0) { pen.alpha = a * lv; val cx = px + pw / 2; val cy = py + ph / 2; val R = max(pw, ph) / 2 + 3.5f; i.used?.let { pen.arc(cx, cy, R, it, q.accent, 2f) }; i.grew?.let { pen.arc(cx, cy, R + 3.4f, it, q.second, 2f) } }
        if (i.alerts && pa + la + full > 0) { pen.alpha = a; val r = (gs * .13f).coerceIn(3.5f, 6f); val dx = if (v.slot.band) ease(v, GX, t) - r * 2.2f else if (v.slot.hex) px + pw * .84f else px + pw - ease(v, RX, t) * .293f - r * .3f; val dy = if (v.slot.band) ease(v, GY, t) + gs / 2 else if (v.slot.hex) py + ph * .17f else py + ease(v, RY, t) * .293f + r * .3f; if (!v.slot.band) pen.dot(dx, dy, r + 1.6f, q.bg); pen.dot(dx, dy, r, if (Engine.contrast(q.accent, col(0)) > 1.6) q.accent else q.second) }
        val na = ease(v, NA, u); if (na > 0) { pen.alpha = a * na; val s = v.slot.name; val big = s?.big == true; val name = if (q.layout == 10) i.name.lowercase() else i.name; pen.label(name, ease(v, NX, t), ease(v, NY, t), ease(v, NS, t), col(3), s?.align ?: 'm', if (big) pen.display(q) else pen.words(q), s?.w?.toFloat() ?: 90f) 
            if (i.alerts && pa + la + full == 0f && s != null) pen.dot(if (s.align == 'e') -10f + v.b[W] + 18f else -10f, ease(v, NY, t) + ease(v, NS, t) * .6f, 3.5f, q.accent) }
        val meta = v.slot.meta; if (meta != null && !v.going && i.meta.isNotEmpty()) { pen.alpha = a * u; pen.label(i.meta, meta.x.toFloat(), meta.y.toFloat(), meta.size.toFloat(), if ((i.used ?: 0f) > .6f) q.accent else q.muted, 'e', pen.words(q), meta.w.toFloat()) }
        c.restore()
    }
    /** One app's icon on its own, as this look draws it: for lists, menus and pictures. */
    fun icon(canvas: Canvas, scale: Float, q: Derived, i: Item, n: Int, size: Double) {
        val v = Vis(i); v.slot = Slot(0.0, 0.0, size, size, Box(0.0, 0.0, size, size), Box(size * .24, size * .24, size * .52, size * .52), null); aim(v, q, i, n, v.slot); v.b[LIVE] = 0f; v.b[AL] = 1f; v.b.copyInto(v.a); v.cb.copyInto(v.ca)
        pen.c = canvas; canvas.save(); canvas.scale(scale, scale); item(q, v, 1f, 1f); canvas.restore(); pen.alpha = 1f
    }
    /** For an app with no usable symbol: its first letter in the look's own type. */
    private fun letter(q: Derived, i: Item, x: Float, y: Float, s: Float, rgb: Int) { val t = i.name.trim().let { if (it.isEmpty()) "?" else it.substring(0, it.offsetByCodePoints(0, 1)).uppercase() }; val f = pen.display(q); pen.label(t, x + s / 2, y - s * .1f, s, rgb, 'm', f, s * 1.3f) }
}
