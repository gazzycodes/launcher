package com.uruj.launcher.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uruj.launcher.core.Command
import com.uruj.launcher.core.Commands
import com.uruj.launcher.core.Search

/** One line in the list of all apps. */
class DrawerApp(val key: String, val name: String, val hidden: Boolean, val frozen: Boolean, val work: Boolean, val alerts: Boolean, val use: Double, val side: String = "")
/** A command that was understood, with the words to show and what it does. */
class Offer(val title: String, val sub: String, val run: () -> Unit)

class DrawerActions(val open: (String) -> Unit, val hold: (String) -> Unit, val close: () -> Unit, val offers: (Command, String) -> List<Offer>, val listFor: (Command) -> Pair<String, List<DrawerApp>>?, val web: (String) -> Unit, val settings: () -> Unit)

@Composable fun Drawer(apps: List<DrawerApp>?, start: String, keyboard: Boolean, icon: @Composable (String) -> State<ImageBitmap?>, a: DrawerActions) {
    val s = LocalSkin.current; var q by remember { mutableStateOf(start) }; val focus = remember { FocusRequester() }; val list = rememberLazyListState()
    LaunchedEffect(Unit) { if (keyboard) runCatching { focus.requestFocus() } }
    val cmd = remember(q) { Commands.parse(q) }; val special = remember(cmd, apps) { cmd?.let { a.listFor(it) } }; val offers = remember(cmd, q, apps) { if (cmd == null) emptyList() else a.offers(cmd, q) }
    val shown = remember(q, apps, cmd) { when { apps == null -> emptyList(); special != null -> special.second; q.isBlank() -> apps.filter { !it.hidden }; else -> Search.rank(apps, q, { it.name }, { it.use }).filter { !it.hidden || it.name.equals(q.trim(), true) } } }
    LaunchedEffect(q) { list.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding().imePadding()) {
        Head("All apps") { Round(Glyphs.GEAR, "Settings", a.settings); Round(Glyphs.DOWN, "Close", a.close) }
        Field(q, { q = it }, "App or command", Modifier.padding(horizontal = 16.dp), focus, onGo = { if (offers.isNotEmpty()) offers.first().run() else if (shown.isNotEmpty()) a.open(shown.first().key) else if (q.isNotBlank()) a.web(q) })
        Scroller(Modifier.padding(top = 8.dp, bottom = 4.dp)) { if (q.isNotEmpty()) Pill("Clear", { q = "" }, glyph = Glyphs.CLOSE); Commands.EXAMPLES.forEach { e -> Pill(e, { q = e }, on = q == e) } }
        if (apps == null) Note("Reading your apps…")
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("app list"), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            items(offers, key = { "o" + it.title }) { o -> Row(Modifier.fillMaxWidth().clickable(onClick = o.run).semantics(mergeDescendants = true) { role = Role.Button }.testTag("offer ${o.title}").padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(s.pop), Alignment.Center) { Glyph(Glyphs.NEXT, 22.dp, s.onPop) }; Column(Modifier.weight(1f)) { Text(o.title, size = 17.sp); if (o.sub.isNotEmpty()) Text(o.sub, size = 14.sp, color = s.dim) } } }
            special?.first?.takeIf { it.isNotEmpty() }?.let { n -> item(key = "note") { Note(n) } }
            items(shown, key = { it.key }) { e -> Line(e, icon, { a.open(e.key) }, { a.hold(e.key) }) }
            if (apps != null && shown.isEmpty() && offers.isEmpty() && special == null) item(key = "none") { Column { Note("No app called \"${q.trim()}\"."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("Search the web", { a.web(q) }, glyph = Glyphs.SEARCH, main = true) } } }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun Line(e: DrawerApp, icon: @Composable (String) -> State<ImageBitmap?>, open: () -> Unit, hold: () -> Unit) { val s = LocalSkin.current; val img by icon(e.key)
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = open, onLongClick = hold).semantics(mergeDescendants = true) { role = Role.Button; contentDescription = e.name + (if (e.alerts) ", new notification" else "") }.testTag("app ${e.name}").padding(horizontal = 16.dp, vertical = 7.dp).alpha(if (e.frozen || e.hidden) .55f else 1f), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(44.dp)) { img?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(e.name, Modifier.weight(1f), 17.sp, lines = 1); if (e.alerts) Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(s.pop)); val side = listOf(e.side, if (e.work) "Work" else "", if (e.frozen) "Frozen" else "", if (e.hidden) "Hidden" else "").filter { it.isNotEmpty() }.joinToString(", "); if (side.isNotEmpty()) Text(side, size = 14.sp, color = s.dim, lines = 1)
    }
}

/** What opens when an app is held: what the phone knows about it first, then what can be done. */
class MenuItem(val label: String, val end: String = "", val glyph: String? = null, val icon: ImageBitmap? = null, val run: () -> Unit)
@Composable fun HoldMenu(title: String, facts: String, items: List<MenuItem>, close: () -> Unit) { val s = LocalSkin.current
    Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = close), Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.navigationBarsPadding().padding(bottom = 8.dp).verticalScroll(rememberScrollState())) {
            Head(title) { Round(Glyphs.DOWN, "Close", close) }; if (facts.isNotEmpty()) Note(facts)
            items.forEach { i -> Row(Modifier.fillMaxWidth().clickable(onClick = i.run).semantics(mergeDescendants = true) { role = Role.Button }.testTag(i.label).heightIn(min = 52.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (i.icon != null) Image(i.icon, null, Modifier.size(26.dp)) else Box(Modifier.size(26.dp), Alignment.Center) { i.glyph?.let { Glyph(it, 20.dp) } }; Text(i.label, Modifier.weight(1f), lines = 1); if (i.end.isNotEmpty()) Text(i.end, size = 14.sp, color = s.dim, lines = 1) } }
        }
    }
}

@Composable fun FolderPanel(name: String, apps: List<DrawerApp>, icon: @Composable (String) -> State<ImageBitmap?>, rename: (String) -> Unit, open: (String) -> Unit, takeOut: (String) -> Unit, close: () -> Unit) { val s = LocalSkin.current; var edit by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = close), Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            Head(name) { Pill(if (edit) "Done" else "Change", { edit = !edit }, on = edit); Round(Glyphs.DOWN, "Close", close) }
            if (edit) { Field(name, { rename(it.take(30)) }, "Folder name", Modifier.padding(horizontal = 16.dp)); Note("Press an app to take it out of the folder.") }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) { items(apps, key = { it.key }) { e -> Line(e, icon, { if (edit) takeOut(e.key) else open(e.key) }, { takeOut(e.key) }) } }
        }
    }
}
