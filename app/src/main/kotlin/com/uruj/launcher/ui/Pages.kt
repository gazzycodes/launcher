package com.uruj.launcher.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uruj.launcher.core.HomeState
import com.uruj.launcher.core.Prefs

/** A full page over home, with its title and way back always in the same place. */
@Composable fun FullPage(title: String, back: () -> Unit, end: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) { val s = LocalSkin.current
    Column(Modifier.fillMaxSize().background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding()) { Head(title, back, end); content() } }
@Composable private fun Group(t: String) = Text(t, Modifier.padding(16.dp, 18.dp, 16.dp, 4.dp), 14.sp, LocalSkin.current.pop.let { p -> if (contrastOk(p, LocalSkin.current)) p else LocalSkin.current.dim })
private fun contrastOk(c: androidx.compose.ui.graphics.Color, s: Skin): Boolean { fun l(x: androidx.compose.ui.graphics.Color) = .2126f * x.red + .7152f * x.green + .0722f * x.blue
return kotlin.math.abs(l(c) - l(s.tray)) > .34f }

/** What the launcher may read, and what each one is for. */
class Access(val id: String, val label: String, val why: String, val on: Boolean)
class SettingsActions(val prefs: ((Prefs) -> Prefs) -> Unit, val allow: (String) -> Unit, val page: (String) -> Unit, val chooseHome: () -> Unit, val export: () -> Unit, val import: () -> Unit, val back: () -> Unit)
val GESTURES = listOf("up" to "Swipe up", "down" to "Swipe down", "left" to "Swipe left", "right" to "Swipe right", "double" to "Double tap", "hold" to "Hold an empty spot", "clock" to "Tap the clock")
val ACTIONS = linkedMapOf("apps" to "All apps", "search" to "Search, with the keyboard", "notifications" to "Notifications", "quick" to "Quick settings", "board" to "Widgets page", "style" to "Style", "shuffle" to "Shuffle the look", "alarms" to "Alarms", "calendar" to "Calendar", "settings" to "Phone settings", "lock" to "Lock the phone", "none" to "Nothing")

@Composable fun SettingsPage(s: HomeState, isHome: Boolean, access: List<Access>, pack: String?, version: String, a: SettingsActions) = FullPage("Settings", a.back) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        if (!isHome) { Note("This isn't your home screen yet. Your old one opens when you press Home."); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Make it my home screen", a.chooseHome, main = true) } }
        Group("Home"); Go("Gestures", "What each swipe and tap does") { a.page("gestures") }; Go("Icon pack", end = pack ?: "None") { a.page("packs") }; Go("Hidden apps", end = s.hidden.size.takeIf { it > 0 }?.toString()) { a.page("hidden") }
        Switch("Lock the arrangement", "Apps can't be dragged by mistake", s.prefs.lockHome) { v -> a.prefs { it.copy(lockHome = v) } }
        Switch("Apps and Style buttons", "Without them, swipe up for apps and hold an empty spot for Style", s.prefs.navButtons) { v -> a.prefs { it.copy(navButtons = v) } }
        Switch("Status bar", "Android's own line of time and signal at the top", s.prefs.showStatusBar) { v -> a.prefs { it.copy(showStatusBar = v) } }
        Switch("24-hour clock", null, s.prefs.clock24 ?: true) { v -> a.prefs { it.copy(clock24 = v) } }
        Group("Going deeper"); Go("Over other apps", "A panel at the edge, and a battery ring round the front camera") { a.page("over") }; Go("Power tools", "Freeze apps, clear caches, colour the whole phone. Needs Shizuku, no root") { a.page("power") }
        Group("What it may read"); Note("All of it stays on this phone. The app can't go online at all."); access.forEach { x -> Go(x.label, x.why, if (x.on) "Allowed" else "Off") { a.allow(x.id) } }
        Group("Your setup"); Go("Save a backup", "One file with your whole setup") { a.export() }; Go("Load a backup") { a.import() }
        Group("Leaving"); Go("Switch home screen", "Goes to Android's own list, so you can go back to your old one any time") { a.chooseHome() }
        Note("Version $version", Modifier.padding(vertical = 16.dp))
    }
}
@Composable fun GesturesPage(p: Prefs, a: SettingsActions, back: () -> Unit) { var open by remember { mutableStateOf<String?>(null) }; val g = open
    if (g == null) FullPage("Gestures", back) { Column(Modifier.verticalScroll(rememberScrollState())) { GESTURES.forEach { (k, n) -> Go(n, end = ACTIONS[p.gestures[k] ?: Prefs.DEFAULT_GESTURES[k]]) { open = k } } } }
    else FullPage(GESTURES.first { it.first == g }.second, { open = null }) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { ACTIONS.forEach { (k, n) -> Go(n, if (k == "lock") "Needs the launcher's accessibility service" else null, glyph = if ((p.gestures[g] ?: Prefs.DEFAULT_GESTURES[g]) == k) Glyphs.CHECK else Glyphs.NEXT) { a.prefs { it.copy(gestures = it.gestures + (g to k)) }; if (k == "lock") a.allow("lock"); open = null } } } }
}
@Composable fun PacksPage(all: List<Pair<String, String>>?, cur: String?, pick: (String?) -> Unit, back: () -> Unit) = FullPage("Icon pack", back) { Note("Works with packs made for Nova and similar launchers. Looks still colour them, or pick Real icons in Style to see them as drawn."); LazyColumn { item { Go("None", "The apps' own icons", glyph = if (cur == null) Glyphs.CHECK else Glyphs.NEXT) { pick(null) } }; if (all == null) item { Note("Looking for icon packs…") } else if (all.isEmpty()) item { Note("No icon packs are installed.") } else items(all, key = { it.first }) { (p, n) -> Go(n, glyph = if (cur == p) Glyphs.CHECK else Glyphs.NEXT) { pick(p) } } } }
@Composable fun HiddenPage(apps: List<DrawerApp>, icon: @Composable (String) -> State<androidx.compose.ui.graphics.ImageBitmap?>, show: (String) -> Unit, back: () -> Unit) = FullPage("Hidden apps", back) { Note(if (apps.isEmpty()) "Nothing is hidden. Hold any app and press Hide." else "Press an app to show it again. Typing a hidden app's full name finds it too."); LazyColumn { items(apps, key = { it.key }) { e -> Line(e, icon, { show(e.key) }, { show(e.key) }) } } }

/** What is drawn over other apps. */
@Composable fun OverPage(p: Prefs, allowed: Boolean, hole: Boolean, allow: () -> Unit, set: ((Prefs) -> Prefs) -> Unit, back: () -> Unit) = FullPage("Over other apps", back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
    if (!allowed) { Note("Android only lets an accessibility service draw here. This one asks for no screen content, so it can't read anything."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("Turn it on", allow, main = true) } }
    Group("Edge panel"); Switch("Edge panel", "Pull the thin line at the edge inwards, slide to an app and let go", p.edge) { v -> set { it.copy(edge = v) }; if (v && !allowed) allow() }
    if (p.edge) { Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill("Left side", { set { it.copy(edgeLeft = true) } }, on = p.edgeLeft); Pill("Right side", { set { it.copy(edgeLeft = false) } }, on = !p.edgeLeft) }; Slide("Height", p.edgeAt, 0..100) { v -> set { it.copy(edgeAt = v) } }; Note("It shows the first six apps on your home, then screenshot, quick settings and lock.") }
    Group("Camera ring"); if (!hole) Note("This phone has no round camera hole in the screen, so there is nothing to put a ring around.") else { Switch("Camera ring", "Shows the battery and glows when a notification arrives. Tap it for what is playing and what is next", p.ring) { v -> set { it.copy(ring = v) }; if (v && !allowed) allow() }
        if (p.ring) { Slide("Size", p.ringSize, 0..100) { v -> set { it.copy(ringSize = v) } }; Slide("Up or down", p.ringDown, 0..100) { v -> set { it.copy(ringDown = v) } } } }
} }
/** How to turn on something Android keeps behind its own pages, step by step. */
@Composable fun PermitPage(x: Access, restricted: Boolean, name: String, open: () -> Unit, info: () -> Unit, back: () -> Unit) = FullPage(x.label, back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { val s = LocalSkin.current
    Text(x.why + ".", Modifier.padding(16.dp, 4.dp), 17.sp); Text("Find $name in Android's list and turn it on. Then come back here.", Modifier.padding(16.dp, 8.dp), 16.sp, s.dim); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Open Android's list", open, main = true) }
    if (restricted) { Group("If Android says it's restricted"); Text("Android does this for apps that don't come from a store. It takes three taps, once:\n1. Press App info below.\n2. Tap the three dots at the top right.\n3. Tap \"Allow restricted settings\", then come back and try again.", Modifier.padding(16.dp, 4.dp), 16.sp, s.dim); Note("The three dots only show after you tried the first time."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("App info", info) } }
} }

/** A plain question over home. */
@Composable fun Ask(title: String, text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) { val s = LocalSkin.current
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .4f)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = onNo), Alignment.BottomCenter) { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(s.tray).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.navigationBarsPadding().padding(bottom = 14.dp)) { Head(title); Text(text, Modifier.padding(horizontal = 16.dp), 16.sp, s.dim); Row(Modifier.fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 0.dp), Arrangement.spacedBy(8.dp)) { Pill(no, onNo, Modifier.weight(1f)); Pill(yes, onYes, Modifier.weight(1f), main = true) } } } }

/** First run, step one: keep or pass on finished looks. The home behind it is the real one, with the person's own apps. */
@Composable fun DeckPanel(at: Int, of: Int, keep: () -> Unit, pass: () -> Unit, skip: () -> Unit) { val s = LocalSkin.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(s.tray).navigationBarsPadding().padding(bottom = 10.dp)) { Head("Keep the looks that pull you in") { Text("${at + 1} of $of", size = 15.sp, color = s.dim) }; Note("These are your own apps. What you keep sets where you start, and you can change everything later.")
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp)) { Pill("Not me", pass, Modifier.weight(1f).height(58.dp)); Pill("Keep it", keep, Modifier.weight(1f).height(58.dp), main = true) }; Box(Modifier.fillMaxWidth(), Alignment.Center) { Pill("Skip to the dials", skip) } } }
/** First run, step two: what it may read, each with its reason, and nothing required. */
@Composable fun SetupPage(access: List<Access>, isHome: Boolean, allow: (String) -> Unit, chooseHome: () -> Unit, done: () -> Unit) = FullPage("Bring it to life", done) { val s = LocalSkin.current
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Note("Everything here is optional, and stays on this phone. The app can't go online at all. Anything you leave off shows as \"Allow\" where it would have been.")
        Spacer(Modifier.height(8.dp)); access.filter { it.id != "lock" }.forEach { x -> Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(x.label); Text(x.why, size = 14.sp, color = s.dim) }; if (x.on) Glyph(Glyphs.CHECK, 26.dp, s.pop) else Pill("Allow", { allow(x.id) }, tag = "allow ${x.id}") } } }
    Column(Modifier.navigationBarsPadding().padding(16.dp)) { if (!isHome) { Text("To use it every day, pick it as your home screen. You can switch back in Settings whenever you like.", size = 14.sp, color = s.dim); Spacer(Modifier.height(10.dp)); Pill("Make it my home screen", chooseHome, Modifier.fillMaxWidth(), main = true); Spacer(Modifier.height(8.dp)) }; Pill(if (isHome) "Done" else "Later", done, Modifier.fillMaxWidth(), main = isHome) } }
