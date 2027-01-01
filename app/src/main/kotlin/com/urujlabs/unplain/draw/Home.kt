package com.urujlabs.unplain.draw

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.core.Engine.mix
import kotlin.math.*

/** An app's picture: [mono] is its symbol as a white mask, [full] its real icon as a square picture. */
class Art(val mono: Bitmap?, val full: Bitmap?) {
    /** How light the picture's own background is, 0 to 1, and whether what stands on it is lighter still, and by how much. For showing it in two colours. */
    val ground: Triple<Float, Boolean, Float> by lazy { val b = full ?: return@lazy Triple(0f, true, 1f); val n = 24; val s = Bitmap.createScaledBitmap(b, n, n, true); var rim = 0f; var k = 0; var up = 0f; val seen = BooleanArray(n * n); val l = FloatArray(n * n) { val c = s.getPixel(it % n, it / n); seen[it] = c ushr 24 > 127; ((c shr 16 and 255) * .3f + (c shr 8 and 255) * .59f + (c and 255) * .11f) / 255 }
        for (i in l.indices) { val x = i % n; val y = i / n; if (x in 2..3 || y in 2..3 || x in n - 4..n - 3 || y in n - 4..n - 3) if (x in 2..n - 3 && y in 2..n - 3) { rim += l[i]; k++ } }; rim /= k; for (i in l.indices) { val x = i % n; val y = i / n; if (x in 5..n - 6 && y in 5..n - 6) (l[i] - rim).let { up += it * abs(it) } }; 
        // a picture can go past its own background both ways. Then the far end is the ground, or that part would come out black or white
        val on = l.indices.filter { seen[it] }.map { l[it] }.sorted(); if (on.isEmpty()) return@lazy Triple(rim, up >= 0, .2f); fun part(f: Float) = on[(on.size * f).toInt().coerceAtMost(on.size - 1)]
        val low = part(.04f); val high = part(.96f); val base = if (up >= 0) (if (rim - low > .12f) low else rim) else (if (high - rim > .12f) high else rim); Triple(base, up >= 0, (if (up >= 0) part(.97f) - base else base - part(.03f)).coerceIn(.2f, 1f)) }
}
/** One thing on the home screen, with what the phone said about it. Shares are 0..1; null = not known. [badge] is null for none, empty for a dot, else a number. */
class Item(val key: String, val name: String, val art: Art?, val own: Own?, val used: Float? = null, /** It takes much more storage than days ago, and someone wants to see that. */ val grew: Boolean = false, val idleDays: Int? = null, val alerts: Boolean = false, val frozen: Boolean = false, val members: List<Art?> = emptyList(), val meta: String = "", val badge: String? = null, val resting: Boolean = false,
    /** The font and size of the name, where it has its own. */ val face: Int? = null, val text: Int? = null, /** A place without an app: it may be waiting for one, or its app is away for a moment. */ val gap: Boolean = false, val away: Boolean = false, /** What it has to show where it is large enough. */ val news: News? = null, /** Two apps made into something new, and a person's picture where it is one. */ val fused: Boolean = false, val photo: Bitmap? = null, /** What the level under its icon shows, null for none. */ val level: Float? = null, /** How strongly a hollow ring shows: something came, is out of sight, and the app wasn't opened since. */ val left: Float? = null) {
    /** The same with another size, while someone drags its edge. */
    fun sized(n: Int) = Item(key, name, art, (own ?: Own()).copy(size = n, push = true), used, grew, idleDays, alerts, frozen, members, meta, badge, resting, face, text, gap, away, news, fused, photo, level, left)
    /** What fits into a tile of that size, or null when it has nothing to say or no room for it. */
    fun room(q: Derived, w: Double, h: Double): Grow.Room? = news?.let { Grow.room(w, h, q.textSize * (text ?: 32) / 32, it.kind, it.acts.size, it.cover != null) }
    companion object { /** What the coloured marks say, for someone who listens. */ fun marks(badge: String?, left: Float?) = if (badge != null) ", " + waiting(badge) else if (left != null) ", missed notifications" else ""
        fun waiting(b: String) = if (b.isEmpty()) "new notification" else if (b == "1") "1 notification" else "$b notifications" }
}

/** Everything needed to draw one state of the home screen. */
class Frame(val q: Derived, val arr: Arrangement, val items: List<Item>, val now: Now, val data: Readings, val picks: Map<String, String> = emptyMap(), val clockColor: Int? = null, val trims: Map<String, Trim> = emptyMap(), /** Whether empty places show a box to press, or only do while someone edits. */ val boxes: Boolean = true) {
    private val worn = HashMap<String, Derived>()
    /** The look as one piece wears it. */
    fun q(id: String): Derived = trims[id]?.let { t -> worn.getOrPut(id) { Engine.trim(q, t) } } ?: q
    fun off(id: String) = trims[id]?.off == true
    val clockAccent get() = clockColor?.let { q.spectrum.getOrNull(it) } ?: q.accent
    fun shows(w: WidgetSlot) = picks[w.type + w.kind] ?: Widgets.DEFAULTS[w.type] ?: w.type
}

/**
 * Draws the home screen. Apps are kept from look to look and moved, never swapped, so a change flies into place.
 * Nothing here runs a clock of its own: [t] goes from 0 to 1 while something changes and then stays put.
 */
class HomePainter(val pen: Pen) {
    private class Vis(var item: Item) { lateinit var slot: Slot; /** What it said before. */ var was: Pair<News, Slot>? = null; val a = FloatArray(N); val b = FloatArray(N); val ca = IntArray(4); val cb = IntArray(4); var going = false }
    private companion object { const val N = 25; const val X = 0; const val Y = 1; const val W = 2; const val H = 3; const val PX = 4; const val PY = 5; const val PW = 6; const val PH = 7; const val GX = 8; const val GY = 9; const val GS = 10; const val NX = 11; const val NY = 12; const val NS = 13; const val AL = 14; const val PA = 15; const val GA = 16; const val NA = 17; const val RX = 18; const val RY = 19; const val RC = 20; const val RR = 21; const val LA = 22; const val LIVE = 23; const val FULL = 24 }
    private val vis = LinkedHashMap<String, Vis>(); private var cur: Frame? = null; private var old: Frame? = null
    val frame get() = cur
    /** An app being dragged, and how far from its place. */
    var lift: String? = null; var liftX = 0f; var liftY = 0f
    /** Pieces that lie around: how far each is from its place, and how far it has turned. */
    var loose: Map<String, FloatArray>? = null
    /** What of an app would fall: its shape, or in a look of words the word itself with its symbol. Nothing for a stripe across the whole screen. */
    fun solid(q: Derived, i: Item, s: Slot): android.graphics.RectF? { if (s.band) return null; s.plate?.let { return android.graphics.RectF(it.x.toFloat(), it.y.toFloat(), (it.x + it.w).toFloat(), (it.y + it.h).toFloat()) }; val n = s.name ?: return null; val f = n.size.toFloat() * (i.text ?: 32) / 32; val w = min(pen.width(called(q, i), face(q, i, n.big), f), n.w.toFloat()); val x = if (n.align == 'e') n.x.toFloat() - w else if (n.align == 'm') n.x.toFloat() - w / 2 else n.x.toFloat(); val y = n.y.toFloat() + f * .6f
        val r = android.graphics.RectF(x, y - f * .5f, x + w, y + f * .5f); s.glyph?.let { g -> r.union(g.x.toFloat(), g.y.toFloat(), (g.x + g.w).toFloat(), (g.y + g.h).toFloat()) }; return r }
    private fun called(q: Derived, i: Item) = if (q.layout == 10) i.name.lowercase() else i.name
    private fun face(q: Derived, i: Item, big: Boolean): android.graphics.Typeface { val own = i.face?.let { Engine.FACES.getOrNull(it) }; return if (own != null) pen.type.face(own.name, if (big) own.weight else own.small) else if (big) pen.display(q) else pen.words(q) }
    /** The app under the dragged one, about to become a folder. */
    var over: String? = null
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun ease(v: Vis, i: Int, t: Float) = lerp(v.a[i], v.b[i], t)

    private val nowhere by lazy { Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8)) }
    /** Where everything on home goes, with whatever was moved, resized or taken away, and the items in the order of their slots. */
    fun compose(q: Derived, items: List<Item>, now: Now, trims: Map<String, Trim>, nudges: Map<String, Nudge>, stretch: Map<String, Stretch>, cells: Map<String, Cell>, w: Double, h: Double, top: Double, bot: Double): Pair<Arrangement, List<Item>> {
        if (q.layout == Grid.LAYOUT) { val l = items.filter { it.key in cells }; return grown(q, settle(q, Grid.arrange(q, cells, l.map { it.key }, w, h, top, bot, q.cols, q.rows), now, trims), l) to l }
        return grown(q, Layouts.moved(settle(q, Layouts.arrangeWide(q, w, h, items.size, top, bot), now, trims), q.layout, items.map { it.key }, nudges, w, h, stretch, q, top, bot, items.filter { it.own?.push == true && (it.own.size ?: 32) > 32 }.associate { it.key to it.own!!.size!! / 32.0 }), items) to items
    }
    /** Lets every tile that is large enough, and whose app has something new, make room for it. */
    private fun grown(q: Derived, a: Arrangement, items: List<Item>): Arrangement = if (items.none { it.news != null }) a else Arrangement(a.clock, a.widgets, a.apps.mapIndexed { i, s -> items.getOrNull(i)?.let { dress(q, it, s) } ?: s }, a.deco, a.boxes, a.crowded)
    fun dress(q: Derived, i: Item, s: Slot): Slot { if (i.news == null || !s.tile) return s; val z = ((i.own?.size ?: 32) / 32.0).coerceAtMost(1.44); val t = if (z <= 1) s else s.copy(x = s.x - s.w * (z - 1) / 2, y = s.y - s.h * (z - 1) / 2, w = s.w * z, h = s.h * z, plate = Box(0.0, 0.0, s.w * z, s.h * z)); val r = i.room(q, t.w, t.h) ?: return s; val d = Grow.dress(t, r); return if (i.badge.isNullOrEmpty() || d.name == null) d else d.copy(name = d.name!!.let { it.copy(w = it.w - 20) }) }
    /** Tucks the date up under the clock where the clock came out smaller than its box, and leaves out what someone took away. */
    fun settle(q: Derived, arr: Arrangement, now: Now, trims: Map<String, Trim> = emptyMap()): Arrangement {
        val gone = Clock.dated(q) || q.dateAt == 0; val off = trims["clock"]?.off == true
        val a = if (!off && !gone && trims.values.none { it.off }) arr else Arrangement(if (off) arr.clock.copy(off = true) else arr.clock, arr.widgets.filter { !(gone && it.type == "date") && trims[it.type + it.kind]?.off != true }, arr.apps, arr.deco, arr.boxes)
        if (q.layout !in intArrayOf(0, 1, 4, 6, 8) || off) return a
        val y = a.widgets.firstOrNull { it.type == "date" }?.y ?: return a; pen.c = nowhere; pen.alpha = 1f; val low = a.clock.y + Clock.draw(pen, Engine.trim(q, trims["clock"]), a.clock, now, q.accent) + 14
        return if (low >= y) a else Arrangement(a.clock, a.widgets.map { if (kotlin.math.abs(it.y - y) < 1) it.copy(y = low) else it }, a.apps, a.deco, a.boxes)
    }

    /** Starts from what is on screen at [t] and heads for [f]. */
    fun show(f: Frame, t: Float = 1f) {
        val u = t.coerceIn(0f, 1f); for (v in vis.values) { for (i in 0 until N) v.a[i] = ease(v, i, t); for (i in 0..3) v.ca[i] = mix(v.ca[i], v.cb[i], u.toDouble()) }
        vis.values.removeAll { it.going }; vis.values.forEach { it.going = true }
        f.arr.apps.forEachIndexed { i, s -> val it = f.items.getOrNull(i) ?: return@forEachIndexed; val fresh = it.key !in vis; val v = vis.getOrPut(it.key) { Vis(it) }; v.was = if (!fresh && v.item.news != it.news && v.slot.grow > 0) v.item.news?.let { n -> n to v.slot } else null; v.item = it; v.slot = s; v.going = false; aim(v, f.q, it, i, s); if (it.gap && !f.boxes) v.b[AL] = 0f; if (fresh) { v.b.copyInto(v.a); v.cb.copyInto(v.ca); v.a[AL] = 0f; v.a[Y] += 26f } }
        vis.values.forEach { if (it.going) { it.a.copyInto(it.b); it.ca.copyInto(it.cb); it.b[AL] = 0f; it.b[Y] += 14f } }
        old = cur; cur = f
    }

    /** The piece under a finger. It follows at once, while the others glide. */
    var held: String? = null
    fun follow(f: Frame, key: String) { cur = f; val i = f.items.indexOfFirst { it.key == key }; val s = f.arr.apps.getOrNull(i) ?: return; val v = vis[key] ?: return; v.slot = s; aim(v, f.q, v.item, i, s); v.b.copyInto(v.a); v.cb.copyInto(v.ca) }

    /** Where a piece belongs. [most] is how big someone's own size may make it. In a list the neighbours are close, so there it can only grow a little. */
    private fun aim(v: Vis, q: Derived, item: Item, i: Int, s: Slot, most: Float = 9f) {
        val b = v.b; val o = item.own ?: Own(); val z = if (s.band || s.plate == null || s.grow > 0) 1f else min((o.size ?: 32) / 32f, if (s.tile || s.hex) min(most, 1.44f) else most); val w = s.w.toFloat(); val h = s.h.toFloat()
        b[X] = s.x.toFloat(); b[Y] = s.y.toFloat(); b[W] = w; b[H] = h; val p = s.plate ?: Box(0.0, 0.0, s.w, s.h)
        val pw = p.w.toFloat() * z; val ph = p.h.toFloat() * z; val mx = if (s.plate == null) w / 2 else (p.x + p.w / 2).toFloat(); val my = if (s.plate == null) h / 2 else (p.y + p.h / 2).toFloat(); b[PX] = p.x.toFloat() + (p.w.toFloat() - pw) / 2; b[PY] = p.y.toFloat() + (p.h.toFloat() - ph) / 2; b[PW] = pw; b[PH] = ph
        val g = s.glyph ?: Box(s.w / 2, s.h / 2, 0.0, 0.0); b[GS] = g.w.toFloat() * z; b[GX] = mx + (g.x.toFloat() - mx) * z; b[GY] = my + (g.y.toFloat() - my) * z
        val n = s.name; if (n != null) { b[NX] = n.x.toFloat(); val k = if (most < 9f) 1f else (item.text ?: 32) / 32f; val more = n.size.toFloat() * (k - 1)
            // a much larger icon pushes its name down, and a larger name grows from its middle, or upwards at the foot of a tile
            b[NY] = n.y.toFloat() + (if (n.inside || s.plate == null) 0f else max(0f, (ph - p.h.toFloat()) / 2 - 3) * (((o.size ?: 32) - 46) / 6f).coerceIn(0f, 1f)) - (if (n.align != 'm') more * .6f else if (n.inside) more else 0f); b[NS] = n.size.toFloat() + more } else { b[NX] = w / 2; b[NY] = h; b[NS] = 11f }
        b[AL] = if (item.away) .3f else if (item.gap) .62f else if (item.frozen) .38f else 1f; b[PA] = if (s.plate != null) 1f else 0f; b[GA] = if (s.glyph != null) 1f else 0f; b[NA] = if (n != null) 1f else 0f
        val shape = if (s.band) Shape(0.0, 0.0, 0.0) else o.shape?.let { Engine.shape(it / 127.0) } ?: q.shape; val m = min(pw, ph); val r = min(min(shape.r, if (s.tile) .4 else 1.0).toFloat() * m, if (s.grow > 0) 26f else m)
        if (s.hex) { b[RX] = pw / 2; b[RY] = ph / 4; b[RC] = shape.c.toFloat(); b[RR] = 0f } else { b[RX] = min(pw / 2, r); b[RY] = min(ph / 2, r); b[RC] = shape.c.toFloat(); b[RR] = shape.round.toFloat() }
        b[LIVE] = if (q.living > .05 && s.plate != null && !s.band && !s.tile && !s.hex && !item.gap && !item.away && q.layout != 6 && (q.layout != Grid.LAYOUT || s.w >= 56)) (q.living * 1.3).toFloat().coerceIn(.7f, 1f) else 0f
        val full = (o.icon ?: q.icon) == 7 || (item.art?.mono == null && item.art?.full != null && item.members.isEmpty()); b[FULL] = if (full && item.members.isEmpty() && item.art?.full != null) 1f else 0f
        paint(v.cb, q, i, s, o); b[LA] = if (v.cb[1] >= 0 && s.plate != null) 1f else 0f; if (v.cb[1] < 0) v.cb[1] = v.cb[0].coerceAtLeast(0); if (v.cb[0] < 0) { b[PA] = 0f; v.cb[0] = q.bg }
        if (b[FULL] == 1f && !s.band && !s.tile && !s.hex && !((o.icon ?: q.icon) != 7 && s.name?.inside == true)) { b[PA] = 0f; if ((o.icon ?: q.icon) == 7) b[LA] = 0f }
        if (item.gap || item.away) { b[PA] = 0f; b[LA] = if (s.plate == null) 0f else 1f; b[FULL] = 0f; v.cb[1] = q.ink; v.cb[2] = q.ink; v.cb[3] = q.ink }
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
    /** Draws home, everything on it but the clock, or only the clock: in looks with seconds, that one is drawn far more often than the rest. */
    fun draw(canvas: Canvas, density: Float, t: Float, part: Part = Part.ALL) {
        val f = cur ?: return; val u = t.coerceIn(0f, 1f); pen.c = canvas; canvas.save(); canvas.scale(density, density); pen.halo = if (f.q.wall == 11) f.q.bg else null
        if (part == Part.CLOCK) { clock(f, null, 1f); pen.alpha = 1f; pen.halo = null; canvas.restore(); return }
        val o = old.takeIf { u < 1 }; val same = o != null && o.q.layout == f.q.layout
        if (o != null && !same) under(o, f, (1 - u * 2).coerceAtLeast(0f), 1f, null); under(f, f, if (o == null || same) 1f else (u * 2 - 1).coerceAtLeast(0f), u, if (same) o else null)
        for (pass in 0..1) for (v in vis.values) if (v.slot.band == (pass == 0) && v.item.key != lift && v.item.key != held) item(f.q, v, t, u)
        vis[held]?.let { if (it.item.key != lift) item(f.q, it, t, u) }
        vis[lift]?.let { item(f.q, it, t, u) }
        if (part == Part.ALL) clock(f, o, u); pen.alpha = 1f; pen.halo = null; canvas.restore()
    }
    enum class Part { ALL, REST, CLOCK }
    /** The second to show, for looks whose clock has them. */
    var second: Int? = null

    /** Lines, widgets and panels behind the apps. With [from], widgets slide from where they were. */
    private fun under(f: Frame, now: Frame, a: Float, u: Float, from: Frame?) {
        if (a <= 0) return; pen.alpha = a; val q = f.q; f.arr.deco.forEach { Widgets.deco(pen, q, it, now.data.of["battery"]?.share ?: 0f) }
        f.arr.clock.panel?.takeIf { !f.arr.clock.off }?.let { pen.shape(it.x.toFloat(), it.y.toFloat(), it.w.toFloat(), it.h.toFloat(), q.shape, if (q.icon <= 1) null else q.wash, if (q.icon == 1 || q.icon == 6) ink(q, .4) else null, maxR = .22) }
        f.arr.widgets.forEach { w -> val p = from?.arr?.widgets?.find { it.type == w.type && it.kind == w.kind && it.type + it.kind != held } ?: w; pen.c.save(); pen.c.translate(lerp(p.x.toFloat(), w.x.toFloat(), u), lerp(p.y.toFloat(), w.y.toFloat(), u)); /* while home shows an earlier hour, what only knows the present steps back */ pen.alpha = if (now.now.past && w.type != "date" && w.type != "prompt") a * .22f else a; Widgets.draw(pen, f.q(w.type + w.kind), w, now.now, now.data, now.shows(w), plain = q.textSize); pen.c.restore() }
    }
    private fun clock(f: Frame, o: Frame?, u: Float) {
        fun put(k: Frame, a: Float, x: Double, y: Double) { if (a <= 0) return; pen.alpha = a; pen.c.save(); pen.c.translate(x.toFloat(), y.toFloat()); Clock.draw(pen, k.q("clock"), k.arr.clock, if (second != null) f.now.at(second) else f.now, k.clockAccent); pen.c.restore() }
        val c = f.arr.clock; if (o == null || held == "clock") return put(f, 1f, c.x, c.y); val p = o.arr.clock; val x = Engine.lerp(p.x, c.x, u.toDouble()); val y = Engine.lerp(p.y, c.y, u.toDouble())
        if (o.q.clock == f.q.clock && o.q.font == f.q.font && o.trims["clock"]?.font == f.trims["clock"]?.font) put(f, 1f, x, y) else { put(o, (1 - u * 2).coerceAtLeast(0f), x, y); put(f, (u * 2 - 1).coerceAtLeast(0f), x, y) }
    }

    private fun item(q: Derived, v: Vis, t: Float, u: Float) {
        val a = ease(v, AL, u).coerceIn(0f, 1f); if (a <= .01f) return; val up = v.item.key == lift; val far = loose?.get(v.item.key); val x = ease(v, X, t) + (if (up) liftX else 0f) + (far?.get(0) ?: 0f); val y = ease(v, Y, t) + (if (up) liftY else 0f) + (far?.get(1) ?: 0f); val c = pen.c; c.save(); c.translate(x, y); if (up || v.item.key == over) c.scale(1.12f, 1.12f, v.b[W] / 2, v.b[H] / 2); pen.alpha = a; val i = v.item
        fun col(k: Int) = if (u >= 1) v.cb[k] else mix(v.ca[k], v.cb[k], u.toDouble())
        val px = ease(v, PX, t); val py = ease(v, PY, t); val pw = max(1f, ease(v, PW, t)); val ph = max(1f, ease(v, PH, t)); if (far != null) { val r = if (v.slot.plate == null) solid(q, i, v.slot) else null; c.rotate(Math.toDegrees(far[2].toDouble()).toFloat(), r?.centerX() ?: (px + pw / 2), r?.centerY() ?: (py + ph / 2)) }
        val pa = ease(v, PA, u); val la = ease(v, LA, u); val full = ease(v, FULL, u); z.reset(); Outline.add(z, px, py, pw, ph, ease(v, RX, t).coerceIn(0f, pw / 2), ease(v, RY, t).coerceIn(0f, ph / 2), ease(v, RC, u), ease(v, RR, u))
        if (pa > 0) { pen.alpha = a * pa; pen.path(z, col(0)) }; if (la > 0 && pa + la > 0) { pen.alpha = a * la; pen.pathLine(z, col(1), 1.4f, if (i.gap || i.away) dashes else null) }
        val gs = ease(v, GS, t); val ga = ease(v, GA, u); pen.alpha = a * ga
        if (ga > 0 && gs > 1 && !(v.slot.grow == Grow.LINE && i.news?.cover != null && u >= 1f)) {
            val gx = ease(v, GX, t); val gy = ease(v, GY, t)
            if (i.gap) { val r = min(gs, 30f) * .3f; val x0 = gx + gs / 2; val y0 = gy + gs / 2; pen.stroke(x0 - r, y0, x0 + r, y0, col(2), 1.8f, q.roundCaps); pen.stroke(x0, y0 - r, x0, y0 + r, col(2), 1.8f, q.roundCaps) } else if (i.away) Unit
            else if (i.photo != null) { val o = .3f; val k = gs * (1 + 2 * o); z2.reset(); Outline.add(z2, gx - gs * o, gy - gs * o, k, k, if (v.slot.hex) Shape(.5, 0.0, 1.0) else q.shape); pen.picture(i.photo, gx - gs * o, gy - gs * o, k, k, z2); i.members.firstOrNull()?.let { m -> val s = gs * .52f; val bx = gx + gs * .86f; val by = gy + gs * .86f; pen.dot(bx + s / 2, by + s / 2, s * .74f, if (pa > .5f) col(0) else q.bg); m.mono?.let { pen.symbol(it, bx, by, s, if (pa > .5f) col(2) else q.ink) } ?: m.full?.let { pen.picture(it, bx, by, s, s, null) } } }
            else if (i.fused && i.members.size == 2) { val s = gs * .72f; val r = gs * .16f; i.members.forEachIndexed { k, m -> val mx = gx + (if (k == 0) -r else gs - s + r); val my = gy + (if (k == 0) -r else gs - s + r); if (k == 1) pen.dot(mx + s / 2, my + s / 2, s * .62f, if (pa > .5f) col(0) else q.bg); m?.mono?.let { pen.symbol(it, mx, my, s, col(2)) } ?: m?.full?.let { pen.picture(it, mx, my, s, s, null) } ?: pen.dot(mx + s / 2, my + s / 2, s * .3f, col(2)) } }
            else if (i.members.isNotEmpty()) { val n = if (gs > 58 && i.members.size > 4) 3 else 2; val s = gs * (if (n == 3) .28f else .46f); val step = (gs - s) / (n - 1); i.members.take(n * n).forEachIndexed { k, m -> val mx = gx + (k % n) * step; val my = gy + (k / n) * step; m?.mono?.let { pen.symbol(it, mx, my, s, col(2)) } ?: m?.full?.let { pen.picture(it, mx, my, s, s, null) } ?: pen.dot(mx + s / 2, my + s / 2, s * .3f, col(2)) } }
            else {
                val art = i.art; val mono = art?.mono; val pic = art?.full
                if (full > 0 && pic != null) { pen.alpha = a * ga * full; pen.tones = if ((i.own?.icon ?: q.icon) == 7) null else tones(q, col(0), col(2), v.slot, art.ground); val inside = v.b[PA] > .5f || (pen.tones != null && v.slot.name?.inside == true) || max(pw, ph) > min(pw, ph) * 1.3f; if (inside) { z2.reset(); val o = if (v.slot.hex) .02f else if (pen.tones == null) .15f else .3f; val k = gs * (1 + 2 * o); Outline.add(z2, gx - gs * o, gy - gs * o, k, k, q.shape); pen.picture(pic, gx - gs * o, gy - gs * o, k, k, z2) } else pen.picture(pic, px, py, pw, ph, z); pen.tones = null }
                if (full < 1) { pen.alpha = a * ga * (1 - full); if (mono != null) pen.symbol(mono, gx, gy, gs, col(2)) else letter(q, i, gx, gy, gs, col(2)) }
            }
        }
        val lv = ease(v, LIVE, u); if (lv > 0 && i.level != null) level(q, px + pw / 2, py + ph + 4.6f, (pw * .62f).coerceIn(18f, 44f), i.level, a * lv)
        val onIcon = ga > .5f && v.slot.meta == null; val bare = onIcon && pa + la + full <= 0
        val mark = i.badge ?: if (i.left != null) HOLLOW else null; if (mark != null && onIcon) {
            pen.alpha = a; val r = (gs * .15f).coerceIn(4f, 7f); val wide = mark.isNotEmpty() && mark != HOLLOW; val rr = pip(gs, wide || mark == HOLLOW) * (if (mark == HOLLOW) .82f else 1f)
            val dx = if (v.slot.band) ease(v, GX, t) - badgeWide(if (wide) mark else "", rr) / 2 - rr else if (bare) ease(v, GX, t) + gs + r * .4f else if (v.slot.hex) px + pw * .82f else px + pw - ease(v, RX, t) * .293f - r * .3f; val dy = if (v.slot.band) ease(v, GY, t) + gs / 2 else if (bare) ease(v, GY, t) else if (v.slot.hex) py + ph * .18f else py + ease(v, RY, t) * .293f + r * .3f
            // a long number leans in over its own icon, not out over the next one
            val lean = if (wide && !v.slot.band) (badgeWide(if (wide) mark else "", rr) / 2 - rr).coerceAtLeast(0f) * .75f else 0f
            badge(q, mark, dx - lean, dy, rr, if (v.slot.band) null else q.bg, col(0), i.left ?: 1f, a)
        }
        if (i.resting && !i.frozen && onIcon && !v.slot.band) { pen.alpha = a; val r = (gs * .2f).coerceIn(5.5f, 8.5f); val dx = if (bare) ease(v, GX, t) + gs + r * .3f else if (v.slot.hex) px + pw * .82f else if (v.slot.tile) px + pw - 13f else px + pw - ease(v, RX, t) * .293f - r * .2f; val dy = if (bare) ease(v, GY, t) + gs else if (v.slot.hex) py + ph * .8f else if (v.slot.tile) (if (i.badge == null) py + 13f else py + 30f) else py + ph - ease(v, RY, t) * .293f - r * .2f; moon(q, dx, dy, r) }
        if (i.grew && !i.frozen && onIcon && !v.slot.band) { pen.alpha = a; val r = (gs * .2f).coerceIn(5.5f, 8.5f); val x0 = if (bare) ease(v, GX, t) - r * .3f else if (v.slot.hex) px + pw * .18f else if (v.slot.tile) px + pw - 13f else px + ease(v, RX, t) * .293f + r * .2f; val y0 = if (bare) ease(v, GY, t) + gs else if (v.slot.hex) py + ph * .8f else if (v.slot.tile) py + 13f + (if (i.badge != null) 17f else 0f) + (if (i.resting) 17f else 0f) else py + ph - ease(v, RY, t) * .293f - r * .2f; arrow(q, x0, y0, r) }
        val na = ease(v, NA, u) * (if (up && over != null) 0f else if (far == null || v.slot.name?.inside == true || v.slot.plate == null) 1f else (1 - hypot(far[0], far[1]) / 24f).coerceIn(0f, 1f)); if (na > 0) { pen.alpha = a * na; val s = v.slot.name; val big = s?.big == true; val name = called(q, i); val face = face(q, i, big); /* on a band the badge stands between the name and the icon, so a long name leaves it room */ val max = (s?.w?.toFloat() ?: 90f).let { if (v.slot.band && i.badge != null && onIcon && s != null) min(it, ease(v, GX, t) - s.x.toFloat() - pip(gs, i.badge.isNotEmpty()) * 2 - badgeWide(i.badge, pip(gs, i.badge.isNotEmpty())) / 2 - 4) else it }; val nx = ease(v, NX, t); val ny = ease(v, NY, t); val ns = ease(v, NS, t); pen.label(name, nx, ny, ns, col(3), s?.align ?: 'm', face, max)
            if (mark != null && !onIcon && s != null) { val tw = pen.width(name, face, ns).coerceAtMost(max); val r = if (mark.isEmpty()) 4f else if (mark == HOLLOW) 5.4f else 7.5f; badge(q, mark, if (s.align == 'e') nx - tw - r - 8 else nx + tw + r + 8, ny + ns * .6f, r, null, q.bg, i.left ?: 1f, a * na) } }
        if (i.news != null && v.slot.grow > 0 || v.was != null && u < .5f) { c.save(); if (u < 1f) c.clipPath(z); val w = v.was; if (w != null && u < .5f) say(q, w.first, w.second, i, a * (1 - u * 2), col(0), col(2)) else if (i.news != null && v.slot.grow > 0 && !v.going) say(q, i.news, v.slot, i, if (w != null || u < 1f && v.a[AL] < .5f) a * (u * 2 - 1).coerceAtLeast(0f) else a, col(0), col(2)); c.restore() }
        val meta = v.slot.meta; if (meta != null && far == null && !v.going && i.meta.isNotEmpty()) { pen.alpha = a * u; pen.label(i.meta, meta.x.toFloat(), meta.y.toFloat(), meta.size.toFloat(), if ((i.used ?: 0f) > .6f) q.accent else q.muted, 'e', pen.words(q), meta.w.toFloat()) }
        c.restore()
    }
    private fun say(q: Derived, n: News, s: Slot, i: Item, a: Float, back: Int, ink: Int) { val r = Grow.room(s.w, s.h, q.textSize * (i.text ?: 32) / 32, n.kind, n.acts.size, n.cover != null) ?: return; pen.alpha = a; val own = i.face?.let { Engine.FACES.getOrNull(it) }; val p = q.pair()
        pen.news(q, n, r, i.name, back, ink, if (own != null) pen.type.face(own.name, own.small) else pen.words(q), if (own != null) pen.type.face(own.name, own.weight) else pen.type.face(p.text, max(p.textWeight, 650))) }
    /** One app's icon on its own, as this look draws it: for lists, menus and pictures. */
    fun icon(canvas: Canvas, scale: Float, q: Derived, i: Item, n: Int, size: Double) {
        val v = Vis(i); v.slot = Slot(0.0, 0.0, size, size, Box(0.0, 0.0, size, size), Box(size * .24, size * .24, size * .52, size * .52), null); aim(v, q, i, n, v.slot); v.b[LIVE] = 0f; v.b[AL] = 1f; v.b.copyInto(v.a); v.cb.copyInto(v.ca)
        pen.c = canvas; canvas.save(); canvas.scale(scale, scale); item(q, v, 1f, 1f); canvas.restore(); pen.alpha = 1f
    }
    private val HOLLOW = "o"
    /** How large a badge is on an icon with a symbol of [gs]: large enough to be read at arm's length, small enough to leave the symbol free. */
    private fun pip(gs: Float, number: Boolean) = if (number) (gs * .3f).coerceIn(5.5f, 9.5f) else (gs * .19f).coerceIn(4f, 7f)
    private fun badgeWide(t: String, r: Float) = max(r * 2, pen.width(t, pen.type.face("Hanken Grotesk", 700), r * 1.45f) + r * 1.05f)
    /** A dot, or a number in a pill, that stands out from what is under it. */
    private fun badge(q: Derived, t: String, x: Float, y: Float, r: Float, edge: Int?, under: Int, strong: Float = 1f, a: Float = 1f) {
        val fill = intArrayOf(q.accent, q.second, q.ink, q.bg).firstOrNull { Engine.contrast(it, under) > 2.2 } ?: Engine.textOn(under, q)
        // the same place and colour as a number, but empty: what it stood for is out of sight
        if (t == HOLLOW) { edge?.let { pen.dot(x, y, r + 1.4f, it) }; /* it is seen through, so it has to stand out from what it is drawn on */ val ink = if (edge == null) fill else intArrayOf(fill, q.accent, q.second, q.ink).firstOrNull { Engine.contrast(it, edge) > 2.2 } ?: Engine.textOn(edge, q); pen.alpha = a * strong; pen.ring(x, y, r - 1.1f, ink, 2.2f); pen.alpha = a; return }
        if (t.isEmpty()) { edge?.let { pen.dot(x, y, r + 1.6f, it) }; pen.dot(x, y, r, fill); return }
        val f = r * 1.45f; val face = pen.type.face("Hanken Grotesk", 700); val w = max(r * 2, pen.width(t, face, f) + r * 1.05f); edge?.let { pen.rect(x - w / 2 - 1.6f, y - r - 1.6f, w + 3.2f, r * 2 + 3.2f, it, r + 1.6f) }; pen.rect(x - w / 2, y - r, w, r * 2, fill, r); pen.label(t, x, y - f * .6f, f, Engine.textOn(fill, q), 'm', face)
    }
    private val zm = Path(); private val dashes = android.graphics.DashPathEffect(floatArrayOf(4f, 4f), 0f)
    /** How much an app was used today, as a level that fills from the left. It is grey, and it shows its whole length, so it can't be taken for something that waits. */
    private fun level(q: Derived, x: Float, y: Float, w: Float, share: Float, a: Float) { val h = 2.6f; pen.alpha = a * .2f; pen.rect(x - w / 2, y - h / 2, w, h, q.ink, if (q.roundCaps) h / 2 else 0f); pen.alpha = a * .72f; pen.rect(x - w / 2, y - h / 2, max(h, w * share.coerceIn(0f, 1f)), h, q.ink, if (q.roundCaps) h / 2 else 0f) }
    /** The mark of an app that takes much more storage than days ago. */
    private fun arrow(q: Derived, x: Float, y: Float, r: Float) { pen.dot(x, y, r + 1.4f, q.bg); pen.dot(x, y, r, Engine.mix(q.bg, q.ink, .16)); val k = r * .5f; pen.stroke(x, y + k, x, y - k, q.ink, 1.5f, true); pen.stroke(x - k * .75f, y - k * .25f, x, y - k, q.ink, 1.5f, true); pen.stroke(x + k * .75f, y - k * .25f, x, y - k, q.ink, 1.5f, true) }
    /** The mark of an app left alone for a while: asleep, not switched off. */
    private fun moon(q: Derived, x: Float, y: Float, r: Float) {
        pen.dot(x, y, r + 1.4f, q.bg); pen.dot(x, y, r, Engine.mix(q.bg, q.ink, .16)); val k = r * .62f; zm.reset(); zm.addCircle(x, y, k, Path.Direction.CW); val c = Path(); c.addCircle(x + k * .55f, y - k * .42f, k * .84f, Path.Direction.CW); zm.op(c, Path.Op.DIFFERENCE); pen.path(zm, q.ink)
    }
    /** One app anywhere, drawn by the same rules as on home. The canvas starts at the slot's own corner. */
    fun cell(canvas: Canvas, scale: Float, q: Derived, i: Item, n: Int, s: Slot, /** Shows its level in a look that leaves it out. */ all: Boolean = false) {
        val v = Vis(i); v.slot = s.copy(x = 0.0, y = 0.0); aim(v, q, i, n, v.slot, 1.06f); if (all) v.b[LIVE] = 1f; v.b.copyInto(v.a); v.cb.copyInto(v.ca); pen.c = canvas; canvas.save(); canvas.scale(scale, scale); item(q, v, 1f, 1f); canvas.restore(); pen.alpha = 1f
    }
    /** What stands behind and beside the apps of one row in the list of all apps. */
    fun behind(canvas: Canvas, scale: Float, q: Derived, r: ListRow) {
        pen.c = canvas; pen.alpha = 1f; canvas.save(); canvas.scale(scale, scale); val c = ink(q, .24)
        r.deco.forEach { Widgets.deco(pen, q, it, 0f) }; if (r.wave.size > 1) { zm.reset(); r.wave.forEachIndexed { k, (x, y) -> if (k == 0) zm.moveTo(x.toFloat(), y.toFloat()) else zm.lineTo(x.toFloat(), y.toFloat()) }; pen.pathLine(zm, c, 1f) }
        r.letter?.let { l -> pen.label(r.word, l.x.toFloat(), l.y.toFloat(), l.size.toFloat(), if (Engine.contrast(q.accent, q.bg) > 2.6) q.accent else q.ink, l.align, if (l.big) pen.display(q) else pen.words(q), l.w.toFloat()) }; canvas.restore()
    }
    /** An icon that has no clean symbol keeps its picture, but in the look's own two colours, so it belongs with the rest. */
    private fun tones(q: Derived, plate: Int, glyph: Int, s: Slot, g: Triple<Float, Boolean, Float>): Tones { val a = if (s.band || s.tile || s.hex || (plate != q.bg && Engine.contrast(plate, glyph) > 2.5)) plate else Engine.mix(q.bg, q.ink, .1); return Tones(a, glyph, (g.first * 20).roundToInt() / 20f, g.second, (g.third * 20).roundToInt() / 20f) }
    /** For an app with no usable symbol: its first letter in the look's own type. */
    private fun letter(q: Derived, i: Item, x: Float, y: Float, s: Float, rgb: Int) { val t = i.name.trim().let { if (it.isEmpty()) "?" else it.substring(0, it.offsetByCodePoints(0, 1)).uppercase() }; val f = pen.display(q); pen.label(t, x + s / 2, y - s * .1f, s, rgb, 'm', f, s * 1.3f) }
}
