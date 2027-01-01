package com.urujlabs.unplain.ui

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.core.animate
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.Desk
import com.urujlabs.unplain.Hands
import com.urujlabs.unplain.Player
import com.urujlabs.unplain.Playing
import com.urujlabs.unplain.visit
import com.urujlabs.unplain.data.Alerts
import com.urujlabs.unplain.data.Note
import com.urujlabs.unplain.data.Quick
import com.urujlabs.unplain.draw.Item
import kotlinx.coroutines.*
import kotlin.math.abs

/** Opens what a notification points to, from wherever the shade is. */
fun PendingIntent.go() = runCatching { if (Build.VERSION.SDK_INT >= 34) send(ActivityOptions.makeBasic().apply { pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED }.toBundle()) else send() }.isSuccess
/** Opens what [to] points to. Some notifications and players name nothing that opens, and then it is the app itself, so that a tap never does nothing. */
fun Desk.follow(to: PendingIntent?, pkg: String, user: android.os.UserHandle): Boolean = (to?.go() == true && true.also { com.urujlabs.unplain.data.Alerts.opened(pkg, user) }) || apps.all.value?.firstOrNull { it.pkg == pkg && it.user == user && !it.frozen }?.let { apps.open(it, null) } == true
private fun ago(at: Long): String { val m = (System.currentTimeMillis() - at) / 60_000; return if (m < 1) "now" else if (m < 60) "${m}m" else if (m < 24 * 60) "${m / 60}h" else "${m / 1440}d" }

/** The launcher's own notification shade, in the look. It is the same one on home and over other apps. */
@Composable fun ShadePage(desk: Desk, start: (Intent) -> Unit, style: () -> Unit, close: () -> Unit) {
    val s = LocalSkin.current; val scope = rememberCoroutineScope(); val waiting by Alerts.notes.collectAsState(); val apps by desk.apps.all.collectAsState(); val art by desk.artVersion.collectAsState(); var turn by remember { mutableIntStateOf(0) }; val quick = desk.quickly
    DisposableEffect(Unit) { quick.watch(true); onDispose { quick.watch(false) } }
    LaunchedEffect(Unit) { while (true) { delay(3000); turn++ } } // while it is open, so the switches and the clock stay true
    val tiles by produceState(emptyList<Quick.Tile>(), turn) { value = withContext(Dispatchers.IO) { runCatching { quick.tiles() }.getOrDefault(emptyList()) } }; var play by remember { mutableStateOf(Playing.now(desk.ctx)) }; DisposableEffect(Unit) { val live = Player(desk.ctx) { play = it }; live.start(); onDispose { live.stop() } }; val notes = remember(waiting, play?.pkg) { waiting.filter { !it.media || it.pkg != play?.pkg } }; val now = remember(turn) { desk.now() }
    var vol by remember { mutableIntStateOf(quick.volume) }; var light by remember { mutableIntStateOf(quick.light) }; val canLight = remember(turn) { quick.canLight }
    LaunchedEffect(turn) { vol = quick.volume; light = quick.light }
    val cells = remember(notes.map { it.pkg }.toSet(), apps, art, s.q) { val by = apps?.filter { it.main }?.associateBy { it.pkg } ?: emptyMap(); val all = desk.items(desk.seen, notes.mapNotNull { by[it.pkg]?.key }.distinct()).associateBy { it.key }; notes.map { it.pkg }.distinct().associateWith { p -> by[p]?.let { all[it.key] }?.let { Item(it.key, it.name, it.art, null) } } }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().testTag("shade")) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("${now.hh}:${now.mm}", Modifier.clip(s.small).clickable { if (desk.visit("alarms")) close() }.semantics { contentDescription = "Alarms"; role = Role.Button }.testTag("shade clock"), 40.sp * s.headSize, face = s.display, lines = 1); Text(now.date, Modifier.clip(s.small).clickable { if (desk.visit("date")) close() }.semantics { role = Role.Button }.testTag("shade date"), 14.sp, s.dim, lines = 1) }; Round(Glyphs.STYLE, "Style", style); Round(Glyphs.GEAR, "Phone settings", { start(Intent(android.provider.Settings.ACTION_SETTINGS)) }); Round(Glyphs.UP, "Close", close) }
        tiles.chunked(4).forEach { r -> Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { r.forEach { t -> Knob(t, Modifier.weight(1f), { quick.page(t.id).let { close(); start(it) } }) { scope.launch { val go = withContext(Dispatchers.IO) { quick.press(t) }; if (go != null) { close(); start(go) } else repeat(3) { turn++; delay(700) } } } }; repeat(4 - r.size) { Spacer(Modifier.weight(1f)) } } }
        Slide("Volume", vol, 0..100) { vol = it; quick.volume(it) }
        if (canLight) Slide("Brightness", light, 0..100) { v -> light = v; scope.launch(Dispatchers.IO) { quick.light(v) } }
        play?.let { p -> Card { Row(Modifier.fillMaxWidth().padding(12.dp, 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f).clickable { if (p.open(desk)) close() }) { Text(p.title, lines = 1); if (p.by.isNotEmpty()) Text(p.by, size = 14.sp, color = s.dim, lines = 1) }; Round(Glyphs.PREV, "Previous", { p.back() }); Round(if (p.on) Glyphs.PAUSE else Glyphs.PLAY, if (p.on) "Pause" else "Play", { p.toggle() }, on = true); Round(Glyphs.SKIP, "Next", { p.next() }) } } }
        val list = rememberLazyListState(); remember(notes.firstOrNull()?.key) { androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { if (!list.canScrollBackward) list.requestScrollToItem(0) } } // something new comes in on top, in view
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("notes"), list, contentPadding = PaddingValues(vertical = 6.dp)) {
            if (notes.isEmpty()) item(key = "none") { val ok = remember(turn) { Alerts.allowed(desk.ctx) }; Column(Modifier.padding(16.dp, 18.dp), Arrangement.spacedBy(10.dp)) { Text(if (ok) "Nothing is waiting." else "It can't see your notifications yet.", size = 16.sp, color = s.dim); if (!ok) Pill("Allow it", { close(); start(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, main = true) } }
            items(notes, key = { it.key }) { n -> NoteCard(n, cells[n.pkg], apps?.firstOrNull { it.pkg == n.pkg }?.name ?: n.pkg.substringAfterLast('.'), { if (desk.follow(n.open, n.pkg, n.user)) { if (!n.stays) Alerts.dismiss(n.key, true); close() } }, { a, w -> if (w != null) Alerts.reply(desk.ctx, a, w) else if (a.run.go() && Build.VERSION.SDK_INT >= 31 && a.run.isActivity) close() }) }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), Arrangement.spacedBy(8.dp)) { if (notes.any { !it.stays }) Pill("Clear all", { Alerts.clear() }, Modifier.weight(1f)); Pill("Android's shade", { close(); scope.launch { delay(120) }; Hands.shade(desk.ctx, false) }, Modifier.weight(1f)) }
    }
}
/** A switch of the shade: lit when on. Holding it opens Android's page for it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun Knob(t: Quick.Tile, m: Modifier, hold: () -> Unit, press: () -> Unit) { val s = LocalSkin.current; val on = t.on == true
    Column(m.semantics(mergeDescendants = true) { role = Role.Switch; stateDescription = if (on) "On" else "Off" }.testTag("knob ${t.id}").combinedClickable(onClick = press, onLongClick = hold), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(52.dp).clip(s.button).background(if (on) s.pop else s.soft).let { if (s.lined && !on) it.border(s.stroke.dp, s.soft2, s.button) else it }, Alignment.Center) { Glyph(t.glyph, 22.dp, if (on) s.onPop else s.ink) }; Row(verticalAlignment = Alignment.CenterVertically) { Text(t.label, size = 12.5.sp, color = s.dim, lines = 1); if (!t.direct) Glyph(Glyphs.NEXT, 11.dp, s.dim) } } }

/** A button that sits on a card, so it has to stand out from it. */
@Composable private fun Chip(label: String, press: () -> Unit) { val s = LocalSkin.current; Box(Modifier.heightIn(min = 44.dp).clip(s.button).background(s.ink.copy(alpha = .13f)).clickable(onClick = press).semantics { role = Role.Button }.testTag(label).padding(horizontal = 16.dp), Alignment.Center) { Text(label, size = 15.sp, lines = 1) } }

/** One notification. Press it to open it, swipe it aside to send it away. */
@Composable fun NoteCard(n: Note, app: Item?, name: String, open: () -> Unit, act: (Note.Act, String?) -> Unit, /** Whether it opens with its answer box ready. */ ready: Boolean = false) { val s = LocalSkin.current; val p = LocalPainter.current; val scope = rememberCoroutineScope(); var off by remember(n.key) { mutableFloatStateOf(0f) }; var wide by remember { mutableFloatStateOf(1f) }; var more by remember(n.key) { mutableStateOf(false) }; var talk by remember(n.key) { mutableStateOf<Note.Act?>(if (ready) n.acts.firstOrNull { it.reply != null } else null) }; var words by remember(n.key) { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(16.dp, 4.dp).graphicsLayer { wide = size.width; translationX = off; alpha = 1 - (abs(off) / size.width).coerceIn(0f, 1f) * .7f }
        .then(if (n.stays) Modifier else Modifier.draggable(rememberDraggableState { off += it }, Orientation.Horizontal, onDragStopped = { v -> if (abs(off) > wide * .36f || (abs(v) > 1400 && v * off > 0)) { val to = if (off > 0) wide * 1.1f else -wide * 1.1f; scope.launch { animate(off, to, v) { x, _ -> off = x }; Alerts.dismiss(n.key) } } else scope.launch { animate(off, 0f, v) { x, _ -> off = x } } }))
        .clip(s.card).background(s.soft).let { if (s.lined) it.border(s.stroke.dp, s.soft2, s.card) else it }.clickable(onClick = open).semantics { contentDescription = "$name, ${n.title}"; role = Role.Button }.testTag("note ${n.title}").padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { Box(Modifier.size(38.dp).drawBehind { app?.let { a -> onPhone { p.icon(it, density, s.q, a, 0, 38.0) } } }, Alignment.Center) { if (app == null) Glyph(Glyphs.BELL, 22.dp, s.dim) }
            Column(Modifier.weight(1f)) { Text("$name, ${ago(n.at)}", size = 13.sp, color = s.dim, lines = 1); if (n.title.isNotEmpty()) Text(n.title, size = 16.sp, lines = if (more) 4 else 1); if (n.text.isNotEmpty()) Text(n.text, size = 15.sp, color = s.dim, lines = if (more) 16 else 2) }
            if (n.text.length > 90 || n.text.contains('\n')) Box(Modifier.size(36.dp).clip(s.button).background(s.soft2.copy(alpha = .4f)).clickable { more = !more }.semantics { contentDescription = if (more) "Show less" else "Show more"; role = Role.Button }.testTag("more ${n.title}"), Alignment.Center) { Glyph(if (more) Glyphs.UP else Glyphs.DOWN, 16.dp) } }
        n.progress?.let { f -> Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(5.dp).clip(s.button).background(s.soft2)) { Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(s.pop)) } }
        val t = talk; if (t != null) Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { val send = { if (words.isNotBlank()) { act(t, words.trim()); talk = null; words = "" } }; val at = remember { androidx.compose.ui.focus.FocusRequester() }; if (ready) LaunchedEffect(Unit) { delay(260); runCatching { at.requestFocus() } }; Field(words, { words = it }, t.label, Modifier.weight(1f), at, action = ImeAction.Send, onGo = send); Round(Glyphs.NEXT, "Send", send, on = true) }
        else if (n.acts.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { n.acts.forEach { a -> Chip(a.label) { if (a.reply != null) talk = a else act(a, null) } } }
    }
}
