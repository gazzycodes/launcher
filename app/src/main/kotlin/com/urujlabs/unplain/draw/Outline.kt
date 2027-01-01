package com.urujlabs.unplain.draw

import android.graphics.Path
import com.urujlabs.unplain.core.Shape
import kotlin.math.min

/** Icon outlines. The same eight segments make circle, squircle, square, cut corner and hexagon, so any one can morph into any other. */
object Outline {
    fun add(p: Path, x: Float, y: Float, w: Float, h: Float, rx: Float, ry: Float, c: Float, round: Float) {
        fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
        fun corner(x0: Float, y0: Float, x1: Float, y1: Float, cx: Float, cy: Float) = p.cubicTo(
            l(l(x0, x1, 1 / 3f), l(x0, cx, c), round), l(l(y0, y1, 1 / 3f), l(y0, cy, c), round),
            l(l(x0, x1, 2 / 3f), l(x1, cx, c), round), l(l(y0, y1, 2 / 3f), l(y1, cy, c), round), x1, y1)
        p.moveTo(x + rx, y); p.lineTo(x + w - rx, y); corner(x + w - rx, y, x + w, y + ry, x + w, y)
        p.lineTo(x + w, y + h - ry); corner(x + w, y + h - ry, x + w - rx, y + h, x + w, y + h)
        p.lineTo(x + rx, y + h); corner(x + rx, y + h, x, y + h - ry, x, y + h)
        p.lineTo(x, y + ry); corner(x, y + ry, x + rx, y, x, y); p.close()
    }
    fun add(p: Path, x: Float, y: Float, w: Float, h: Float, s: Shape, maxR: Double = 1.0) {
        val m = min(w, h); val r = min(s.r, maxR).toFloat() * m; add(p, x, y, w, h, min(w / 2, r), min(h / 2, r), s.c.toFloat(), s.round.toFloat())
    }
}
