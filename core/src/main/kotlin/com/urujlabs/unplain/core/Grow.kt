package com.urujlabs.unplain.core

import kotlin.math.*

/**
 * An app that was made large enough shows what is new in it: its latest message, the song that plays or what comes next.
 * This only says where that goes inside a tile, so the same rules hold in every look and can be checked without a phone.
 */
object Grow {
    /** One line beside the icon, or a small panel of its own. */
    const val NONE = 0; const val LINE = 1; const val PANEL = 2
    const val WORDS = 0; const val SONG = 1; const val EVENTS = 2
    const val TOUCH = 40.0
    fun level(w: Double, h: Double) = if (w >= 112 && h >= 78) PANEL else if (w >= 128 && h >= 42) LINE else NONE
    /**
     * [glyph] and [name] take the place of the tile's own. [words] is the box for what is said, in letters of [size].
     * [picture] is for the cover of a song, and [acts] holds one box for each button there is room for.
     */
    class Room(val level: Int, val glyph: Box, val name: Label?, val words: Box, val size: Double, val picture: Box?, val acts: List<Box>) { val rows get() = max(1, (words.h / (size * LEAD) + .05).toInt()) }
    const val LEAD = 1.32

    /** What fits in a tile of [w] by [h]. [ts] is the look's text size, [many] how many buttons there are. Null when the tile is too small to say anything. */
    fun room(w: Double, h: Double, ts: Double, kind: Int, many: Int, cover: Boolean): Room? = when (level(w, h)) {
        LINE -> { val g = min(h * .56, 34.0); val pad = min(12.0, (h - g) / 2 + 1); val b = if (kind == SONG && many > 0 && w >= 170) min(TOUCH, h - 4) else 0.0; val x = pad + g + 10
            val f = min(13.5 * ts, (h - 6) / 2 / LEAD); Room(LINE, Box(pad, (h - g) / 2, g, g), null, Box(x, max(2.0, h / 2 - f * LEAD), w - x - pad - (if (b > 0) b - 4 else 0.0), 2 * f * LEAD), f, if (cover) Box(pad, (h - g) / 2, g, g) else null, if (b > 0) listOf(Box(w - b - 4, (h - b) / 2, b, b)) else emptyList()) }
        PANEL -> { val pad = 12.0; val g = min(22.0, h * .22); val f = min(if (h > 190 && w > 200) 15.5 else 14.0, w / 9) * ts; val top = pad + g + 7
            val fit = max(1, ((w - 2 * pad + 6) / (if (kind == SONG) TOUCH + 6 else 64.0)).toInt()); val n = min(many, fit).coerceAtMost(3); val need = f * LEAD * (if (kind == SONG) 2 else 1)
            val row = if (n > 0 && h - top - pad - need >= TOUCH) TOUCH else 0.0; val low = h - (if (row > 0) row + 8 else pad); val tall = max(f * LEAD, low - top)
            val a = if (cover && w >= 168) min(tall, w * (if (h > 170) .42 else .34)) else 0.0; val x = pad + (if (a > 0) a + 10 else 0.0)
            val bw = if (n == 0) 0.0 else (w - 2 * pad - 6 * (n - 1)) / n
            Room(PANEL, Box(pad, pad, g, g), Label(pad + g + 8, pad + g / 2 - 12.5 * ts * .6, 12.5 * ts, 's', w - 2 * pad - g - 8, inside = true), Box(x, top, w - x - pad, tall), f, if (a > 0) Box(pad, top, a, a) else null, if (row > 0) List(n) { Box(pad + it * (bw + 6), h - row - 6, bw, row) } else emptyList()) }
        else -> null
    }
    /** The tile with its icon and name where they leave room for the news. */
    fun dress(s: Slot, r: Room): Slot = s.copy(glyph = r.glyph, name = r.name, grow = r.level)
    /** An icon that stands free turns into a tile when someone pulls it wide or tall. */
    fun freed(s: Slot, kx: Double, ky: Double, q: Derived): Slot { val p = s.plate ?: return s; if (s.band) return s; val w = p.w * kx; val h = p.h * ky; return Grid.tile(q, s.x + p.x + (p.w - w) / 2, s.y + p.y + (p.h - h) / 2, w, h) }
}
