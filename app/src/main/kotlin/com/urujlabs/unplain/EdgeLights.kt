package com.urujlabs.unplain

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.*
import android.view.animation.LinearInterpolator
import com.urujlabs.unplain.core.Derived
import com.urujlabs.unplain.core.Prefs
import com.urujlabs.unplain.draw.Lights

/**
 * The lights along the edges, over whatever is open. Four thin windows, one per edge, so the middle of the screen is never covered and every touch goes through.
 * They exist only while they shine: nothing waits, listens or draws in between.
 */
class EdgeLights(private val c: Context, private val wm: WindowManager, private val lp: (Int, Int, Int) -> WindowManager.LayoutParams, private val plain: Boolean, private val set: () -> Pair<Derived, Prefs>) {
    private class Strip(c: Context, val art: Lights, val at: Rect) : View(c) { var first: (() -> Unit)? = null; private val part = RectF(at); init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(cv: Canvas) { drawn++; first?.let { first = null; post(it) }; cv.translate(-at.left.toFloat(), -at.top.toFloat()); art.draw(cv, part) } }
    private var strips = emptyList<Strip>(); private var anim: ValueAnimator? = null; private var act = -1; private var ending = false
    /** How often they were drawn since the phone started, for tests. */
    companion object { @Volatile var drawn = 0; /** A phone that nobody answers doesn't glow for longer than this. */ private const val MOST = 60_000L }
    /** What is lit right now, for tests. */
    val on get() = strips.isNotEmpty()
    fun size() = Point().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(it) }

    /** Shines once for something that happened. A call is never interrupted by less. */
    fun once(a: Int, app: Int? = null, charge: Float = 1f) { if (act == Lights.RINGS && a != Lights.RINGS) return; start(a, app, charge) }
    /** Goes on until [quiet], for as long as the phone rings. */
    fun ring() { if (act == Lights.RINGS && !ending) return; start(Lights.RINGS, null, 1f) }
    fun quiet() { if (act == Lights.RINGS) { ending = true; if (anim?.isStarted != true) gone() } }
    private fun start(a: Int, app: Int?, charge: Float) {
        gone(); val (q, p) = set(); val s = size(); val art = Lights(c.resources.displayMetrics.density); art.look(q, p, app); val k = art.depth.toInt() + 1; val w = s.x; val h = s.y; val r = when (p.lightWhere) { 1 -> listOf(Rect(0, 0, k, h), Rect(w - k, 0, w, h)); 2 -> listOf(Rect(0, 0, w, k), Rect(0, h - k, w, h)); else -> listOf(Rect(0, 0, w, k), Rect(0, h - k, w, h), Rect(0, k, k, h - k), Rect(w - k, k, w, h - k)) }
        strips = r.map { Strip(c, art, it) }; if (Build.VERSION.SDK_INT < 29) strips.forEach { it.setLayerType(View.LAYER_TYPE_SOFTWARE, null) }
        // Android lets touches through a plain window only when it is a little see-through
        val ok = runCatching { strips.forEach { v -> wm.addView(v, lp(v.at.width(), v.at.height(), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply { gravity = Gravity.TOP or Gravity.LEFT; x = v.at.left; y = v.at.top; title = "Edge lights"; if (plain) alpha = .8f }) } }.isSuccess; if (!ok) return gone()
        act = a; ending = false; var all = if (a == Lights.RINGS) 0f else 1f; val ms = Lights.time(a, p.lightMove); var began = 0L; var last = 0L
        val run = ValueAnimator.ofFloat(0f, 1f).apply { duration = ms; interpolator = LinearInterpolator(); if (a == Lights.RINGS) repeatCount = ValueAnimator.INFINITE
            addUpdateListener { val now = android.os.SystemClock.uptimeMillis(); val dt = (now - last) / 450f; last = now
                if (a == Lights.RINGS) { all = (all + if (ending || now - began > MOST) -dt else dt).coerceIn(0f, 1f); if (all <= 0f && now - began > 300) { gone(); return@addUpdateListener } }
                art.light(a, it.animatedFraction, all, charge); strips.forEach { v -> v.invalidate() } }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(x: android.animation.Animator) { if (anim === x) gone() } }) }; anim = run
        // the clock starts with the first real picture: a busy phone can take a moment to put the windows up
        strips.first().first = { val v = strips.firstOrNull(); if (anim === run && v != null) { art.fit(w.toFloat(), h.toFloat(), Lights.corner(v)); began = android.os.SystemClock.uptimeMillis(); last = began; run.start() } }; strips.first().postDelayed({ if (anim === run && !run.isStarted) gone() }, 4000) }
    /** Away at once: the screen went off, the phone was turned, or they were switched off. */
    fun gone() { val a = anim; anim = null; act = -1; a?.cancel(); val l = strips; strips = emptyList(); l.forEach { v -> runCatching { wm.removeViewImmediate(v) } } }
}

/**
 * Shows the lights on a phone that lies there dark and locked: a black page over the lock screen that wakes the screen, shines once and is gone. It never says whose notification it is.
 * The screen is on for a few seconds each time, so this is off until someone asks for it.
 */
class DarkLights : Activity() {
    private var anim: ValueAnimator? = null; private val hand = Handler(Looper.getMainLooper()); private var over = false; private val began = android.os.SystemClock.uptimeMillis()
    override fun onCreate(b: Bundle?) { super.onCreate(b); if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) } else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        val desk = (application as LauncherApp).desk; val p = desk.store.state.value.prefs; val art = Lights(resources.displayMetrics.density); art.look(desk.derived(), p, intent.getIntExtra("color", 0).takeIf { it != 0 })
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        val v = object : View(this) { override fun onDraw(cv: Canvas) { cv.drawColor(Color.BLACK); art.draw(cv) }; @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { touched = true; end(false); return true } }; v.contentDescription = "Edge lights"; if (Build.VERSION.SDK_INT < 29) v.setLayerType(View.LAYER_TYPE_SOFTWARE, null); setContentView(v)
        @Suppress("DEPRECATION") v.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        shown = true; touched = false; if (Build.VERSION.SDK_INT < 29) runCatching { @Suppress("DEPRECATION") service(PowerManager::class.java).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "unplain:lights").acquire(3500) } /* older ones don't wake for a page alone */; val a = ValueAnimator.ofFloat(0f, 1f).apply { duration = Lights.time(Lights.NOTE, p.lightMove); startDelay = 180; interpolator = LinearInterpolator(); addUpdateListener { if (v.width > 0) { art.fit(v.width.toFloat(), v.height.toFloat(), Lights.corner(v)); art.light(Lights.NOTE, it.animatedFraction); v.invalidate() } }; addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(x: android.animation.Animator) = end(true) }) }; anim = a; hand.postDelayed({ begin() }, 1500); hand.postDelayed({ end(true) }, 7000) }
    /** Android first fades its lock screen away. The lights wait for that, or half of them would be missed. */
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) begin() }
    private fun begin() { if (!over && anim?.isStarted == false) anim?.start() }
    /** With [sleep] nobody touched it, so the screen goes dark again: at once where the launcher may do that, and by Android's own short lock screen time everywhere else. */
    private fun end(sleep: Boolean) { if (over) return; over = true; shown = false; anim?.cancel(); if (sleep) Above.lock(this); finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }
    /** Before Android 10 a page that wakes the screen is stopped once and started again on the way up. That isn't the end yet. */
    override fun onStop() { super.onStop(); if (!over && android.os.SystemClock.uptimeMillis() - began > 1200) { over = true; shown = false; anim?.cancel(); finish() } }
    override fun onDestroy() { shown = false; hand.removeCallbacksAndMessages(null); super.onDestroy() }

    companion object {
        @Volatile var shown = false; private set
        /** Whether the last ones were ended by a touch, for tests. */
        @Volatile var touched = false; private set
        private var last = 0L
        /** Shows them once, unless the phone lies in a pocket or face down, saves battery, or did so a moment ago. Only on a phone locked with a PIN, pattern or finger: that lock screen always comes back afterwards and goes dark by itself within seconds, while an open app would stay lit. */
        fun show(c: Context, color: Int?) { val now = android.os.SystemClock.elapsedRealtime(); val pm = c.service(PowerManager::class.java); if (now - last < 15_000 || pm.isPowerSaveMode || pm.isInteractive || !c.service(android.app.KeyguardManager::class.java).let { it.isKeyguardLocked && it.isKeyguardSecure } || (!Hands.on && !android.provider.Settings.canDrawOverlays(c))) return; last = now
            // the phone may fall asleep again right after the notification, before the sensor has answered
            val wake = runCatching { pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "unplain:lights").apply { acquire(4000) } }.getOrNull(); val sm = c.service(SensorManager::class.java); val near = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY); val h = Handler(Looper.getMainLooper()); var done = false
            fun go(free: Boolean) { if (done) return; done = true; if (free && !pm.isInteractive) runCatching { c.startActivity(Intent(c, DarkLights::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS).putExtra("color", color ?: 0)) }; h.postDelayed({ runCatching { if (wake?.isHeld == true) wake.release() } }, 1500) }
            if (near == null) return go(true); val l = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, a: Int) {}; override fun onSensorChanged(e: SensorEvent) { sm.unregisterListener(this); go(e.values[0] >= minOf(near.maximumRange, 5f)) } }; sm.registerListener(l, near, SensorManager.SENSOR_DELAY_FASTEST); h.postDelayed({ sm.unregisterListener(l); go(true) }, 500) }
        /** Lets the next one come at once, for tests. */
        fun fresh() { last = 0 }
    }
}
