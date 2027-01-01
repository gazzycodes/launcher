package com.urujlabs.unplain.core

import kotlinx.serialization.Serializable
import kotlin.math.*

/**
 * The style engine: three dials + a seed + a few pins -> a complete look.
 * A port of mockup/engine.js. The two are compared by golden tests, because a share code must give the same look everywhere.
 * The order inside every list is part of the share-code format: only ever append.
 */
@Serializable
data class Look(val d: Int, val e: Int, val s: Int, val seed: Int, val pins: Map<String, Int> = emptyMap()) {
    fun pin(key: String, v: Int?) = copy(pins = if (v == null) pins - key else pins + (key to v))
    fun dial(key: Char) = when (key) { 'd' -> d; 'e' -> e; else -> s }
    fun dial(key: Char, v: Int) = v.coerceIn(0, 127).let { when (key) { 'd' -> copy(d = it); 'e' -> copy(e = it); else -> copy(s = it) } }
}

/** Something the engine can choose, with its place on the dials (minimal>geek, calm>loud, soft>sharp). */
class Choice(val name: String, val d: Double, val e: Double, val s: Double)
class FontPair(val name: String, val weight: Int, val text: String, val textWeight: Int, d: Double, e: Double, s: Double) { val at = Choice(name, d, e, s) }
class Palette(val name: String, val bg: Int, val ink: Int, val accent: Int, val second: Int, d: Double, e: Double, s: Double) { val at = Choice(name, d, e, s) }

/** Corner size as a share of the box, and how round (1) or cut (0) it is. */
data class Shape(val r: Double, val c: Double, val round: Double)

class Derived(
    val d: Double, val e: Double, val s: Double, val seed: Int,
    val layout: Int, val palette: Int, val font: Int, val wall: Int, val icon: Int, val clock: Int,
    val bg: Int, val ink: Int, val accent: Int, val second: Int, val muted: Int, val surface: Int, val wash: Int,
    val spectrum: IntArray, val dark: Boolean, val onAccent: Int,
    val shape: Shape, val stroke: Double, val roundCaps: Boolean,
    val clockSize: Double, val iconSize: Double, val textSize: Double, val labels: Boolean,
    val living: Double, val ms: Int, val bounce: Double,
    /** The size of the tidy grid, whether the clock shows seconds, and where the date goes: null as the look has it, 1 with the clock, 0 nowhere. */
    val cols: Int = 5, val rows: Int = 7, val seconds: Boolean = false, val dateAt: Int? = null, /** On the tidy grid: whether the lowest row is a dock. */ val dock: Boolean = false,
    /** A font that only one piece wears, in place of the look's two. */
    val own: FontPair? = null,
) {
    fun rand(salt: Int, i: Int) = Engine.noise(seed, salt, i)
    val name get() = "${Engine.PALETTES[palette].name} ${Engine.LAYOUTS[layout].name.lowercase()}"
}

/** What the person tends to keep. Small bonuses per choice, and the average of the dials they liked. */
@Serializable
data class Taste(
    val n: Int = 0, val d: Double = 0.0, val e: Double = 0.0, val s: Double = 0.0,
    val bonus: Map<String, Map<Int, Double>> = emptyMap(),
) {
    fun of(kind: String, i: Int) = bonus[kind]?.get(i) ?: 0.0
    fun learn(k: Look, liked: Boolean): Taste {
        val q = Engine.derive(k); val w = if (liked) .1 else -.04
        fun up(kind: String, i: Int) = kind to ((bonus[kind] ?: emptyMap()) + (i to (of(kind, i) + w).coerceIn(-.2, .3)))
        val b = bonus + listOf(up("layout", q.layout), up("palette", q.palette), up("font", q.font), up("wall", q.wall), up("icon", q.icon))
        return if (!liked) copy(bonus = b) else Taste(n + 1, (d * n + k.d) / (n + 1), (e * n + k.e) / (n + 1), (s * n + k.s) / (n + 1), b)
    }
    /** A new look near this taste. Tries a few and keeps the best, avoiding what is on screen now. */
    fun shuffle(now: Look?, rnd: kotlin.random.Random): Look {
        val cur = now?.let { Engine.derive(it) }; val pins = now?.pins ?: emptyMap()
        fun near(v: Double) = if (n > 0) (v + (rnd.nextDouble() + rnd.nextDouble() + rnd.nextDouble() - 1.5) / 1.5 * 62).roundToInt().coerceIn(0, 127) else rnd.nextInt(128)
        return List(6) { Look(near(d), near(e), near(s), rnd.nextInt(65536), pins) }.maxByOrNull { k ->
            val q = Engine.derive(k); var v = rnd.nextDouble() * .25
            if (cur != null && "layout" !in pins && q.layout == cur.layout) v -= .3
            if (cur != null && "palette" !in pins && q.palette == cur.palette) v -= .2
            v + of("layout", q.layout) + of("palette", q.palette) + of("font", q.font) + of("wall", q.wall) + of("icon", q.icon)
        }!!
    }
}

object Engine {
    const val FAR = 9.0 // a centre out of reach: only ever picked by hand
    val LAYOUTS = listOf(
        Choice("Whisper", .04, .18, .55), Choice("Horizon", .12, .30, .12), Choice("Poster", .22, .80, .72), Choice("Strata", .34, .97, .93),
        Choice("Rail", .36, .36, .86), Choice("Orbit", .55, .45, .15), Choice("Pebbles", .42, .92, .06), Choice("Bento", .62, .66, .45),
        Choice("Hive", .76, .55, .84), Choice("Cockpit", .92, .70, .68), Choice("Terminal", .95, .18, .97), Choice("Tidy grid", FAR, FAR, FAR),
    )
    val WALLS = listOf(
        Choice("Plain", .05, .05, .5), Choice("Sun", .15, .55, .1), Choice("Hills", .25, .35, .1), Choice("Contours", .75, .35, .3),
        Choice("Rings", .5, .6, .35), Choice("Halftone", .45, .85, .55), Choice("Grid", .92, .3, .9), Choice("Facets", .55, .75, .95),
        Choice("Beams", .3, .9, .85), Choice("Blobs", .3, .75, .02), Choice("Columns", .7, .8, .75), Choice("Phone", FAR, FAR, FAR), Choice("Photo", FAR, FAR, FAR),
    )
    val FONTS = listOf(
        FontPair("Hanken Grotesk", 300, "Hanken Grotesk", 500, .10, .20, .45),
        FontPair("Instrument Serif", 400, "Instrument Sans", 500, .08, .30, .35),
        FontPair("Nunito", 800, "Nunito", 700, .35, .55, .05),
        FontPair("Fredoka", 600, "Fredoka", 500, .40, .90, .02),
        FontPair("Unbounded", 700, "Unbounded", 400, .40, .85, .30),
        FontPair("Anton", 400, "Archivo", 600, .25, .95, .80),
        FontPair("Syne", 800, "Syne", 600, .35, .75, .60),
        FontPair("Space Grotesk", 500, "Space Grotesk", 500, .60, .50, .55),
        FontPair("Chakra Petch", 600, "Chakra Petch", 500, .75, .65, .90),
        FontPair("Oxanium", 600, "Oxanium", 500, .85, .55, .70),
        FontPair("JetBrains Mono", 500, "JetBrains Mono", 500, .95, .20, .85),
        FontPair("Doto", 900, "Space Mono", 400, .90, .40, .45),
        FontPair("Big Shoulders Display", 800, "Big Shoulders Text", 600, .50, .80, .98),
        FontPair("Quicksand", 500, "Quicksand", 600, .15, .25, .03),
    )
    /** One font for one piece: how heavy it is large, and small, where thin and very bold letters would be hard to read. */
    class Face(val name: String, val weight: Int, val small: Int)
    /** Every font there is, for any single piece. The first ones are the look's own headline fonts, in the same order. Only ever append. */
    val FACES = FONTS.map { Face(it.name, it.weight, if (it.name == it.text) it.textWeight else it.weight.coerceIn(400, 900)) } + listOf(Face("Instrument Sans", 500, 500), Face("Archivo", 600, 600), Face("Space Mono", 400, 400))
    /** The look as one piece of home wears it. */
    fun trim(q: Derived, t: Trim?): Derived { if (t == null || (t.font == null && t.text == null && t.color == null)) return q; val f = t.font?.let { FACES.getOrNull(it) }?.let { FontPair(it.name, it.weight, it.name, it.small, 0.0, 0.0, 0.0) }; val a = t.color?.let { q.spectrum.getOrNull(it) } ?: q.accent
        return Derived(q.d, q.e, q.s, q.seed, q.layout, q.palette, q.font, q.wall, q.icon, q.clock, q.bg, q.ink, a, q.second, q.muted, q.surface, q.wash, q.spectrum, q.dark, on(a, q.bg, q.ink), q.shape, q.stroke, q.roundCaps, q.clockSize, q.iconSize, t.text?.let { it / 32.0 } ?: q.textSize, q.labels, q.living, q.ms, q.bounce, q.cols, q.rows, q.seconds, q.dateAt, q.dock, f ?: q.own) }
    val CLOCKS = listOf("Line", "Stacked", "Words", "Ring", "Segments", "Dots", "Bars")
    val ICONS = listOf(
        Choice("Bare", .10, .15, .60), Choice("Line", .55, .18, .80), Choice("Tint", .40, .30, .15), Choice("Invert", .35, .62, .75),
        Choice("Accent", .45, .82, .45), Choice("Spectrum", .60, .98, .20), Choice("Glass", .85, .55, .50), Choice("Original", FAR, FAR, FAR),
    )
    val PALETTES = listOf(
        Palette("Void", 0x000000, 0xf2f2f2, 0xffffff, 0x7a7a7a, .30, .05, .60),
        Palette("Bone", 0xefefea, 0x121212, 0xff3b1d, 0x8d8c86, .15, .25, .60),
        Palette("Moss", 0x17241c, 0xe2ebd8, 0xc4ee6b, 0x6f9474, .40, .35, .25),
        Palette("Clay", 0xc4533a, 0xfff3e6, 0xffd9a8, 0x6d2114, .25, .70, .30),
        Palette("Cobalt", 0x1537f5, 0xffffff, 0xffe34d, 0x8fa3ff, .40, .90, .60),
        Palette("Signal", 0xff4a1c, 0x1a0600, 0xfff4ec, 0x8f1d00, .35, .98, .75),
        Palette("Fog", 0xc9d3d6, 0x17262c, 0x1f5f7a, 0x6d8791, .15, .12, .30),
        Palette("Lilac", 0xd6c8ff, 0x1c1042, 0x5a2bff, 0xd6418f, .30, .65, .10),
        Palette("Acid", 0xd4fb2c, 0x0f1400, 0x6a00e0, 0x4c6a00, .55, .97, .65),
        Palette("Plum", 0x280e2d, 0xffe3f6, 0xff62aa, 0x9a6cff, .50, .70, .15),
        Palette("Abyss", 0x041a29, 0xd9f4ff, 0x38e1ff, 0x2b86ad, .70, .45, .35),
        Palette("Reactor", 0x090c0a, 0xd6ffe5, 0x3cff8c, 0xffb224, .97, .55, .75),
        Palette("Blueprint", 0x0d3a86, 0xe9f2ff, 0xa5d3ff, 0x6d9be6, .85, .30, .90),
        Palette("Dune", 0xe3cda8, 0x35200d, 0xb83a0a, 0x0c6a62, .20, .40, .25),
        Palette("Rose", 0xffcfd4, 0x470b1a, 0xd9153f, 0xf0774c, .25, .60, .05),
        Palette("Mint", 0xaeeccf, 0x05261b, 0x00704f, 0xe4502f, .35, .55, .10),
        Palette("Graphite", 0x18191c, 0xe9e9ec, 0xff7d1f, 0x7b8190, .75, .40, .70),
        Palette("Ultraviolet", 0x11002b, 0xefe5ff, 0xb592ff, 0x00e6c0, .85, .80, .50),
        Palette("Poppy", 0xffffff, 0xd4150f, 0xd4150f, 0x141414, .15, .80, .90),
        Palette("Oxblood", 0x360a11, 0xffe9dc, 0xff9b75, 0xc23a4c, .30, .45, .55),
        Palette("Ice", 0xe6f4ff, 0x05233a, 0x0070e0, 0xe83f92, .45, .35, .40),
        Palette("Brass", 0x12100a, 0xf1e2b4, 0xe8b725, 0x8b7740, .60, .25, .85),
        Palette("Tide", 0x00695f, 0xeafff8, 0xffb59a, 0x7fd6c4, .30, .75, .15),
        Palette("Slate", 0x2b3440, 0xeef3f8, 0x8fd0ff, 0x8796a8, .45, .15, .55),
    )

    fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
    fun clamp(x: Double, a: Double = 0.0, b: Double = 1.0) = min(b, max(a, x))
    internal fun jsRound(v: Double) = floor(v + .5)

    /** Stable noise for (seed, salt, index): 0..1 */
    fun noise(seed: Int, salt: Int, i: Int): Double {
        var a = ((seed + 1) * 0x9E3779B1.toInt()) xor ((salt + 7) * 0x85EBCA6B.toInt()) xor ((i + 13) * 0xC2B2AE35.toInt())
        a = (a xor (a ushr 15)) * 0x2C1B3C6D; a = (a xor (a ushr 12)) * 0x297A2D39
        return ((a xor (a ushr 15)).toLong() and 0xffffffffL) / 4294967296.0
    }

    // ---- colour: 0xRRGGBB ints, mixed the way the mockup mixes them ------------------------------
    private fun ch(c: Int, i: Int) = ((c shr (16 - 8 * i)) and 255) / 255.0
    private fun byte(v: Double) = jsRound(clamp(v) * 255).toInt()
    private fun pack(r: Double, g: Double, b: Double): Int = (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
    private fun lin(v: Double) = if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
    private fun unlin(v: Double) = if (v <= .0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - .055
    fun toLch(h: Int): DoubleArray {
        val r = lin(ch(h, 0)); val g = lin(ch(h, 1)); val b = lin(ch(h, 2))
        val l = cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b)
        val m = cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
        val s = cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
        val a = 1.9779984951 * l - 2.428592205 * m + .4505937099 * s; val bb = .0259040371 * l + .7827717662 * m - .808675766 * s
        return doubleArrayOf(.2104542553 * l + .793617785 * m - .0040720468 * s, hypot(a, bb), atan2(bb, a))
    }
    fun fromLch(L: Double, C0: Double, H: Double): Int { // pull chroma in until the colour exists on a screen
        var c = C0
        fun rgb(c: Double): DoubleArray {
            val a = c * cos(H); val b = c * sin(H)
            val l = (L + .3963377774 * a + .2158037573 * b).pow(3); val m = (L - .1055613458 * a - .0638541728 * b).pow(3); val s = (L - .0894841775 * a - 1.291485548 * b).pow(3)
            return doubleArrayOf(4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.707614701 * s)
        }
        repeat(24) { val r = rgb(c); if (r.all { it >= -.0005 && it <= 1.0005 }) return pack(unlin(clamp(r[0])), unlin(clamp(r[1])), unlin(clamp(r[2]))); c *= .9 }
        val r = rgb(0.0); return pack(unlin(clamp(r[0])), unlin(clamp(r[1])), unlin(clamp(r[2])))
    }
    fun lum(h: Int) = .2126 * lin(ch(h, 0)) + .7152 * lin(ch(h, 1)) + .0722 * lin(ch(h, 2))
    fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (max(x, y) + .05) / (min(x, y) + .05) }
    fun mix(a: Int, b: Int, t: Double) = pack(lerp(ch(a, 0), ch(b, 0), t), lerp(ch(a, 1), ch(b, 1), t), lerp(ch(a, 2), ch(b, 2), t))
    /** The more readable of two colours on [bg]. */
    fun on(bg: Int, a: Int, b: Int) = if (contrast(bg, a) >= contrast(bg, b)) a else b
    /** Text colour for any fill: the look's own colours if they read well, black or white if not. */
    fun textOn(fill: Int, q: Derived) = on(fill, q.bg, q.ink).let { if (contrast(it, fill) < 3) on(fill, 0xffffff, 0x0b0b0b) else it }
    fun safeMix(bg: Int, to: Int, t0: Double, ink: Int, min: Double): Int { var t = t0; repeat(12) { val c = mix(bg, to, t); if (contrast(c, ink) >= min) return c; t *= .8 }; return bg }

    // ---- picking ----------------------------------------------------------------------------------
    private inline fun <T> pick(list: List<T>, at: (T) -> Choice, d: Double, e: Double, s: Double, seed: Int, salt: Int, loose: Double): Int {
        var best = 0; var score = -1e9
        list.forEachIndexed { i, it ->
            val c = at(it); val dx = c.d - d; val dy = c.e - e; val dz = c.s - s
            val v = -sqrt(dx * dx * 1.2 + dy * dy + dz * dz * .9) + noise(seed, salt, i) * loose
            if (v > score) { score = v; best = i }
        }
        return best
    }
    private val CORNERS = arrayOf(doubleArrayOf(0.0, .5, .5523, 1.0), doubleArrayOf(.22, .5, .74, 1.0), doubleArrayOf(.45, .32, .62, 1.0), doubleArrayOf(.68, .14, .5523, 1.0), doubleArrayOf(.8, .03, .5523, 1.0), doubleArrayOf(.86, .03, .5523, 0.0), doubleArrayOf(1.0, .24, .5523, 0.0))
    fun shape(s: Double): Shape {
        var i = 0; while (i < CORNERS.size - 2 && s > CORNERS[i + 1][0]) i++
        val a = CORNERS[i]; val b = CORNERS[i + 1]; val t = clamp((s - a[0]) / (b[0] - a[0]))
        return Shape(lerp(a[1], b[1], t), lerp(a[2], b[2], t), lerp(a[3], b[3], t))
    }
    private val LAYOUT_CLOCK = intArrayOf(0, 0, 1, 1, 1, 3, 0, 1, 0, 4, 5, 0)
    private val OTHER_CLOCK = intArrayOf(2, 3, 1, 6, 0, 3, 2, 0, 6, 5, 4, 1)

    /** The look as one piece wears it: the same rules for readable text, with that piece's own colours and corners. What [p] leaves out follows the look. */
    fun dress(q: Derived, p: Piece?): Derived { if (p == null || p.isPlain) return q
        val bg = p.back ?: q.bg; var ink = if (p.back == null) q.ink else if (contrast(q.ink, bg) >= 5.5) q.ink else on(bg, 0xffffff, 0x0b0b0b); if (contrast(ink, bg) < 5.5) ink = on(bg, 0xffffff, 0x0b0b0b)
        var accent = p.color ?: q.accent; for (i in 0 until 10) { if (contrast(accent, bg) >= 2.0) break; accent = mix(accent, ink, .18) }; var second = q.second; for (i in 0 until 10) { if (contrast(second, bg) >= 1.8) break; second = mix(second, ink, .15) }
        var muted = mix(ink, bg, .38); for (i in 0 until 8) { if (contrast(muted, bg) >= 4.5) break; muted = mix(muted, ink, .25) }
        val s = p.shape?.let { it.coerceIn(0, 127) / 127.0 }; return Derived(q.d, q.e, q.s, q.seed, q.layout, q.palette, q.font, q.wall, q.icon, q.clock, bg, ink, accent, second, muted, safeMix(bg, ink, .1, ink, 5.0), safeMix(bg, accent, .15, ink, 4.5), q.spectrum, lum(bg) < .2, on(accent, bg, ink), if (s == null) q.shape else shape(s), q.stroke, if (s == null) q.roundCaps else s < .62, q.clockSize, q.iconSize, q.textSize, q.labels, q.living, q.ms, q.bounce, q.cols, q.rows, q.seconds, q.dateAt, q.dock, q.own) }

    fun derive(k: Look): Derived {
        val d = k.d / 127.0; val e = k.e / 127.0; val s = k.s / 127.0; val seed = k.seed; val p = k.pins
        fun has(key: String, n: Int) = p[key]?.takeIf { it in 0 until n }
        val layout = has("layout", LAYOUTS.size) ?: pick(LAYOUTS, { it }, d, e, s, seed, 1, .16)
        val pi = has("palette", PALETTES.size) ?: pick(PALETTES, { it.at }, d, e, s, seed, 2, .62)
        val font = has("font", FONTS.size) ?: pick(FONTS, { it.at }, d, e, s, seed, 3, .34)
        val wall = has("wall", WALLS.size) ?: pick(WALLS, { it }, d, e, s, seed, 4, .42)
        val icon = has("icon", ICONS.size) ?: pick(ICONS, { it }, d, e, s, seed, 5, .30)
        val clock = has("clock", CLOCKS.size) ?: if (noise(seed, 6, layout) > .72) OTHER_CLOCK[layout] else LAYOUT_CLOCK[layout]

        val P = PALETTES[pi]; val turn = if ("palette" in p) 0.0 else (noise(seed, 7, 0) - .5) * .42; val boost = lerp(.62, 1.18, e)
        fun tune(h: Int, kk: Double): Int { val c = toLch(h); return fromLch(c[0], c[1] * (if (c[1] > .02) lerp(1.0, boost, kk) else 1.0), c[2] + turn) }
        val bg = tune(P.bg, .7); var ink = tune(P.ink, .3); var accent = tune(P.accent, 1.0); var second = tune(P.second, 1.0)
        if (contrast(ink, bg) < 5.5) ink = on(bg, 0xffffff, 0x0b0b0b)
        for (i in 0 until 10) { if (contrast(accent, bg) >= 2.6) break; accent = mix(accent, ink, .18) }
        for (i in 0 until 10) { if (contrast(second, bg) >= 1.8) break; second = mix(second, ink, .15) }
        var muted = mix(ink, bg, .38); for (i in 0 until 8) { if (contrast(muted, bg) >= 4.5) break; muted = mix(muted, ink, .25) }
        val surface = safeMix(bg, ink, .1, ink, 5.0); val wash = safeMix(bg, accent, lerp(.07, .3, e), ink, 4.5)
        val spectrum = intArrayOf(accent, second, mix(accent, second, .5), ink, mix(accent, bg, .35), mix(second, ink, .45)).map { if (contrast(it, bg) < 1.35) mix(it, ink, .3) else it }.toIntArray()
        return Derived(
            d, e, s, seed, layout, pi, font, wall, icon, clock, bg, ink, accent, second, muted, surface, wash, spectrum, lum(bg) < .2, on(accent, bg, ink),
            shape(s), lerp(1.5, 2.3, e) * lerp(1.0, .85, d), s < .62,
            (p["clockSize"] ?: 32) / 32.0, (p["iconSize"] ?: 32) / 32.0, (p["textSize"] ?: 32) / 32.0, (p["labels"] ?: if (d > .28 && d < .9) 1 else 0) != 0,
            clamp((d - .5) * 2.4), jsRound(lerp(520.0, 300.0, s) * lerp(1.15, .9, e)).toInt(), (1 - s) * lerp(.1, .5, e),
            (p["cols"] ?: 5).coerceIn(Grid.COLS), (p["rows"] ?: 7).coerceIn(Grid.ROWS), p["seconds"] == 1, p["date"]?.takeIf { it in 0..1 }, p["dock"] == 1,
        )
    }
}

/** version(3) d(7) e(7) s(7) seed(16) = 40 bits = 8 letters, then 10 bits a pin: key(4) value(6). */
object ShareCode {
    private const val ABC = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    val PINS = listOf("layout", "palette", "font", "clock", "wall", "icon", "clockSize", "iconSize", "textSize", "labels", "cols", "rows", "seconds", "date", "dock")
    private val MAX = mapOf("layout" to Engine.LAYOUTS.size, "palette" to Engine.PALETTES.size, "font" to Engine.FONTS.size, "clock" to Engine.CLOCKS.size, "wall" to Engine.WALLS.size, "icon" to Engine.ICONS.size, "labels" to 2, "seconds" to 2, "date" to 2, "dock" to 2)

    fun encode(k: Look): String {
        val bits = StringBuilder(); fun put(v: Int, n: Int) { for (i in n - 1 downTo 0) bits.append((v shr i) and 1) }
        put(1, 3); put(k.d, 7); put(k.e, 7); put(k.s, 7); put(k.seed, 16)
        PINS.forEachIndexed { i, n -> k.pins[n]?.let { put(i, 4); put(it, 6) } }
        return bits.chunked(5).map { ABC[it.toString().toInt(2)] }.joinToString("").chunked(4).joinToString("-")
    }
    fun decode(text: String): Look? {
        val s = text.uppercase().replace('O', '0').replace('I', '1').replace('L', '1').filter { it in '0'..'9' || it in 'A'..'Z' }
        if (s.length < 8 || s.length % 2 != 0 || s.length > 8 + 2 * PINS.size) return null
        val bits = StringBuilder(); for (c in s) { val i = ABC.indexOf(c); if (i < 0) return null; for (b in 4 downTo 0) bits.append((i shr b) and 1) }
        var at = 0; fun get(n: Int): Int { val v = bits.substring(at, at + n).toInt(2); at += n; return v }
        if (get(3) != 1) return null
        val d = get(7); val e = get(7); val z = get(7); val seed = get(16); val pins = LinkedHashMap<String, Int>()
        while (at + 10 <= bits.length) { val n = PINS.getOrNull(get(4)) ?: return null; val v = get(6); if (v >= (MAX[n] ?: 64)) return null; pins[n] = v }
        return Look(d, e, z, seed, pins)
    }
    /** A code inside other text, such as a shared message or a scanned QR link. */
    fun find(text: String): Look? = decode(text) ?: Regex("[0-9A-Za-z]{4}(-[0-9A-Za-z]{2,4})+").findAll(text).firstNotNullOfOrNull { decode(it.value) }
}
