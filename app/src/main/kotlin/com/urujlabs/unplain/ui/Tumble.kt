package com.urujlabs.unplain.ui

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Choreographer
import com.urujlabs.unplain.core.Loose
import kotlin.math.*

/**
 * Lets the pieces of home go and picks them up again. It draws and listens to the phone's movement only while something moves, and for a little
 * while after someone came home or touched the screen. With everything at rest, or home out of sight, nothing runs.
 */
class Tumble(private val c: Context, private val room: () -> Loose?, private val draw: (Map<String, FloatArray>?) -> Unit, private val rest: () -> Unit) : SensorEventListener, Choreographer.FrameCallback {
    /** Whether a shake lets the pieces go. */
    var shakes = false; set(v) { if (field != v) { field = v; listen() } }
    /** Whether home is in front and nothing covers it. */
    var seen = false; set(v) { if (field != v) { field = v; if (v) near() else { until = 0; listen(); run(false) } } }
    var loose: Loose? = null; private set
    private val sm = c.getSystemService(Context.SENSOR_SERVICE) as SensorManager; private val meter = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); private var on = false; private var until = 0L; private var running = false; private var last = 0L; private var spin = 0
    private val hand = android.os.Handler(android.os.Looper.getMainLooper()); private val off = Runnable { listen() }
    /** Someone is here: for a while it notices how the phone is held. */
    fun near() { until = android.os.SystemClock.uptimeMillis() + NEAR; hand.removeCallbacks(off); hand.postDelayed(off, NEAR + 20); listen(); if (loose?.still == false) run(true) }
    val listening get() = on; val moving get() = running
    private fun listen() { val saver = (c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode; val want = seen && meter != null && (running || (android.os.SystemClock.uptimeMillis() < until && (loose != null || (shakes && !saver)))); if (want == on) return; on = want; if (want) sm.registerListener(this, meter, SensorManager.SENSOR_DELAY_GAME) else sm.unregisterListener(this) }

    /** Lets everything go. False where the look has no pieces that could fall. */
    fun drop(kick: Float): Boolean { back?.cancel(); val l = loose ?: room()?.takeIf { it.all.isNotEmpty() } ?: return false; val first = loose == null; loose = l; kept = null; l.kick(kick, spin++); if (first && !ValueAnimator.areAnimatorsEnabled()) { settle(l) } else run(true); near(); return true }
    private fun settle(l: Loose) { var n = 0; while (!l.still && n++ < 1200) l.step(1 / 60f); show(); rest() }
    private fun run(want: Boolean) { val go = want && seen && loose != null; if (go == running) return; running = go; last = 0; if (go) Choreographer.getInstance().postFrameCallback(this) else Choreographer.getInstance().removeFrameCallback(this); listen() }
    override fun doFrame(t: Long) { val l = loose; if (!running || l == null) return; if (last != 0L) l.step((t - last) / 1e9f); last = t; show(); if (l.still) { run(false); rest() } else Choreographer.getInstance().postFrameCallback(this) }
    private fun show() { draw(loose?.all?.associate { it.key to floatArrayOf(it.x - it.x0, it.y - it.y0, it.a) }) }

    // ---- by hand ----
    fun body(key: String) = loose?.all?.find { it.key == key }
    fun grab(b: Loose.Body) { b.held = true; loose?.wake(); run(true); near() }
    fun pull(b: Loose.Body, x: Float, y: Float) { b.x = x; b.y = y }
    fun toss(b: Loose.Body, vx: Float, vy: Float) { b.held = false; b.vx = vx.coerceIn(-Loose.FAST, Loose.FAST); b.vy = vy.coerceIn(-Loose.FAST, Loose.FAST); b.va = vx / 300f; loose?.wake(); run(true); near() }

    // ---- tidying ----
    private var back: ValueAnimator? = null; private var kept: Loose? = null
    /** Everything flies back to its place. What lay where is kept until something else happens, so it can be undone. */
    fun tidy(fast: Boolean = false) { val l = loose ?: return; run(false); loose = null; kept = l; listen(); if (fast) { draw(null); rest(); return }; val from = l.all.associate { b -> b.key to floatArrayOf(b.x - b.x0, b.y - b.y0, atan2(sin(b.a), cos(b.a))) }
        back = ValueAnimator.ofFloat(1f, 0f).apply { duration = 480; interpolator = HomeView.Spring(.2f); addUpdateListener { v -> val k = v.animatedValue as Float; draw(if (k == 0f && v.animatedFraction >= 1f) null else from.mapValues { (_, f) -> floatArrayOf(f[0] * k, f[1] * k, f[2] * k) }) }; addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { if (loose == null) draw(null); rest() } }); start() } }
    val canUndo get() = kept != null
    fun undo() { val k = kept ?: return; back?.cancel(); kept = null; loose = k; show(); rest() }
    /** Something about home changed, so nothing that lay around fits any more. */
    fun forget() { back?.cancel(); run(false); loose = null; kept = null; draw(null) }

    // ---- how the phone is held ----
    private var ax = 0f; private var ay = 9.8f; private var shaken = 0L; private var count = 0
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    override fun onSensorChanged(e: SensorEvent) { ax += (e.values[0] - ax) * .18f; ay += (e.values[1] - ay) * .18f; loose?.let { val was = it.still; it.tilt(-ax / 9.81f, ay / 9.81f); if (was && !it.still) run(true) }
        val f = hypot(hypot(e.values[0], e.values[1]), e.values[2]); val now = android.os.SystemClock.uptimeMillis(); if (abs(f - 9.81f) > 11f && now - shaken > 90) { count = if (now - shaken < 700) count + 1 else 1; shaken = now; if (count >= 3 && (shakes || loose != null)) { count = 0; drop((abs(f - 9.81f) / 14f).coerceIn(.7f, 1.6f)) } } }
    companion object { const val NEAR = 15_000L }
}
