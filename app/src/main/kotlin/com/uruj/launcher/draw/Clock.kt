package com.uruj.launcher.draw

import android.graphics.Path
import com.uruj.launcher.core.ClockSlot
import com.uruj.launcher.core.Derived
import com.uruj.launcher.core.Engine
import kotlin.math.*

class Now(val hour: Int, val minute: Int, val h24: Boolean, val date: String) {
    val hh get() = if (h24) hour.toString().padStart(2, '0') else ((hour + 11) % 12 + 1).toString().padStart(2, '0')
    val mm get() = minute.toString().padStart(2, '0')
}

object Clock {
    private val WORD = listOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty")
    private val DOTS = listOf("0E11191513110E", "040C040404040E", "0E11010204081F", "1F02040201110E", "02060A121F0202", "1F101E0101110E", "0608101E11110E", "1F010204080808", "0E11110E11110E", "0E11110F01020C").map { s -> s.chunked(2).map { it.toInt(16) } }
    private val SEG = listOf("abcdef", "bc", "abged", "abgcd", "fgbc", "afgcd", "afgedc", "abc", "abcdefg", "abcdfg")
    fun words(h: Int, m: Int): List<String> = listOf(WORD[h % 12]) + when { m == 0 -> listOf("o'clock"); m < 10 -> listOf("oh", WORD[m]); m < 20 -> listOf(WORD[m]); m % 10 == 0 -> listOf(TENS[m / 10]); else -> listOf(TENS[m / 10], WORD[m % 10]) }

    /** Draws the clock with its box at 0,0 and returns how far down it reaches. */
    fun draw(pen: Pen, q: Derived, b: ClockSlot, now: Now, acc: Int): Float {
        val w = b.w.toFloat(); val h = b.h.toFloat(); val f = q.pair(); val face = pen.display(q); val k = q.clockSize.toFloat(); val a = b.align; val ax = if (a == 'e') w else if (a == 'm') w / 2 else 0f; val cap = min(k, 1.5f); val t = pen.type
        when (q.clock) {
            0 -> {
                val d = t.widest(f.name, f.weight); val s = "${now.hh}:${now.mm}"; val e = t.edges("00:00", f.name, f.weight); val ew = max(e.w, d.w * 2 + t.edges("00:00", f.name, f.weight).advance - 2 * t.edges("00", f.name, f.weight).advance)
                val fs = min(min(w / ew, h / d.up) * (if (b.fill || b.mid) 1f else .92f) * (if (b.mid) .84f else 1f) * cap, w * 1.02f / ew)
                val full = pen.width(s, face, fs); val colon = pen.width(":", face, fs); val left = pen.width(now.hh, face, fs); val x = if (a == 'e') w - full else if (a == 'm') w / 2 - full / 2 else -d.l * fs
                val y = if (b.mid) h / 2 + d.up * fs / 2 - h * .05f else d.up * fs
                pen.text(now.hh, x, y, fs, q.ink, 's', face); pen.text(":", x + left, y, fs, acc, 's', face); pen.text(now.mm, x + left + colon, y, fs, q.ink, 's', face); return y
            }
            1 -> {
                val d = t.widest(f.name, f.weight); val gap = h * .035f; val fy = (h - gap) / 2 / d.up * (if (b.mid) .8f else 1f); val fx = w / d.w * (if (b.mid) .8f else 1f); val fs = min(fx, fy) * cap; val sx = if (b.fill && fx > fy) min(fx / fy, 1.35f).coerceAtMost(w / (d.w * fs)).coerceAtLeast(1f) else 1f
                val y = if (b.mid) h / 2 - gap / 2 - h * .06f else d.up * fs
                fun put(s: String, y: Float, c: Int) { val e = t.edges(s, f.name, f.weight); val x = if (a == 'e') w - e.r * fs * sx else if (a == 'm') w / 2 - (e.l + e.r) / 2 * fs * sx else -d.l * fs * sx; pen.text(s, x, y, fs, c, 's', face, sx = sx) }
                put(now.hh, y, q.ink); put(now.mm, y + d.up * fs + gap, acc); return y + d.up * fs + gap
            }
            2 -> {
                val ls = words(now.hour, now.minute); val ht = if (b.fill) h else h * (if (b.mid) .78f else 1.02f); val fs = min(ls.minOf { w * (if (b.mid) .82f else 1f) / t.edges(it, f.name, f.weight).advance }, ht / (max(ls.size, 2) * .94f)) * min(cap, if (b.fill) 1f else 1.5f); val y0 = if (b.mid) h / 2 - ls.size * fs * .47f - h * .07f else 0f
                ls.forEachIndexed { i, s -> pen.text(s, ax, y0 + (i + .8f) * fs * .94f, fs, if (i > 0) q.ink else acc, a, face) }; return y0 + (ls.size - .1f) * fs * .94f
            }
            3 -> {
                val R = min(w, h) / 2 * (if (b.mid) 1f else .98f) * min(k, 1.2f); val cx = if (a == 'm') w / 2 else if (a == 'e') w - R else R; val cy = if (b.mid) h / 2 else R; val n = if (q.d > .6) 60 else 12
                fun px(g: Double, r: Float) = cx + (sin(g) * r).toFloat()
                fun py(g: Double, r: Float) = cy - (cos(g) * r).toFloat()
                for (i in 0 until n) { val g = i * 2 * PI / n; val big = i % (n / 12) == 0; val r1 = R - (if (big) R * .13f else R * .06f); pen.stroke(px(g, R), py(g, R), px(g, r1), py(g, r1), if (big) q.ink else q.muted, if (big) R * .035f else 1f, q.roundCaps) }
                val hg = (now.hour % 12 + now.minute / 60.0) / 12 * 2 * PI; val mg = now.minute / 60.0 * 2 * PI
                pen.stroke(cx, cy, px(hg, R * .5f), py(hg, R * .5f), q.ink, R * .1f, q.roundCaps); pen.stroke(cx, cy, px(mg, R * .76f), py(mg, R * .76f), acc, R * .055f, q.roundCaps); pen.dot(cx, cy, R * .07f, q.ink); return cy + R
            }
            4 -> {
                val u = min(w / 4.55f, h / 1.7f) * (if (b.mid) .84f else 1f) * min(k, 1.15f); val tot = u * 4.55f; val x0 = if (a == 'm') (w - tot) / 2 else if (a == 'e') w - tot else 0f; val y0 = if (b.mid) h / 2 - u * .9f else 0f; val dh = u * 1.7f; val th = u * .17f
                val off = Path(); val on = arrayOf(Path(), Path())
                fun seg(p: Path, x: Float, y: Float, l: Float, v: Boolean) { val z = l - th * 1.2f; if (v) { p.moveTo(x, y + th * .1f); p.rLineTo(th / 2, th / 2); p.rLineTo(0f, z); p.rLineTo(-th / 2, th / 2); p.rLineTo(-th / 2, -th / 2); p.rLineTo(0f, -z) } else { p.moveTo(x + th * .1f, y); p.rLineTo(th / 2, -th / 2); p.rLineTo(z, 0f); p.rLineTo(th / 2, th / 2); p.rLineTo(-th / 2, th / 2); p.rLineTo(-z, 0f) }; p.close() }
                (now.hh + now.mm).forEachIndexed { i, ch -> val x = x0 + i * u * 1.09f + (if (i > 1) u * .3f else 0f) + th / 2; val wd = u - th; val m = dh / 2; val lit = SEG[ch - '0']; val top = y0 + th / 2
                    for ((n, d) in listOf<Pair<Char, (Path) -> Unit>>('a' to { seg(it, x, top, wd, false) }, 'g' to { seg(it, x, y0 + m, wd, false) }, 'd' to { seg(it, x, y0 + dh - th / 2, wd, false) }, 'f' to { seg(it, x, top, m - th / 2, true) }, 'b' to { seg(it, x + wd, top, m - th / 2, true) }, 'e' to { seg(it, x, y0 + m, m - th / 2, true) }, 'c' to { seg(it, x + wd, y0 + m, m - th / 2, true) })) d(if (n in lit) on[i / 2] else off) }
                pen.path(off, ink(q, .09)); pen.path(on[0], q.ink); pen.path(on[1], acc); val cx = x0 + u * 2.2f + th * .55f; pen.rect(cx, y0 + dh * .3f, th, th, q.ink); pen.rect(cx, y0 + dh * .62f, th, th, q.ink); return y0 + dh
            }
            5 -> {
                val g = min(w / 25, h / 7) * (if (b.mid) .84f else 1f) * min(k, 1.15f); val x0 = if (a == 'm') (w - g * 25) / 2 else if (a == 'e') w - g * 25 else 0f; val y0 = if (b.mid) (h - g * 7) / 2 - h * .04f else 0f; val ghost = ink(q, .1)
                fun dot(i: Int, j: Int, c: Int) = if (q.s > .7) pen.rect(x0 + i * g, y0 + j * g, g * .82f, g * .82f, c) else pen.dot(x0 + (i + .5f) * g, y0 + (j + .5f) * g, g * .4f, c)
                (now.hh + now.mm).forEachIndexed { i, ch -> val cx = i * 6 + (if (i > 1) 2 else 0); for (y in 0..6) for (x in 0..4) { val v = (DOTS[ch - '0'][y] shr (4 - x)) and 1 == 1; if (v || q.d > .5) dot(cx + x, y, if (!v) ghost else if (i > 1) acc else q.ink) } }
                dot(12, 2, q.ink); dot(12, 4, q.ink); return y0 + g * 7
            }
            else -> {
                val tw = w * (if (b.mid) .8f else 1f); val x = (w - tw) / 2; val bh = min(h * .4f, 74f) * min(k, 1.2f); val g = min(h * .1f, 14f); val y0 = if (b.mid) h / 2 - bh - g / 2 - h * .06f else if (b.fill) max(0f, (h - 2 * bh - g) / 2) else 0f
                fun bar(y: Float, v: Float, s: String, c: Int) {
                    val fs = bh * .62f; val e = t.edges(s, f.name, f.weight); val vw = max(tw * v, bh * .1f); val inside = vw > e.w * fs + 26; val z = Path(); Outline.add(z, x, y, tw, bh, q.shape)
                    pen.path(z, ink(q, .12)); pen.c.save(); pen.c.clipRect(x, y, x + vw, y + bh); pen.path(z, c); pen.c.restore()
                    pen.text(s, if (inside) x + vw - 12 else x + vw + 12, y + bh / 2 + e.up * fs / 2, fs, if (inside) Engine.textOn(c, q) else q.ink, if (inside) 'e' else 's', face)
                }
                bar(y0, (now.hour + now.minute / 60f) / 24, now.hh, q.ink); bar(y0 + bh + g, now.minute / 60f, now.mm, acc); return y0 + 2 * bh + g
            }
        }
    }
}
