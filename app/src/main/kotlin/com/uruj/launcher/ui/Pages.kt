package com.uruj.launcher.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.uruj.launcher.core.HomeState
import com.uruj.launcher.core.Prefs
import com.uruj.launcher.draw.Item

/** The skin for pages that lie on the wallpaper itself. */
val LocalBare = staticCompositionLocalOf<Skin> { error("no skin") }
/** A full page over home, on the same wallpaper, with its title and way back always in the same place. A swipe to the right goes back too. */
@Composable fun FullPage(title: String, back: () -> Unit, end: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalSkin provides LocalBare.current) {
    Column(Modifier.fillMaxSize().flickAway('r', back).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding()) { Head(title, back, content = end); content() } }
@Composable private fun Group(t: String) = Text(t, Modifier.padding(16.dp, 18.dp, 16.dp, 4.dp), 15.sp, LocalSkin.current.say)

/** What the launcher may read, and what each one is for. */
class Access(val id: String, val label: String, val why: String, val on: Boolean)
class SettingsActions(val prefs: ((Prefs) -> Prefs) -> Unit, val allow: (String) -> Unit, val page: (String) -> Unit, val chooseHome: () -> Unit, val export: () -> Unit, val import: () -> Unit, val back: () -> Unit)
val GESTURES = listOf("up" to "Swipe up", "down" to "Swipe down", "left" to "Swipe left", "right" to "Swipe right", "double" to "Double tap", "hold" to "Hold an empty spot", "clock" to "Tap the clock")
val WAYS = mapOf("up" to Glyphs.UPP, "down" to Glyphs.DOWNN, "left" to Glyphs.LEFT, "right" to Glyphs.RIGHT, "double" to Glyphs.HAND, "hold" to Glyphs.HAND, "clock" to Glyphs.CLOCKG)
val ACTIONS = linkedMapOf("apps" to "All apps", "search" to "Search, with the keyboard", "notifications" to "Notifications", "quick" to "Quick settings", "board" to "Widgets page", "style" to "Style", "shuffle" to "Shuffle the look", "alarms" to "Alarms", "calendar" to "Calendar", "settings" to "Phone settings", "lock" to "Lock the phone", "none" to "Nothing")

@Composable fun SettingsPage(s: HomeState, isHome: Boolean, access: List<Access>, pack: String?, version: String, a: SettingsActions) = FullPage("Settings", a.back) { val p = s.prefs; val yes = "On"; val no = "Off"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
        if (!isHome) Card { Text("This isn't your home screen yet. Your old one opens when you press Home.", Modifier.padding(14.dp, 6.dp), 15.sp); Row(Modifier.padding(14.dp, 6.dp)) { Pill("Make it my home screen", a.chooseHome, main = true) } }
        Tiles { Tile("Gestures", "Swipes, taps and holds", Glyphs.HAND, Modifier.weight(1f)) { a.page("gestures") }; Tile("Icons and badges", listOf("No badges", "Dots", "Numbers")[p.badges.coerceIn(0, 2)] + (pack?.let { ", $it" } ?: ""), Glyphs.BELL, Modifier.weight(1f)) { a.page("icons") } }
        Tiles { Tile("Scenes", s.scenes.size.let { if (it == 0) "Homes that switch by themselves" else if (it == 1) "1 scene" else "$it scenes" }, Glyphs.LAYERS, Modifier.weight(1f)) { a.page("scenes") }; Tile("Power tools", "Freeze apps, colour the phone. Needs Shizuku, no root", Glyphs.BOLT, Modifier.weight(1f)) { a.page("power") } }
        Tiles { Tile("Over other apps", "Your own shade, edge panel, camera ring", Glyphs.SHOT, Modifier.weight(1f)) { a.page("over") }; Tile("Hidden apps", if (s.hidden.isEmpty()) "None" else "${s.hidden.size}", Glyphs.EYE, Modifier.weight(1f)) { a.page("hidden") } }
        Group("Home screen")
        Tiles { Tile("Apps and Style buttons", if (p.navButtons) yes else "Off. Swipe up for apps, hold an empty spot for Style", Glyphs.GRID, Modifier.weight(1f), p.navButtons) { a.prefs { it.copy(navButtons = !it.navButtons) } }; Tile("Status bar", if (p.showStatusBar) yes else no, Glyphs.BAR, Modifier.weight(1f), p.showStatusBar) { a.prefs { it.copy(showStatusBar = !it.showStatusBar) } } }
        Tiles { val h = p.clock24 ?: true; Tile("24-hour clock", if (h) yes else no, Glyphs.CLOCKG, Modifier.weight(1f), h) { a.prefs { it.copy(clock24 = !h) } }; Tile("Lock the arrangement", if (p.lockHome) yes else "Off. Hold an app to drag it", Glyphs.LOCK, Modifier.weight(1f), p.lockHome) { a.prefs { it.copy(lockHome = !it.lockHome) } } }
        Group("What it may read"); Card { access.forEach { x -> Go(x.label, x.why, if (x.on) "Allowed" else "Off") { a.allow(x.id) } } }; Note("All of it stays on this phone. The app can't go online at all.")
        Group("Your setup"); Tiles { Tile("Save a backup", "One file with all of it", Glyphs.SAVE, Modifier.weight(1f)) { a.export() }; Tile("Load a backup", "Undo brings back what you had", Glyphs.LOAD, Modifier.weight(1f)) { a.import() } }
        Card { Go("Switch home screen", "Android's own list, so you can go back to your old one any time") { a.chooseHome() } }
        Note("Version $version", Modifier.padding(vertical = 12.dp))
    }
}
/** What each swipe and tap does, shown around a small picture of home where the finger would go. */
@Composable fun GesturesPage(p: Prefs, a: SettingsActions, mini: ImageBitmap?, back: () -> Unit) { var open by remember { mutableStateOf<String?>(null) }; val g = open; fun does(k: String) = p.gestures[k] ?: Prefs.DEFAULT_GESTURES[k]
    if (g == null) FullPage("Gestures", back) { val s = LocalSkin.current; val spot: @Composable (String, Modifier) -> Unit = { k, m -> val on = does(k) != "none"; Column(m.heightIn(min = 76.dp).clip(s.card).background(s.soft).let { if (s.lined) it.border(1.2.dp, s.soft2, s.card) else it }.clickable { open = k }.semantics(mergeDescendants = true) { role = Role.Button }.testTag(GESTURES.first { it.first == k }.second).padding(10.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Glyph(WAYS.getValue(k), 22.dp, if (on) s.say else s.dim); Text(ACTIONS[does(k)] ?: "Nothing", size = 14.sp, lines = 2, align = TextAlign.Center, color = if (on) s.ink else s.dim) } }
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Note("Press any of these to change it. Pages follow your finger, and a swipe the other way sends them back.")
            Column(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { spot("up", Modifier.width(150.dp)); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { spot("left", Modifier.weight(1f)); Box(Modifier.size(104.dp, 220.dp).clip(s.small).background(s.soft).border(1.5.dp, s.soft2, s.small)) { mini?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }; spot("right", Modifier.weight(1f)) }; spot("down", Modifier.width(150.dp)) }
            Card { listOf("double", "hold", "clock").forEach { k -> Go(GESTURES.first { it.first == k }.second, end = ACTIONS[does(k)]) { open = k } } } } }
    else FullPage(GESTURES.first { it.first == g }.second, { open = null }) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) { ACTIONS.entries.chunked(2).forEach { r -> Tiles { r.forEach { (k, n) -> val on = does(g) == k; Tile(n, if (k == "lock") "Needs the accessibility service" else null, PICTURES.getValue(k), Modifier.weight(1f), on) { a.prefs { it.copy(gestures = it.gestures + (g to k)) }; if (k == "lock") a.allow("lock"); open = null } } } } } }
}
private val PICTURES = mapOf("apps" to Glyphs.GRID, "search" to Glyphs.SEARCH, "notifications" to Glyphs.BELL, "quick" to Glyphs.STYLE, "board" to Glyphs.LAYERS, "style" to Glyphs.EDIT, "shuffle" to Glyphs.MIX, "alarms" to Glyphs.CLOCKG, "calendar" to Glyphs.BAR, "settings" to Glyphs.GEAR, "lock" to Glyphs.LOCK, "none" to Glyphs.CLOSE)

/** How icons look and what they tell. */
@Composable fun IconsPage(p: Prefs, alerts: Boolean, pack: String?, apps: List<Item>, a: SettingsActions, back: () -> Unit) = FullPage("Icons and badges", back) { val s = LocalSkin.current; val painter = LocalPainter.current; Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
    // the person's own first apps, with a made-up number so the choice can be seen before anything is waiting
    Row(Modifier.fillMaxWidth().padding(16.dp, 16.dp), Arrangement.SpaceEvenly) { apps.take(4).forEachIndexed { i, x -> val shown = Item(x.key, x.name, x.art, x.own, badge = if (i > 1 || p.badges == 0) null else if (p.badges == 1) "" else listOf("3", "12")[i], resting = i == 3 && p.moons, members = x.members); Box(Modifier.size(62.dp).drawBehind { onPhone { painter.icon(it, density, s.q, shown, i, 62.0) } }) } }
    Note("An example with your own icons."); Group("Badges"); Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { OneOf(listOf(2 to "Numbers", 1 to "Dots", 0 to "Off"), p.badges) { v -> a.prefs { it.copy(badges = v) }; if (v > 0 && !alerts) a.allow("alerts") } }
    if (!alerts && p.badges > 0) Row(Modifier.padding(16.dp, 6.dp)) { Pill("Allow it to count notifications", { a.allow("alerts") }, main = true) } else Note("They count what waits in each app. Badges don't need to know what the notifications say.")
    Group("Apps you leave alone"); Card { Switch("Moon on resting apps", "A small moon marks apps not opened for two weeks. They work as always. It shows in looks nearer to Geek", p.moons) { v -> a.prefs { it.copy(moons = v) } } }
    Group("Pictures"); Card { Go("Icon pack", "Packs made for Nova and similar launchers", pack ?: "None") { a.page("packs") } }; Note("When an app's icon has no clean symbol in it, its real icon shows in your look's colours instead.")
} }
@Composable fun PacksPage(all: List<Pair<String, String>>?, cur: String?, pick: (String?) -> Unit, back: () -> Unit) = FullPage("Icon pack", back) { Note("Works with packs made for Nova and similar launchers. Looks still colour them, or pick Real icons in Style to see them as drawn."); LazyColumn { item { Go("None", "The apps' own icons", glyph = if (cur == null) Glyphs.CHECK else Glyphs.NEXT) { pick(null) } }; if (all == null) item { Note("Looking for icon packs…") } else if (all.isEmpty()) item { Note("No icon packs are installed.") } else items(all, key = { it.first }) { (p, n) -> Go(n, glyph = if (cur == p) Glyphs.CHECK else Glyphs.NEXT) { pick(p) } } } }
@Composable fun HiddenPage(apps: List<DrawerApp>, icon: @Composable (String) -> State<androidx.compose.ui.graphics.ImageBitmap?>, show: (String) -> Unit, back: () -> Unit) = FullPage("Hidden apps", back) { Note(if (apps.isEmpty()) "Nothing is hidden. Hold any app and press Hide." else "Press an app to show it again. Typing a hidden app's full name finds it too."); LazyColumn { items(apps, key = { it.key }) { e -> Line(e, icon, { show(e.key) }, { show(e.key) }) } } }

/** What is drawn over other apps. */
@Composable fun OverPage(p: Prefs, allowed: Boolean, alerts: Boolean, allowAlerts: () -> Unit, canLight: Boolean, allowLight: () -> Unit, hole: Boolean, allow: () -> Unit, set: ((Prefs) -> Prefs) -> Unit, back: () -> Unit) = FullPage("Over other apps", back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
    if (!allowed) { Note("Android only lets an accessibility service draw here. This one asks for no screen content, so it can't read anything."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("Turn it on", allow, main = true) } }
    Group("Notification shade"); Card { Switch("Your own shade", "Notifications and switches in your look. Pull down on home, or from the top left corner over any app. The top right corner still opens Android's", p.shade) { v -> set { it.copy(shade = v) }; if (v && !alerts) allowAlerts() else if (v && !allowed) allow() } }
    if (p.shade) { if (!alerts) Row(Modifier.padding(16.dp, 4.dp)) { Pill("Allow it to see notifications", allowAlerts, main = true) } else Note("While this is on, it shows what your notifications say. Nothing is kept, and nothing can leave the phone. With Shizuku, every switch works right there. Without it, Wi-Fi and a few others open Android's page."); if (p.shade && !canLight) Row(Modifier.padding(16.dp, 4.dp)) { Pill("Add a brightness slider", allowLight) } }
    Group("Edge panel"); Card { Switch("Edge panel", "Pull the thin line at the edge inwards, slide to an app and let go", p.edge) { v -> set { it.copy(edge = v) }; if (v && !allowed) allow() }
        if (p.edge) { Box(Modifier.padding(14.dp, 6.dp)) { OneOf(listOf(true to "Left side", false to "Right side"), p.edgeLeft) { v -> set { it.copy(edgeLeft = v) } } }; Slide("Height", p.edgeAt, 0..100) { v -> set { it.copy(edgeAt = v) } } } }; if (p.edge) Note("It shows the first six apps on your home, then screenshot, quick settings and lock.")
    Group("Camera ring"); if (!hole) Note("This phone has no round camera hole in the screen, so there is nothing to put a ring around.") else Card { Switch("Camera ring", "Shows the battery and glows when a notification arrives. Tap it for what is playing and what is next", p.ring) { v -> set { it.copy(ring = v) }; if (v && !allowed) allow() }
        if (p.ring) { Slide("Size", p.ringSize, 0..100) { v -> set { it.copy(ringSize = v) } }; Slide("Up or down", p.ringDown, 0..100, 104.dp) { v -> set { it.copy(ringDown = v) } } } }
} }
/** How to turn on something Android keeps behind its own pages, step by step. */
@Composable fun PermitPage(x: Access, restricted: Boolean, name: String, open: () -> Unit, info: () -> Unit, back: () -> Unit) = FullPage(x.label, back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { val s = LocalSkin.current
    Text(x.why + ".", Modifier.padding(16.dp, 4.dp), 17.sp); Text("Find $name in Android's list and turn it on. Then come back here.", Modifier.padding(16.dp, 8.dp), 16.sp, s.dim); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Open Android's list", open, main = true) }
    if (restricted) { Group("If Android says it's restricted"); Text("Android does this for apps that don't come from a store. It takes three taps, once:\n1. Press App info below.\n2. Tap the three dots at the top right.\n3. Tap \"Allow restricted settings\", then come back and try again.", Modifier.padding(16.dp, 4.dp), 16.sp, s.dim); Note("The three dots only show after you tried the first time."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("App info", info) } }
} }

/** A plain question over home. */
@Composable fun Ask(title: String, text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) = Sheet(onNo) { Head(title); Text(text, Modifier.padding(horizontal = 16.dp), 16.sp, LocalSkin.current.dim); Row(Modifier.fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill(no, onNo, Modifier.weight(1f)); Pill(yes, onYes, Modifier.weight(1f), main = true) } }

/** First run, step one: keep or pass on finished looks. The home behind it is the real one, with the person's own apps. */
@Composable fun DeckPanel(at: Int, of: Int, keep: () -> Unit, pass: () -> Unit, skip: () -> Unit) { val s = LocalSkin.current
    Column(Modifier.fillMaxWidth().clip(s.sheetTop).background(s.tray).navigationBarsPadding().padding(bottom = 10.dp)) { Head("Keep the looks that pull you in") { Text("${at + 1} of $of", size = 15.sp, color = s.dim) }; Note("These are your own apps. What you keep sets where you start, and you can change everything later.")
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp)) { Pill("Not me", pass, Modifier.weight(1f).height(58.dp)); Pill("Keep it", keep, Modifier.weight(1f).height(58.dp), main = true) }; Box(Modifier.fillMaxWidth(), Alignment.Center) { Pill("Skip to the dials", skip) } } }
/** First run, step two: what it may read, each with its reason, and nothing required. */
@Composable fun SetupPage(access: List<Access>, isHome: Boolean, allow: (String) -> Unit, chooseHome: () -> Unit, done: () -> Unit) = FullPage("Bring it to life", done) { val s = LocalSkin.current
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Note("Everything here is optional, and stays on this phone. The app can't go online at all. Anything you leave off shows as \"Allow\" where it would have been.")
        Spacer(Modifier.height(8.dp)); Card { access.filter { it.id != "lock" }.forEach { x -> Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(x.label); Text(x.why, size = 14.sp, color = s.dim) }; if (x.on) Glyph(Glyphs.CHECK, 26.dp, s.pop) else Pill("Allow", { allow(x.id) }, tag = "allow ${x.id}") } } } }
    Column(Modifier.navigationBarsPadding().padding(16.dp)) { if (!isHome) { Text("To use it every day, pick it as your home screen. You can switch back in Settings whenever you like.", size = 14.sp, color = s.dim); Spacer(Modifier.height(10.dp)); Pill("Make it my home screen", chooseHome, Modifier.fillMaxWidth(), main = true); Spacer(Modifier.height(8.dp)) }; Pill(if (isHome) "Done" else "Later", done, Modifier.fillMaxWidth(), main = isHome) } }
