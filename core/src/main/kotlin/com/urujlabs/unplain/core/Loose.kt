package com.urujlabs.unplain.core

import kotlin.math.*

/**
 * Pieces of home with real weight. They fall the way the phone is held, push each other, can be thrown, and come to rest.
 * Everything is in dp and seconds. Once all of them lie still, nothing has to be worked out any more until something touches them.
 */
class Loose(val w: Float, val top: Float, val floor: Float, bodies: List<Body>) {
    /** One piece. A long one is a row of discs along its longer side, so it can tip and lean. [x], [y] is its middle, [a] how far it has turned. */
    class Body(val key: String, var x: Float, var y: Float, val bw: Float, val bh: Float) {
        val x0 = x; val y0 = y; var a = 0f; var vx = 0f; var vy = 0f; var va = 0f
        val r = min(bw, bh) / 2; private val far = max(bw, bh) / 2 - r; private val flat = bw >= bh
        internal val n = if (far < r * .15f) 1 else 1 + 2 * ceil(far / (r * .9f)).toInt()
        internal val m = bw * bh / 2500f; internal val inertia = m * (bw * bw + bh * bh) / 12f
        internal fun off(i: Int): Float = if (n == 1) 0f else -far + 2 * far * i / (n - 1)
        internal fun px(i: Int) = off(i).let { if (flat) it * cos(a) else -it * sin(a) }
        internal fun py(i: Int) = off(i).let { if (flat) it * sin(a) else it * cos(a) }
        var held = false
    }
    val all = bodies; private var quiet = 0f
    /** Which way is down, 1 being the whole weight. */
    var gx = 0f; private set; var gy = 1f; private set
    /** Whether everything has come to rest. */
    val still get() = quiet >= CALM
    /** Seconds since something last happened to them. The longer that is, the thicker the air, so that a heap always settles. */
    private var since = 0f; private var mark = FloatArray(0); private var marked = 0f
    fun wake() { quiet = 0f; since = 0f; marked = 0f; mark = FloatArray(0) }
    fun tilt(x: Float, y: Float) { if (abs(x - gx) + abs(y - gy) > .06f) wake(); gx = x.coerceIn(-1.6f, 1.6f); gy = y.coerceIn(-1.6f, 1.6f) }
    /** A push from a shake: everything jumps, each its own way. */
    fun kick(f: Float, seed: Int = 0) { wake(); all.forEachIndexed { i, b -> val s = sin((i * 7 + seed) * 2.4f); b.vx += (s * 520f + gx * -300f) * f; b.vy -= (420f + 260f * cos((i * 5 + seed) * 1.7f)) * f; b.va += s * 5f * f } }
    fun step(dt: Float) { if (still) return; val parts = 4; val h = dt.coerceAtMost(1 / 30f) / parts; repeat(parts) { small(h) }
        since += dt; marked += dt; if (all.any { it.held }) return wake(); if (marked < CALM / 2) return; val now = FloatArray(all.size * 3) { k -> all[k / 3].let { b -> if (k % 3 == 0) b.x else if (k % 3 == 1) b.y else b.a * max(b.bw, b.bh) / 2 } }
        val moves = mark.size != now.size || now.indices.any { abs(now[it] - mark[it]) > .7f }; mark = now; quiet = if (moves) 0f else quiet + marked; marked = 0f; if (still) for (b in all) { b.vx = 0f; b.vy = 0f; b.va = 0f } }
    private fun small(h: Float) { val tired = (1 - (since - 4) / 3).coerceIn(0f, 1f)
        for (b in all) { if (b.held) continue; b.vx += gx * PULL * h * tired; b.vy += gy * PULL * h * tired; val slow = if (hypot(b.vx, b.vy) < 40f) 6f else 0f; val thick = max(0f, since - 2.5f) * 1.6f; val k = exp(-(.35f + slow + thick) * h); b.vx *= k; b.vy *= k; b.va *= exp(-(1.1f + slow + thick) * h); val v = hypot(b.vx, b.vy); if (v > FAST) { b.vx *= FAST / v; b.vy *= FAST / v }; b.va = b.va.coerceIn(-14f, 14f); b.x += b.vx * h; b.y += b.vy * h; b.a += b.va * h }
        repeat(3) { for (i in all.indices) { for (j in i + 1 until all.size) meet(all[i], all[j]); walls(all[i]) } }
    }
    private fun walls(b: Body) { for (i in 0 until b.n) { val ox = b.px(i); val oy = b.py(i); val x = b.x + ox; val y = b.y + oy; if (x < b.r) hit(b, ox - b.r, oy, 1f, 0f, b.r - x); if (x > w - b.r) hit(b, ox + b.r, oy, -1f, 0f, x - w + b.r); if (y > floor - b.r) hit(b, ox, oy + b.r, 0f, -1f, y - floor + b.r); if (y < top + b.r) hit(b, ox, oy - b.r, 0f, 1f, top + b.r - y) } }
    /** Something firm at ([ox], [oy]) from the middle pushes along ([nx], [ny]). */
    private fun hit(b: Body, ox: Float, oy: Float, nx: Float, ny: Float, deep: Float) { if (b.held) { b.x += nx * deep; b.y += ny * deep; return }; b.x += nx * deep; b.y += ny * deep; val vx = b.vx - b.va * oy; val vy = b.vy + b.va * ox; val vn = vx * nx + vy * ny; if (vn >= 0) return; val rn = ox * ny - oy * nx; val k = 1 / b.m + rn * rn / b.inertia; val j = -(1 + (if (vn < -60) BOUNCE else 0f)) * vn / k; push(b, ox, oy, nx * j, ny * j, 1f)
        val tx = -ny; val vt = vx * tx + vy * nx; val rt = ox * nx - oy * tx; val f = (-vt / (1 / b.m + rt * rt / b.inertia)).coerceIn(-j * GRIP, j * GRIP); push(b, ox, oy, tx * f, nx * f, 1f) }
    private fun push(b: Body, ox: Float, oy: Float, x: Float, y: Float, s: Float) { if (b.held) return; b.vx += s * x / b.m; b.vy += s * y / b.m; b.va += s * (ox * y - oy * x) / b.inertia }
    private fun meet(p: Body, q: Body) { val reach = max(p.bw, p.bh) / 2 + max(q.bw, q.bh) / 2 + 2; if (abs(p.x - q.x) > reach || abs(p.y - q.y) > reach || (p.held && q.held)) return
        for (i in 0 until p.n) for (j in 0 until q.n) { val ax = p.px(i); val ay = p.py(i); val bx = q.px(j); val by = q.py(j); var dx = p.x + ax - q.x - bx; var dy = p.y + ay - q.y - by; var d = hypot(dx, dy); val need = p.r + q.r; if (d >= need) continue; if (d < .01f) { dx = .01f; dy = -.01f; d = .0141f }; val nx = dx / d; val ny = dy / d; val deep = need - d
            val sp = if (p.held) 0f else if (q.held) 1f else q.m / (p.m + q.m); p.x += nx * deep * sp; p.y += ny * deep * sp; q.x -= nx * deep * (1 - sp); q.y -= ny * deep * (1 - sp)
            val ox = ax - nx * p.r; val oy = ay - ny * p.r; val ux = bx + nx * q.r; val uy = by + ny * q.r; val vx = p.vx - p.va * oy - q.vx + q.va * uy; val vy = p.vy + p.va * ox - q.vy - q.va * ux; val vn = vx * nx + vy * ny; if (vn >= 0) continue
            val rp = ox * ny - oy * nx; val rq = ux * ny - uy * nx; val k = (if (p.held) 0f else 1 / p.m + rp * rp / p.inertia) + (if (q.held) 0f else 1 / q.m + rq * rq / q.inertia); val l = -(1 + (if (vn < -60) BOUNCE else 0f)) * vn / k; push(p, ox, oy, nx * l, ny * l, 1f); push(q, ux, uy, nx * l, ny * l, -1f)
            val tx = -ny; val vt = vx * tx + vy * nx; val tp = ox * nx - oy * tx; val tq = ux * nx - uy * tx; val f = (-vt / ((if (p.held) 0f else 1 / p.m + tp * tp / p.inertia) + (if (q.held) 0f else 1 / q.m + tq * tq / q.inertia))).coerceIn(-l * GRIP, l * GRIP); push(p, ox, oy, tx * f, nx * f, 1f); push(q, ux, uy, tx * f, nx * f, -1f) } }
    companion object { const val PULL = 2600f; const val FAST = 2600f; const val BOUNCE = .34f; const val GRIP = .38f; const val CALM = .45f }
}
