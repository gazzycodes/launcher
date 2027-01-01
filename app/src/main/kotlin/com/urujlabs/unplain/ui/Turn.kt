package com.urujlabs.unplain.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.core.Rewind
import kotlin.math.*

/** A moment of today: what is known of it, for the page that shows it. */
class Then(val clock: String, val ago: String, val waited: List<Row>, val apps: List<Pair<String, String>>) { class Row(val key: String, val app: String, val name: String, val head: String, val text: String, val at: String) }

/** Turns the clock with a finger, anywhere on home: one round is an hour. [mid] is the middle of the clock, in pixels. */
@Composable fun Turning(mid: Offset, minute: Int, most: Int, set: (Int) -> Unit, m: Modifier = Modifier) { val now by rememberUpdatedState(minute); val end by rememberUpdatedState(most); val go by rememberUpdatedState(set); val buzz = LocalHapticFeedback.current
    Box(m.fillMaxSize().testTag("turning").semantics { contentDescription = "Turn the clock"; setProgress { v -> go(v.roundToInt()); true }; progressBarRangeInfo = ProgressBarRangeInfo(minute.toFloat(), 0f..most.toFloat().coerceAtLeast(1f)) }.pointerInput(mid) { var a = 0f; var turn = 0f; var from = 0; detectDragGestures(onDragStart = { p -> a = atan2(p.y - mid.y, p.x - mid.x); turn = 0f; from = now }) { c, _ -> c.consume(); val b = atan2(c.position.y - mid.y, c.position.x - mid.x); var d = b - a; if (d > PI) d -= (2 * PI).toFloat(); if (d < -PI) d += (2 * PI).toFloat(); a = b
        // close to the middle a small move is a large angle, so there it counts less
        val r = hypot(c.position.x - mid.x, c.position.y - mid.y); turn += d / (2 * PI).toFloat() * (r / (70 * density)).coerceAtMost(1f); val n = Rewind.turned(from, turn, end); if (n != now) { if (n / 5 != now / 5) buzz.performHapticFeedback(HapticFeedbackType.TextHandleMove); go(n) } } }) }

/** Under home while it is turned back: the day as a line, what waited then, and what was open. */
@Composable fun TurnPanel(t: Then, minute: Int, most: Int, bars: IntArray, icon: @Composable (String) -> State<ImageBitmap?>, set: (Int) -> Unit, open: (String) -> Unit, more: () -> Unit, now: () -> Unit) { val s = LocalSkin.current; val go by rememberUpdatedState(set); val end by rememberUpdatedState(most)
    Column(Modifier.fillMaxWidth().clip(s.sheetTop).background(s.tray).navigationBarsPadding().padding(bottom = 8.dp).testTag("rewind")) {
        Head(t.clock) { Text(t.ago, size = 15.sp, color = s.dim, lines = 1); Pill("Now", now, main = true); Round(Glyphs.GEAR, "Rewind settings", more) }
        // the whole day so far, taller where more came in
        Canvas(Modifier.fillMaxWidth().systemGestureExclusion().padding(horizontal = 16.dp).height(54.dp).testTag("day line").semantics { contentDescription = "Today until now, showing ${t.clock}" }.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); val at = { x: Float -> go((x / size.width * end).roundToInt().coerceIn(0, end)) }; at(d.position.x); d.consume(); while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; at(c.position.x); c.consume() } } }) {
            val n = bars.size; val w = size.width / n; val top = bars.maxOrNull()?.coerceAtLeast(1) ?: 1; val x = size.width * minute / most.coerceAtLeast(1); bars.forEachIndexed { i, b -> val h = (.12f + .78f * b / top) * size.height; drawRoundRect(if ((i + .5f) * w <= x) s.pop else s.soft2, Offset(i * w + w * .16f, size.height - h), Size(w * .68f, h), CornerRadius(w * .3f)) }; drawRoundRect(s.ink, Offset((x - 1.5.dp.toPx()).coerceIn(0f, size.width - 3.dp.toPx()), 0f), Size(3.dp.toPx(), size.height), CornerRadius(2.dp.toPx())) }
        // always as tall, so home above it keeps its size while the clock turns
        Column(Modifier.fillMaxWidth().height(270.dp)) {
        if (t.apps.isNotEmpty()) Scroller(Modifier.padding(top = 8.dp)) { t.apps.forEach { (k, n) -> val b by icon(k); Row(Modifier.clip(s.button).background(s.soft).clickable { open(k) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag("then $n").padding(8.dp, 6.dp, 14.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(30.dp)) { b?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(n, size = 14.5.sp, lines = 1) } } }
        if (t.waited.isEmpty()) Note("Nothing was waiting then.") else LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp)) { items(t.waited, key = { it.key }) { r -> val b by icon(r.app); Row(Modifier.fillMaxWidth().padding(16.dp, 3.dp).clip(s.card).background(s.soft).clickable { open(r.app) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag("waited ${r.head}").padding(12.dp, 9.dp), Arrangement.spacedBy(12.dp)) { Box(Modifier.size(34.dp)) { b?.let { Image(it, null, Modifier.fillMaxSize()) } }; Column(Modifier.weight(1f)) { Text("${r.name}, ${r.at}", size = 13.sp, color = s.dim, lines = 1); if (r.head.isNotEmpty()) Text(r.head, size = 15.5.sp, lines = 1); if (r.text.isNotEmpty()) Text(r.text, size = 14.5.sp, color = s.dim, lines = 2) } } } } }
    }
}

/** Everything about what Rewind remembers: whether it does, of which apps not, and how to erase it. */
@Composable fun RewindPage(on: Boolean, alerts: Boolean, out: Set<String>, apps: List<Pair<String, String>>, size: String, icon: @Composable (String) -> State<ImageBitmap?>, set: (Boolean) -> Unit, allow: () -> Unit, leave: (String, Boolean) -> Unit, erase: () -> Unit, back: () -> Unit) = FullPage("Rewind", back) { val s = LocalSkin.current; var sure by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().testTag("rewind page"), contentPadding = PaddingValues(bottom = 60.dp)) {
        item { Card { Switch("Remember today", "Hold the clock on home and turn it back to see what was waiting then, also what you have cleared since", on, set) } }
        item { Note("While this is on, what your notifications say is written down on this phone, for today only. At midnight it starts empty. Sign-in codes are left out, Android's backup never gets it, and nothing can leave the phone. Widgets that only know the present fade while the clock is turned back.") }
        if (on && !alerts) item { Row(Modifier.padding(16.dp, 4.dp)) { Pill("Allow it to see notifications", allow, main = true) } }
        if (on) item { Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Pill(if (sure) "Press again to erase" else "Erase today", { if (sure) { erase(); sure = false } else sure = true }, glyph = Glyphs.TRASH, tag = "Erase today"); Text(size, size = 14.sp, color = s.dim) } }
        if (on) { item { Text("Never remember these", Modifier.padding(20.dp, 18.dp, 20.dp, 6.dp), 15.sp, s.dim) }; items(apps, key = { it.first }) { (k, n) -> val b by icon(k); val no = k.substringBefore('/') in out; Row(Modifier.fillMaxWidth().padding(16.dp, 3.dp).clip(s.card).background(s.soft).clickable { leave(k.substringBefore('/'), !no) }.semantics(mergeDescendants = true) { role = Role.Checkbox; selected = no }.testTag("leave out $n").padding(10.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(40.dp)) { b?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(n, Modifier.weight(1f), 17.sp, lines = 1); if (no) Glyph(Glyphs.CHECK, 22.dp, s.pop) } } }
    } }
