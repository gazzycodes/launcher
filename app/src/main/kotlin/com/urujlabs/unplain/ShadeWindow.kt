package com.urujlabs.unplain

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.*
import android.widget.FrameLayout
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.*
import androidx.savedstate.*
import com.urujlabs.unplain.core.Engine
import com.urujlabs.unplain.core.Piece
import com.urujlabs.unplain.draw.HomePainter
import com.urujlabs.unplain.draw.Pen
import com.urujlabs.unplain.ui.*
import kotlin.math.abs

/** The spot at the top left that pulls the launcher's own shade down over any app. It draws nothing. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Corner(c: Context) : View(c) {
    var moved: (MotionEvent, Float, Float) -> Unit = { _, _, _ -> }; private var y0 = 0f; private var x0 = 0f; private var going = false; private var shy = false; private val slop = ViewConfiguration.get(c).scaledTouchSlop; private val track = VelocityTracker.obtain()
    /** Two taps on the corner do what two taps on an empty spot of home do, when that is locking. */
    var double: () -> Unit = {}; private var tapped = 0L
    /** One tap and a long press, for a spot that stands in for something else. */
    var tap: (() -> Unit)? = null; var hold: (() -> Unit)? = null; private var held = false; private val long = Runnable { hold?.let { held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); it() } }
    /** Android took the finger away before it moved far enough here to count as a pull. */
    var taken: () -> Unit = {}
    /** Whether an app has the whole screen. The corner gets out of the way then, so a game or a film has every touch. */
    var full: (Boolean) -> Unit = {}; private var hid = false; private val wm = c.getSystemService(WindowManager::class.java)!!
    init { if (Build.VERSION.SDK_INT < 30) @Suppress("DEPRECATION") setOnSystemUiVisibilityChangeListener { v -> hid = v and SYSTEM_UI_FLAG_FULLSCREEN != 0; full(hid) } }
    /** A window above the status bar isn't told about it, so it is asked when it matters: at a touch, and every few seconds while the corner is out of the way. */
    private fun hidden(): Boolean = if (Build.VERSION.SDK_INT < 30) hid else runCatching { !wm.currentWindowMetrics.windowInsets.isVisible(WindowInsets.Type.statusBars()) }.getOrDefault(false)
    private val again = object : Runnable { override fun run() { if (hidden()) postDelayed(this, 3000) else full(false) } }
    override fun onDetachedFromWindow() { removeCallbacks(again); removeCallbacks(long); if (going) { going = false; val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0f, 0f, 0); moved(e, 0f, 0f); e.recycle() }; super.onDetachedFromWindow() }
    override fun onTouchEvent(e: MotionEvent): Boolean { val m = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }; if (e.actionMasked == MotionEvent.ACTION_DOWN) track.clear(); track.addMovement(m); m.recycle()
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; going = false; held = false; if (hold != null) postDelayed(long, 480); shy = hidden(); if (shy && Build.VERSION.SDK_INT >= 30) { full(true); removeCallbacks(again); postDelayed(again, 3000) } }
            MotionEvent.ACTION_MOVE -> { val dy = e.rawY - y0; if (abs(dy) > slop || abs(e.rawX - x0) > slop) removeCallbacks(long); if (!going && !shy && !held && dy > slop && dy > abs(e.rawX - x0)) { going = true; y0 = e.rawY }; if (going) moved(e, e.rawY - y0, 0f) else if (abs(e.rawX - x0) > slop) tapped = 0L }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { removeCallbacks(long); if (held) Unit else if (going) { going = false; track.computeCurrentVelocity(1000); moved(e, e.rawY - y0, track.yVelocity) } else if (shy) Unit else if (e.actionMasked == MotionEvent.ACTION_CANCEL) taken() else { val one = tap; if (one != null) { if (abs(e.rawX - x0) < slop && abs(e.rawY - y0) < slop) { performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); one() } } else if (e.eventTime - tapped < ViewConfiguration.getDoubleTapTimeout()) { tapped = 0; double() } else tapped = e.eventTime } } }
        return true }
}

/** The launcher's own shade in a window of its own, for use over other apps. */
class ShadeWindow(private val s: Context, private val desk: Desk, private val closed: () -> Unit) {
    /** Compose needs something that says when it may run. This runs for as long as the window is there. */
    private class Life : LifecycleOwner, SavedStateRegistryOwner { private val r = LifecycleRegistry(this); private val c = SavedStateRegistryController.create(this); override val lifecycle: Lifecycle get() = r; override val savedStateRegistry get() = c.savedStateRegistry
        fun go() { c.performRestore(null); r.currentState = Lifecycle.State.RESUMED }
        fun end() { r.currentState = Lifecycle.State.DESTROYED } }
    private val life = Life().also { it.go() }; private val pull = Pull<String>(); private var ready = false; private var last = 0f; private var over = false
    val view: View = object : FrameLayout(s) { override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) shut(); return true }; return super.dispatchKeyEvent(e) }
        override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) pull.deaf = false; val t = super.dispatchTouchEvent(e); pull.touched = e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL; return t }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); if (Build.VERSION.SDK_INT >= 33) findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { shut() } } }.also { f -> f.noLongShots(); f.setViewTreeLifecycleOwner(life); f.setViewTreeSavedStateRegistryOwner(life); f.addView(ComposeView(s).apply { setContent { Page() } }) }
    init { val m = s.resources.displayMetrics; pull.density = m.density; pull.tall = m.heightPixels.toFloat(); pull.wide = m.widthPixels.toFloat(); pull.grab("shade", 'd') }
    val whole get() = pull.at >= 1f
    /** Comes down without a finger. */
    fun fall() { pull.touched = false; open = true; if (ready) pull.settle(true) else late = true }
    fun follow(dy: Float) { last = dy; pull.touched = true; pull.put(dy) }
    fun letGo(v: Float) { pull.touched = false; open = pull.opens(v, false); if (ready) pull.settle(open, v) else if (!open) gone() else late = true }
    private var late = false; private var open = false
    fun shut() { open = false; pull.deaf = pull.touched; if (ready) pull.settle(false) else gone() }
    fun gone() { if (over) return; over = true; runCatching { s.getSystemService(WindowManager::class.java)!!.removeViewImmediate(view) }; life.end(); closed() }
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Composable private fun Page() {
        pull.scope = rememberCoroutineScope(); LaunchedEffect(Unit) { pull.want = { open }; pull.watch() }; LaunchedEffect(Unit) { ready = true; if (late) pull.settle(true); snapshotFlow { pull.page }.collect { if (it == null) gone() } }
        val q = remember { Engine.dress(desk.derived(), desk.seen.pieces[Piece.SHADE]) }; val f = Engine.FONTS[q.font]; val skin = remember { Skin(q, faceOf(desk.type.face(f.name, f.weight)), faceOf(desk.type.face(f.text, maxOf(f.textWeight, 500))), true, desk.seen.pieces[Piece.SHADE] ?: Piece()) }; val painter = remember { HomePainter(Pen(desk.type)) }
        CompositionLocalProvider(LocalSkin provides skin, LocalBare provides skin, LocalFace provides skin.words, LocalPainter provides painter, LocalIndication provides Press(skin.ink)) {
            Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.drawBehind { drawRect(skin.tray.copy(alpha = .96f * skin.solid * (pull.at / .5f).coerceIn(0f, 1f))) }) { Box(Modifier.fillMaxSize().graphicsLayer { translationY = -(1 - pull.at) * size.height * .72f; alpha = ((pull.at - .12f) / .4f).coerceIn(0f, 1f) }.clickable(remember { MutableInteractionSource() }, null) {}.pushBack(pull, "d", false) { open = false }) {
                ShadePage(desk, { i -> desk.apps.start(i) }, { shut(); MainActivity.edit(s, "wear shade") }) { shut() } } } }
    }
}
