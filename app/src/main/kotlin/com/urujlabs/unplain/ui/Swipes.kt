package com.urujlabs.unplain.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.*

/** Which way a finger went: up, down, left or right. */
fun way(dx: Float, dy: Float): Char = if (abs(dy) > abs(dx)) (if (dy < 0) 'u' else 'd') else if (dx < 0) 'l' else 'r'

/** Whether a finger is on the launcher's own window right now. Whatever follows a finger looks here once it has lost it. */
object Touch { var down by mutableStateOf(false) }

/** A page that a finger pulls over home and pushes away again. [at] is 0 while home is in full view and 1 when the page is. */
class Pull<P : Any> {
    var page by mutableStateOf<P?>(null); var from by mutableStateOf('u'); var at by mutableFloatStateOf(0f); private set
    /** How far, in pixels, a finger travels to bring the page all the way in. */
    var tall = 1f; var wide = 1f; val sideways get() = from == 'l' || from == 'r'; private val range get() = if (sideways) wide else tall * .72f
    lateinit var scope: CoroutineScope; private var job: Job? = null; private var aim = 0f
    /** Movement towards open. */
    fun along(dx: Float, dy: Float) = when (from) { 'u' -> -dy; 'd' -> dy; 'l' -> -dx; else -> dx }
    val sign get() = if (from == 'u' || from == 'l') -1f else 1f
    fun grab(p: P, dir: Char) { job?.cancel(); if (page != p || from != dir) at = 0f; from = dir; page = p; aim = -1f; base = at }
    private var base = 0f
    /** Away at once, for when nobody is looking. */
    fun drop() { job?.cancel(); at = 0f; aim = 0f; page = null }
    /** A page that is all the way in can leave any way. After this, [way] is the way out. */
    fun turn(way: Char) { if (at >= 1f && !deaf) from = when (way) { 'd' -> 'u'; 'u' -> 'd'; 'r' -> 'l'; else -> 'r' } }
    fun hold() { if (deaf) return; job?.cancel(); aim = -1f }
    /** Whether a finger is on it, whether that finger means nothing any more because someone went home meanwhile, and whether the page should be there at all. */
    var touched by mutableStateOf(false); var deaf = false; var want: () -> Boolean = { at > .5f }
    /**
     * A page never rests halfway. Android can take a finger away without a word, in the middle of anything, so this doesn't wait to be told:
     * as soon as no finger is down and nothing moves, the page goes all the way in or all the way out, whichever is right.
     */
    suspend fun watch() = snapshotFlow { listOf(page, at, touched, want()) }.collectLatest { if (page == null && at != 0f && job?.isActive != true) at = 0f; while (page != null && !touched && (at < 1f || !want())) { delay(140); if (!touched && job?.isActive != true) { val w = want(); if (!w && at <= 0f) { aim = 0f; page = null } else settle(w) } } }
    fun put(px: Float) { if (deaf || page == null) return; at = (base + px / range).coerceIn(0f, 1f) }
    fun push(px: Float) { if (deaf || page == null) return; hold(); at = (at + px / range).coerceIn(0f, 1f) }
    /** Whether letting go now, at [v] pixels a second towards open, opens it. */
    fun opens(v: Float, was: Boolean) = if (abs(v) > 420 * density) v > 0 else at > (if (was) .72f else .3f)
    var density = 1f; var bounce = 0f
    fun settle(open: Boolean, v: Float = 0f) {
        if (page == null) { drop(); return }
        val to = if (open) 1f else 0f; if (aim == to && job?.isActive == true) return; aim = to; job?.cancel(); if (at == to) { if (!open) page = null; return }
        job = scope.launch { animate(at, to, v / range, spring(if (open) 1f - bounce * .35f else 1f, 340f, .0008f)) { x, _ -> at = x.coerceIn(0f, 1f) }; at = to; if (!open) page = null }
    }
}

/** What swipes over home do. A page follows the finger; anything else makes home give a little, and happens once the finger has gone far enough. */
class Swipes(private val home: HomeView, private val pull: Pull<*>, private val grab: (Char) -> Boolean, private val quick: (Char) -> Boolean, private val fire: (Char) -> Unit, private val done: (Boolean, Float) -> Unit, private val ready: () -> Boolean, private val haptic: () -> Boolean) {
    private var dir = ' '; private var pulling = false; private var off = 0f; private var spent = false; private var over = false; private val d = home.resources.displayMetrics.density
    private fun far(dx: Float, dy: Float) = when (dir) { 'u' -> -dy; 'd' -> dy; 'l' -> -dx; else -> dx }
    fun start(way: Char) { dir = if (ready()) way else ' '; pulling = false; spent = false; over = false; off = -1f; if (dir != ' ') pulling = grab(way) }
    fun move(dx: Float, dy: Float) { if (dir == ' ') return; val f = far(dx, dy); if (off < 0) off = f.coerceIn(0f, 24 * d); val n = f - off
        if (pulling) pull.put(n) else if (!spent) { home.tug(dir, n); if (quick(dir)) { if (n > 44 * d) { spent = true; home.untug(); fire(dir) } } else if ((n > 64 * d) != over) { over = !over; if (over && haptic()) home.tick() } } }
    /** The finger is gone and nobody said so. */
    fun rest() { if (dir != ' ') end(0f, 0f); home.rest() }
    /** The rest of this swipe means nothing any more, because something else already happened. */
    fun forget() { dir = ' '; home.untug() }
    fun end(vx: Float, vy: Float) { if (dir == ' ') return; val v = far(vx, vy); if (pulling) { val open = pull.opens(v, false); done(open, v) } else if (!spent) { home.untug(); if (over || (v > 700 * d && pull.at == 0f)) fire(dir) }; dir = ' ' }
}
fun View.tick() { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

/** Swipes that start on a widget on home. The widget keeps taps and its own scrolling; anything else moves home. */
fun Modifier.homeSwipes(s: Swipes, blank: () -> Unit = {}) = pointerInput(s) { awaitEachGesture {
    val d = awaitFirstDown(requireUnconsumed = false); val v = VelocityTracker(); v.addPosition(d.uptimeMillis, d.position); val slop = viewConfiguration.touchSlop * 1.5f; var on = false; var free = true
    while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; val m = c.position - d.position; v.addPosition(c.uptimeMillis, c.position)
        if (!on) { if (c.isConsumed) free = false; if (free && !c.pressed && c.uptimeMillis - d.uptimeMillis < 300) blank(); if (c.isConsumed || !c.pressed) break; if (m.getDistance() > slop) { on = true; s.start(way(m.x, m.y)) } }
        if (on) { if (!c.pressed) break; c.consume(); s.move(m.x, m.y) } }
    if (on) { val k = v.calculateVelocity(); s.end(k.x, k.y) }
} }

/**
 * Lets a finger send a pulled page away, whichever way it goes: down, up, left or right. The page leaves the way the finger moves.
 * From a list it works once the list has no further to go. Upwards, unless it isn't [firm], that takes a new and longer swipe, so running to the end of the apps doesn't close them.
 */
fun <P : Any> Modifier.pushBack(p: Pull<P>, never: String = "", firm: Boolean = true, close: () -> Unit) = composed { val nowNever by rememberUpdatedState(never); val nowFirm by rememberUpdatedState(firm); val done by rememberUpdatedState(close)
    fun end(v: Float) { if (p.deaf || !p.want()) return p.settle(false); val open = p.opens(v, true); if (open) p.settle(true, v) else { p.settle(false, v); done() } }
    val link = remember(p) { object : NestedScrollConnection {
        private var moved = false; private var ran = 0f
        private fun part(o: Offset) = if (p.sideways) o.x else o.y
        private fun give(px: Float) = if (p.sideways) Offset(px, 0f) else Offset(0f, px)
        // while it is partly away, moving back brings it in before the list scrolls again
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { val g = part(available) * p.sign; if (source != NestedScrollSource.UserInput || p.at >= 1f || g <= 0) return Offset.Zero; p.push(g); return give(part(available)) }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (source != NestedScrollSource.UserInput) return Offset.Zero; ran += abs(consumed.y) + abs(consumed.x)
            if (p.at >= 1f) { if (abs(available.y) < .5f || (nowFirm && available.y < 0 && ran > 6 * p.density) || (if (available.y > 0) 'd' else 'u') in nowNever) return Offset.Zero; p.turn(if (available.y > 0) 'd' else 'u') }
            val g = part(available) * p.sign; if (g >= 0) return Offset.Zero; moved = true; p.push(g); return give(part(available)) }
        override suspend fun onPreFling(available: Velocity): Velocity { ran = 0f; if (p.at >= 1f || !moved) { moved = false; return Velocity.Zero }; moved = false; end(if (nowFirm && p.from == 'd' && p.at > .86f) 0f else (if (p.sideways) available.x else available.y) * p.sign); return available }
    } }
    @Composable fun Modifier.along(side: Boolean) = draggable(rememberDraggableState { val way = if (side) (if (it > 0) 'r' else 'l') else if (it > 0) 'd' else 'u'; val stuck = p.at >= 1f && way in nowNever; if (p.at >= 1f && it != 0f && !stuck) p.turn(way); if (!stuck && p.sideways == side) p.push(it * p.sign) }, if (side) Orientation.Horizontal else Orientation.Vertical, onDragStopped = { if (p.sideways == side) end(it * p.sign) else end(0f) })
    nestedScroll(link).along(false).along(true)
}

/** A sheet or page that can be flicked away in one direction: 'd' down for sheets, 'r' to the right for pages that opened from the right. */
fun Modifier.flickAway(dir: Char, close: () -> Unit) = composed {
    var off by remember { mutableFloatStateOf(0f) }; val scope = rememberCoroutineScope(); val done by rememberUpdatedState(close); var job by remember { mutableStateOf<Job?>(null) }; var size by remember { mutableFloatStateOf(1f) }; val side = dir == 'r'
    fun end(v: Float) { if (off <= 0f) return; if (v > 900 || (v > -300 && off > size * .33f)) done() else job = scope.launch { animate(off, 0f, v, spring(.9f, 420f)) { x, _ -> off = x.coerceAtLeast(0f) } } }
    val link = remember { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { val g = if (side) available.x else available.y; if (source != NestedScrollSource.UserInput || off <= 0f || g >= 0) return Offset.Zero; val take = max(g, -off); off += take; return if (side) Offset(take, 0f) else Offset(0f, take) }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { val g = if (side) available.x else available.y; if (source != NestedScrollSource.UserInput || g <= 0) return Offset.Zero; job?.cancel(); off += g; return if (side) Offset(g, 0f) else Offset(0f, g) }
        override suspend fun onPreFling(available: Velocity): Velocity { if (off <= 0f) return Velocity.Zero; end(if (side) available.x else available.y); return available }
    } }
    // the finger can be taken away without a word, and closing can turn out not to happen. Either way it doesn't stay halfway
    val touch = Touch.down; LaunchedEffect(touch) { if (!touch) { delay(160); if (off > 0f && job?.isActive != true) end(0f); while (off > 0f) { delay(700); if (off > 0f && job?.isActive != true) job = scope.launch { animate(off, 0f, 0f, spring(.9f, 420f)) { x, _ -> off = x.coerceAtLeast(0f) } } } } }
    graphicsLayer { size = if (side) this.size.width else this.size.height; if (side) translationX = off else translationY = off; if (side) alpha = 1 - (off / size).coerceIn(0f, 1f) * .8f }
        .then(if (side) Modifier else Modifier.nestedScroll(link)).draggable(rememberDraggableState { job?.cancel(); off = (off + it).coerceAtLeast(0f) }, if (side) Orientation.Horizontal else Orientation.Vertical, onDragStopped = { end(it) })
}
