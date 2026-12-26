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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.uruj.launcher.core.HomeState
import com.uruj.launcher.core.Engine
import com.uruj.launcher.core.Finds
import com.uruj.launcher.core.Grid
import com.uruj.launcher.core.Prefs
import com.uruj.launcher.core.Pro
import com.uruj.launcher.draw.Item

/** The skin for pages that lie on the wallpaper itself. */
val LocalBare = staticCompositionLocalOf<Skin> { error("no skin") }
/** A full page over home, on the same wallpaper, with its title and way back always in the same place. A swipe to the right goes back too. */
@Composable fun FullPage(title: String, back: () -> Unit, end: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalSkin provides LocalBare.current) {
    Column(Modifier.fillMaxSize().flickAway('r', back).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.fadeUnderButtons().statusBarsPadding()) { Head(title, back, content = end); content() } }
/** Where Android shows three buttons at the bottom, what scrolls beneath them fades away, so the buttons stay readable. The thin line for gestures needs no such thing. */
@Composable private fun Modifier.fadeUnderButtons(): Modifier { val d = androidx.compose.ui.platform.LocalDensity.current; val h = WindowInsets.navigationBars.getBottom(d); if (h < with(d) { 40.dp.toPx() }) return this
    return graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent { drawContent(); val t = size.height - h * 1.25f; drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to androidx.compose.ui.graphics.Color.Black, .55f to androidx.compose.ui.graphics.Color(0x22000000), 1f to androidx.compose.ui.graphics.Color.Transparent, startY = t, endY = size.height), androidx.compose.ui.geometry.Offset(0f, t), androidx.compose.ui.geometry.Size(size.width, size.height - t), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) } }
@Composable private fun Group(t: String) = Text(t, Modifier.padding(16.dp, 18.dp, 16.dp, 4.dp), 15.sp, LocalSkin.current.say)

/** What the launcher may read, and what each one is for. */
class Access(val id: String, val label: String, val why: String, val on: Boolean, val more: String = "")
class SettingsActions(val prefs: ((Prefs) -> Prefs) -> Unit, val allow: (String) -> Unit, val page: (String) -> Unit, val chooseHome: () -> Unit, val export: () -> Unit, val import: () -> Unit, /** Turns one of the switches of [Finds] over. */ val flip: (String) -> Unit = {}, val back: () -> Unit)
val GESTURES = listOf("up" to "Swipe up", "down" to "Swipe down", "left" to "Swipe left", "right" to "Swipe right", "double" to "Double tap", "hold" to "Hold an empty spot", "clock" to "Tap the clock")
val WAYS = mapOf("up" to Glyphs.UPP, "down" to Glyphs.DOWNN, "left" to Glyphs.LEFT, "right" to Glyphs.RIGHT, "double" to Glyphs.HAND, "hold" to Glyphs.HAND, "clock" to Glyphs.CLOCKG)
val ACTIONS = linkedMapOf("apps" to "All apps", "search" to "Search, with the keyboard", "notifications" to "Notifications", "quick" to "Quick settings", "board" to "Widgets page", "style" to "Style", "arrange" to "Move and resize", "loose" to "Let the pieces go, or tidy up", "rewind" to "Turn back the day", "shuffle" to "Shuffle the look", "alarms" to "Alarms", "calendar" to "Calendar", "settings" to "Phone settings", "lock" to "Lock the phone", "none" to "Nothing")

@Composable fun SettingsPage(s: HomeState, isHome: Boolean, access: List<Access>, deaf: Boolean, pack: String?, version: String, usage: Boolean, a: SettingsActions) = FullPage("Settings", a.back, { Round(Glyphs.STYLE, "Style", { a.page("style") }) }) { val p = s.prefs; val yes = "On"; val no = "Off"
    var q by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }; val keys = androidx.compose.ui.platform.LocalFocusManager.current; androidx.activity.compose.BackHandler(q.isNotEmpty()) { q = ""; keys.clearFocus() }
    Field(q, { q = it }, "Find a setting", Modifier.padding(16.dp, 0.dp, 16.dp, 6.dp), action = androidx.compose.ui.text.input.ImeAction.Done, onGo = { keys.clearFocus() }); if (q.isNotBlank()) Found(q, { flipped(s, it) }, a) else
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
        if (!isHome) Card { Text("This isn't your home screen yet. Your old one opens when you press Home.", Modifier.padding(14.dp, 6.dp), 15.sp); Row(Modifier.padding(14.dp, 6.dp)) { Pill("Make it my home screen", a.chooseHome, main = true) } }
        Tiles { Tile("Explore", "Everything it can do, in small moving pictures", Glyphs.SEARCH, Modifier.weight(1f), true) { a.page("explore") }; Tile("Finished sets", "Home, ring, panel and pages together", Glyphs.HEART, Modifier.weight(1f)) { a.page("gallery") } }
        Tiles { Tile("Layout", if (Grid.on(s.look)) Grid.size(s.look).let { "Tidy grid, ${it.first} × ${it.second}" } else Engine.LAYOUTS[Engine.derive(s.look).layout].name + ". Or a tidy grid", Glyphs.GRID, Modifier.weight(1f)) { a.page("layout") }; Tile("Lock home", if (p.lockHome) "On. Nothing on it moves" else "Off. Hold an app to drag it", Glyphs.LOCK, Modifier.weight(1f), p.lockHome) { a.flip("lock") } }
        Tiles { Tile("Gestures", "Swipes, taps and holds", Glyphs.HAND, Modifier.weight(1f)) { a.page("gestures") }; Tile("Icons and badges", (if (p.badges == 0) "No badges" else if (access.any { it.id == "alerts" && !it.on }) "Badges need notification access" else if (deaf) "Badges are missing. Press to see why" else listOf("", "Dots", "Numbers")[p.badges.coerceIn(0, 2)]) + (pack?.let { ", $it" } ?: ""), Glyphs.BELL, Modifier.weight(1f)) { a.page("icons") } }
        Tiles { Tile("Scenes", s.scenes.size.let { if (it == 0) "Homes that switch by themselves" else if (it == 1) "1 scene" else "$it scenes" }, Glyphs.LAYERS, Modifier.weight(1f)) { a.page("scenes") }; Tile("Power tools", "Freeze apps, colour the phone. Needs Shizuku, no root", Glyphs.BOLT, Modifier.weight(1f)) { a.page("power") } }
        Tiles { Tile("Over other apps", "Camera ring, edge lights, edge panel, shade", Glyphs.SHOT, Modifier.weight(1f)) { a.page("over") }; Tile("Hidden apps", if (s.hidden.isEmpty()) "None" else "${s.hidden.size}", Glyphs.EYE, Modifier.weight(1f)) { a.page("hidden") } }
        Tiles { Tile("Guide", "Six cards for the first day", Glyphs.INFO, Modifier.weight(1f)) { a.page("guide") }; Tile("Turn back the day", if (p.rewind && access.any { it.id == "alerts" && !it.on }) "Needs notification access" else if (p.rewind) "On. Hold the clock" else "What waited earlier today", Glyphs.UNDO, Modifier.weight(1f), p.rewind) { a.page("rewind") } }
        if (Pro.sold) Tiles { Tile("Unplain Pro", if (Pro.has()) "It's yours" else "What it adds, for one payment", Glyphs.HEART, Modifier.weight(1f), Pro.has()) { a.page("pro") } }
        Group("Home screen")
        Tiles { Tile("Apps and Style buttons", if (p.navButtons) yes else "Off. Swipe up for apps, hold an empty spot for Style", Glyphs.GRID, Modifier.weight(1f), p.navButtons) { a.prefs { it.copy(navButtons = !it.navButtons) } }; Tile("Status bar", if (p.showStatusBar) yes else no, Glyphs.BAR, Modifier.weight(1f), p.showStatusBar) { a.prefs { it.copy(showStatusBar = !it.showStatusBar) } } }
        Tiles { Tile("Apps for this hour", if (p.soon && !usage) "Needs usage access. Press to allow it" else if (p.soon) "On, above the search bar" else no, Glyphs.CLOCKG, Modifier.weight(1f), p.soon && usage) { a.flip("soon") }; Tile("Apps on home", "Drag, group, add or take out", Glyphs.GRID, Modifier.weight(1f)) { a.page("home") } }
        Tiles { val h = p.clock24 ?: true; Tile("24-hour clock", if (h) yes else no, Glyphs.CLOCKG, Modifier.weight(1f), h) { a.prefs { it.copy(clock24 = !h) } }; val sec = flipped(s, "seconds"); Tile("Seconds in the clock", if (sec) "On, in every look" else no, Glyphs.CLOCKG, Modifier.weight(1f), sec) { a.flip("seconds") } }
        Group("What it may read"); Card { access.forEach { x -> Go(x.label, x.why, if (x.on && x.id == "alerts" && deaf) "Allowed, but silent" else if (x.on) "Allowed" else "Off") { if (x.id == "lock") a.page("extras") else if (x.on && x.id == "over") a.page("over") else if (x.on && x.id == "alerts") a.page("icons") else a.allow(x.id) } } }; Note("All of it stays on this phone. The app can't go online at all.")
        Group("Your setup"); Tiles { Tile("Save a backup", "One file with all of it", Glyphs.SAVE, Modifier.weight(1f)) { a.export() }; Tile("Load a backup", "Undo brings back what you had", Glyphs.LOAD, Modifier.weight(1f)) { a.import() } }
        Card { Go("Switch home screen", "Android's own list, so you can go back to your old one any time") { a.chooseHome() } }
        Card { Go("Privacy", "What it reads, what it saves, and that nothing leaves the phone") { a.page("privacy") }; Go("Licences", "Open source, under the GNU GPL, version 3") { a.page("licences") } }
        Note("Version $version", Modifier.padding(vertical = 12.dp))
    }
}
/** How one of the switches of [Finds] stands. */
private fun flipped(s: HomeState, id: String) = s.prefs.let { p -> when (id) { "lock" -> p.lockHome; "seconds" -> s.look.pins["seconds"] == 1; "clock24" -> p.clock24 ?: true; "status" -> p.showStatusBar; "buttons" -> p.navButtons; "soon" -> p.soon; else -> p.haptics } }
/** What the search on top of Settings came up with. Switches work right there. */
@Composable private fun Found(q: String, on: (String) -> Boolean, a: SettingsActions) { val all = remember(q) { Finds.search(q) }; val keys = androidx.compose.ui.platform.LocalFocusManager.current
    LazyColumn(Modifier.fillMaxSize().imePadding().testTag("found"), contentPadding = PaddingValues(bottom = 60.dp)) { if (all.isEmpty()) item { Note("No setting is called \"${q.trim()}\".") }; items(all, key = { it.title }) { f -> Card { if (f.flip) Switch(f.title, f.sub, on(f.page)) { a.flip(f.page) } else Go(f.title, f.sub) { keys.clearFocus(); a.page(f.page) } } } } }
/** What each swipe and tap does, shown around a small picture of home where the finger would go. */
@Composable fun GesturesPage(p: Prefs, canLock: Boolean, a: SettingsActions, mini: ImageBitmap?, back: () -> Unit) { var open by remember { mutableStateOf<String?>(null) }; val g = open; fun does(k: String) = p.gestures[k] ?: Prefs.DEFAULT_GESTURES[k]
    if (g == null) FullPage("Gestures", back) { val s = LocalSkin.current; val spot: @Composable (String, Modifier) -> Unit = { k, m -> val on = does(k) != "none"; Column(m.heightIn(min = 76.dp).clip(s.card).background(s.soft).let { if (s.lined) it.border(s.stroke.dp, s.soft2, s.card) else it }.clickable { open = k }.semantics(mergeDescendants = true) { role = Role.Button }.testTag(GESTURES.first { it.first == k }.second).padding(10.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Glyph(WAYS.getValue(k), 22.dp, if (on) s.say else s.dim); Text(ACTIONS[does(k)] ?: "Nothing", size = 14.sp, lines = 2, align = TextAlign.Center, color = if (on) s.ink else s.dim) } }
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Note("Press any of these to change it. Pages follow your finger, and a swipe the other way sends them back.")
            Column(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { spot("up", Modifier.width(150.dp)); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { spot("left", Modifier.weight(1f)); Box(Modifier.size(104.dp, 220.dp).clip(s.small).background(s.soft).border(1.5.dp, s.soft2, s.small)) { mini?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }; spot("right", Modifier.weight(1f)) }; spot("down", Modifier.width(150.dp)) }
            Card { listOf("double", "hold", "clock").forEach { k -> Go(GESTURES.first { it.first == k }.second, end = ACTIONS[does(k)]) { open = k } } } } }
    else FullPage(GESTURES.first { it.first == g }.second, { open = null }) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) { ACTIONS.entries.chunked(2).forEach { r -> Tiles { r.forEach { (k, n) -> val on = does(g) == k; Tile(n, if (k == "lock" && !canLock) "Needs one permission" else null, PICTURES.getValue(k), Modifier.weight(1f), on) { a.prefs { it.copy(gestures = it.gestures + (g to k)) }; if (k == "lock" && !canLock) a.allow("lock"); open = null } } } } } }
}
private val PICTURES = mapOf("apps" to Glyphs.GRID, "search" to Glyphs.SEARCH, "notifications" to Glyphs.BELL, "quick" to Glyphs.STYLE, "board" to Glyphs.LAYERS, "style" to Glyphs.EDIT, "arrange" to Glyphs.LAYERS, "loose" to Glyphs.MIX, "rewind" to Glyphs.UNDO, "shuffle" to Glyphs.MIX, "alarms" to Glyphs.CLOCKG, "calendar" to Glyphs.BAR, "settings" to Glyphs.GEAR, "lock" to Glyphs.LOCK, "none" to Glyphs.CLOSE)

/** How icons look and what they tell. [deaf] is true when Android was allowed to tell about notifications and yet doesn't. */
@Composable fun IconsPage(p: Prefs, alerts: Boolean, deaf: Boolean, pack: String?, apps: List<Item>, usage: Boolean, a: SettingsActions, back: () -> Unit) = FullPage("Icons and badges", back) { val s = LocalSkin.current; Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
    // the person's own first apps, each with a made-up mark, so every choice can be seen before there is anything to show
    val own = apps.filter { it.art != null || it.members.isNotEmpty() }; fun like(i: Int, badge: String? = null, level: Float? = null, grew: Boolean = false, rest: Boolean = false) = own.getOrNull(i % own.size.coerceAtLeast(1)).let { x -> Item(x?.key ?: "", x?.name ?: "A", x?.art, x?.own?.copy(size = null), badge = badge, level = level, grew = grew, resting = rest, members = x?.members ?: emptyList(), fused = x?.fused == true) }
    Group("What waits in each app"); Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.SpaceEvenly) { for (i in 0..3) Mark(like(i, if (i == 2 || p.badges == 0) null else if (p.badges == 1) "" else listOf("3", "12", "", "1")[i]), i) }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { OneOf(listOf(2 to "Numbers", 1 to "Dots", 0 to "Off"), p.badges) { v -> a.prefs { it.copy(badges = v) }; if (v > 0 && !alerts) a.allow("alerts") } }
    if (!alerts && (p.badges > 0 || p.peek || p.grow)) { Note("Android hasn't allowed Unplain to see notifications yet, so nothing can be counted."); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Allow it to count notifications", { a.allow("alerts") }, main = true) } } else if (deaf) Deaf(a) else Note(if (p.badges == 0) "Badges are off." else "The only coloured mark on an icon. It counts the notifications that are still in the shade. One that was swiped away no longer counts, even if the message is unread: Android doesn't tell a home screen about that.")
    if (alerts) Card { Go("What it counts right now", "Every app in the shade, its number, and what isn't counted and why") { a.page("counts") } }
    Group("Facts about the app itself"); Note("These never wear the colour of a badge, so they can't be taken for something that waits.")
    Card { Fact(like(0, level = .7f), 0, "Used today", "The bar fills up the more you used an app today, next to the one you used most. Looks with tiles, lists or a honeycomb leave it out", p.levels) { v -> a.prefs { it.copy(levels = v) }; if (v && !usage) a.allow("usage") }
        Fact(like(1, rest = true), 1, "Resting", "A small moon marks apps not opened for two weeks. They work as always. It shows in looks nearer to Geek", p.moons) { v -> a.prefs { it.copy(moons = v) }; if (v && !usage) a.allow("usage") }
        Fact(like(2, grew = true), 2, "Takes more storage", "An arrow marks apps that grew by more than 50 MB in the last days. Hold one to see by how much", p.growth) { v -> a.prefs { it.copy(growth = v) }; if (v && !usage) a.allow("usage") } }
    if ((p.levels || p.moons || p.growth) && !usage) Row(Modifier.padding(16.dp, 6.dp)) { Pill("Allow usage access", { a.allow("usage") }, main = true) }
    Group("Peek"); Card { Switch("Peek when you hold an app", "Shows what its notifications say, and lets you answer, without opening it. The words stay in memory only", p.peek) { v -> a.prefs { it.copy(peek = v) }; if (v && !alerts) a.allow("alerts") } }
    Group("Loose"); Card { Switch("Shake to let everything go", "The pieces of home fall, slide the way you tilt the phone and can be thrown. One tap tidies up. It notices the phone's movement only while they move and for 15 seconds after you come home or touch it. It rests in battery saver and while home is locked", p.loose) { v -> a.prefs { it.copy(loose = v) } } }
    Group("Large apps"); Card { Switch("News on large apps", "Pull an app wide or tall on home and it shows its latest message, song or event, with its buttons. The words stay in memory only", p.grow) { v -> a.prefs { it.copy(grow = v, met = it.met + "grow") }; if (v && !alerts) a.allow("alerts") } }
    Group("Pictures"); Card { Go("Icon pack", "Packs made for Nova and similar launchers", pack ?: "None") { a.page("packs") } }; Note("When an app's icon has no clean symbol in it, its real icon shows in your look's colours instead.")
} }
/** One of the person's own icons with a mark, drawn just as on home. */
@Composable private fun Mark(i: Item, n: Int) { val s = LocalSkin.current; val painter = LocalPainter.current; val slot = remember { com.uruj.launcher.core.Slot(0.0, 0.0, 56.0, 64.0, com.uruj.launcher.core.Box(2.0, 2.0, 52.0, 52.0), com.uruj.launcher.core.Box(14.5, 14.5, 27.0, 27.0), null) }; Box(Modifier.size(56.dp, 64.dp).drawBehind { onPhone { painter.cell(it, density, s.q, i, n, slot, all = true) } }) }
@Composable private fun Fact(i: Item, n: Int, label: String, sub: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) { Mark(i, n); Box(Modifier.weight(1f)) { Switch(label, sub, on, set) } }
/** Notification access is on, and Android is silent all the same. */
@Composable private fun Deaf(a: SettingsActions) = Card { Text("Android has stopped telling Unplain about notifications, so the numbers are missing. Switching its access off and on again mends that.", Modifier.padding(16.dp, 6.dp), 16.sp); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Open notification access", { a.allow("alerts again") }, main = true) } }

/** One app that has something in the shade: how much of it counts, and what else is there. [whose] is null for something that has no icon anywhere. */
class Counted(val key: String, val name: String, val n: Int, val rest: Map<com.uruj.launcher.core.Waits.Why, Int>, val whose: String?, val out: Boolean)
private fun also(m: Map<com.uruj.launcher.core.Waits.Why, Int>): String = m.entries.sortedBy { it.key }.joinToString(". ") { (w, n) -> (if (n == 1) "1 " else "$n ") + when (w) { com.uruj.launcher.core.Waits.Why.RUNS -> if (n == 1) "only says that something is running" else "only say that something is running"; com.uruj.launcher.core.Waits.Why.PLAYS -> "for the player"; com.uruj.launcher.core.Waits.Why.LEAST -> "kept folded away by Android"; com.uruj.launcher.core.Waits.Why.HELD -> "hidden by Android, for example by Do not disturb"; else -> "" } }
/** What the numbers on the icons are made of, at this moment. */
@Composable fun CountsPage(alerts: Boolean, deaf: Boolean, rows: List<Counted>, kind: Int, icon: @Composable (String) -> State<ImageBitmap?>, a: SettingsActions, back: () -> Unit) = FullPage("What it counts right now", back) { val s = LocalSkin.current
    LazyColumn(Modifier.testTag("counts"), contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
        item { if (!alerts) { Note("Android hasn't allowed Unplain to see notifications, so nothing can be counted."); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Allow it to count notifications", { a.allow("alerts") }, main = true) } } else if (deaf) Deaf(a) else Note(if (rows.isEmpty()) "Nothing is in the shade right now. As soon as an app posts something, it shows here." else "This changes as notifications come and go. Unplain only sees what is in the shade: once a notification is gone, Android doesn't tell it whether the message is still unread.") }
        if (alerts && kind == 0) item { Note("Badges are off, so no icon shows these numbers.") }
        items(rows, key = { it.name + it.whose + it.key }) { r -> val img by icon(r.key); val say = when { r.whose == null && r.n > 0 -> "It has no icon in your apps, so no badge can show this"; r.out -> "You left it out, so its icon shows nothing"; else -> "" }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(s.card).background(s.soft).testTag("counts ${r.name}").padding(12.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(42.dp)) { img?.let { Image(it, null, Modifier.fillMaxSize()) } }
                Column(Modifier.weight(1f)) { Text(r.name, size = 17.sp, lines = 1); listOf(if (r.n == 0) "Nothing waits" else if (r.n == 1) "1 waits" else "${r.n} wait", say, also(r.rest)).filter { it.isNotEmpty() }.let { Text(it.joinToString(". "), size = 14.sp, color = s.dim) } }
                if (r.whose != null && (r.n > 0 || r.out)) Pill(if (r.out) "Count it" else "Leave out", { a.prefs { it.copy(badgeOut = if (r.out) it.badgeOut - r.whose else it.badgeOut + r.whose) } }) } }
    } }
@Composable fun PacksPage(all: List<Pair<String, String>>?, cur: String?, pick: (String?) -> Unit, back: () -> Unit) = FullPage("Icon pack", back) { Note("Works with packs made for Nova and similar launchers. Looks still colour them, or pick Real icons in Style to see them as drawn."); LazyColumn { item { Go("None", "The apps' own icons", glyph = if (cur == null) Glyphs.CHECK else Glyphs.NEXT) { pick(null) } }; if (all == null) item { Note("Looking for icon packs…") } else if (all.isEmpty()) item { Note("No icon packs are installed.") } else items(all, key = { it.first }) { (p, n) -> Go(n, glyph = if (cur == p) Glyphs.CHECK else Glyphs.NEXT) { pick(p) } } } }
@Composable fun HiddenPage(apps: List<DrawerApp>, icon: @Composable (String) -> State<androidx.compose.ui.graphics.ImageBitmap?>, show: (String) -> Unit, back: () -> Unit) = FullPage("Hidden apps", back) { Note(if (apps.isEmpty()) "Nothing is hidden. Hold any app and press Hide." else "Press an app to show it again. Typing a hidden app's full name finds it too."); LazyColumn { items(apps, key = { it.key }) { e -> Line(e, icon, { show(e.key) }, { show(e.key) }) } } }

/** What is drawn over other apps. */
/** What OverPage needs to know and can do. */
class OverActions(val allow: (String) -> Unit, val page: (String) -> Unit, val light: () -> Unit, val extrasOff: () -> Unit, val set: ((Prefs) -> Prefs) -> Unit)
@Composable fun OverPage(p: Prefs, can: Boolean, alerts: Boolean, extras: Boolean, canLight: Boolean, hole: Boolean, a: OverActions, back: () -> Unit) = FullPage("Over other apps", back) { val s = LocalSkin.current; Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) { val set = a.set
    if (extras) Card { Text("The accessibility extras are on. Google Pay and some other payment apps may refuse to pay until they are off.", Modifier.padding(16.dp, 6.dp), 16.sp); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Turn the extras off", a.extrasOff, main = true) } }
    if (!can) Card { Text("Allow it to display over other apps, and the ring, the edge lights, the edge panel and your own shade can show everywhere.", Modifier.padding(16.dp, 6.dp), 16.sp); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Allow it", { a.allow("over") }, main = !extras) } }
    val ok = can || extras
    Group("Camera ring"); if (!hole) Note("This phone has no round camera hole in the screen, so there is nothing to put a ring around.") else Card { Switch("Camera ring", "A ring round the front camera. It lights up for notifications, moves during calls, and opens a card with what is playing, what waits and what is next", p.ring) { v -> set { it.copy(ring = v) }; if (v && !ok) a.allow("over") }; if (p.ring) Go("Change the ring", "Style, colour, size, movement and what it shows") { a.page("ring") } }
    Group("Edge lights"); Card { Switch("Edge lights", "Light along the edges of the screen in your look's colours, for notifications, calls and charging", p.lights) { v -> set { it.copy(lights = v) }; if (v && !ok) a.allow("over") }; if (p.lights) Go("Change the lights", "Style, colour, width, movement and what they show") { a.page("lights") } }
    if (p.lights && p.lightNotes && !alerts) Row(Modifier.padding(16.dp, 4.dp)) { Pill("Let it notice notifications", { a.allow("alerts") }, main = true) }
    Group("Edge panel"); Card { Switch("Edge panel", "Pull the thin line at the edge inwards and tap what you want", p.edge) { v -> set { it.copy(edge = v) }; if (v && !ok) a.allow("over") }; if (p.edge) Go("Apps, tools and place", "Choose what is in it, and in which order") { a.page("edge") } }
    Group("Notification shade"); Card { Switch("Your own shade", "Notifications and switches in your look. Pull down on home" + (if (extras) ", or from the top left corner over any app. The top right corner still opens Android's" else ", or pull down from right under the camera in any app"), p.shade) { v -> set { it.copy(shade = v) }; if (v && !alerts) a.allow("alerts") else if (v && !ok) a.allow("over") }
        if (p.shade) Go("How it looks", "Background, colours, blur, shape and size") { a.page("wear shade") }
        if (p.shade && !canLight) Go("Add a brightness slider", "Android asks for one more permission") { a.light() } }
    if (p.shade) { if (!alerts) Row(Modifier.padding(16.dp, 4.dp)) { Pill("Allow it to see notifications", { a.allow("alerts") }, main = true) } else Note("While this is on, it shows what your notifications say. Nothing is kept, and nothing can leave the phone. With Shizuku, every switch works right there. Without it, Wi-Fi and a few others open Android's page.") }
    if (!extras && (p.ring || p.shade)) { Group("Under the camera"); Card { Switch("A spot for taps", "Android keeps taps on the status bar to itself. So a small unseen spot right under the camera opens the card, pulls your shade and, when held, opens the ring's page. Turn it off if it gets in the way", p.spot) { v -> set { it.copy(spot = v) } } } }
    Group("Extras"); Card { Go("Accessibility extras", "Lock with a double tap, screenshots from the edge panel, and taps right on the ring. Everything else works without it", if (extras) "On" else "Off") { a.page("extras") } }
} }
/** The accessibility service, with what it costs said first. */
@Composable fun ExtrasPage(on: Boolean, lockable: Boolean, turnOn: () -> Unit, turnOff: () -> Unit, back: () -> Unit) = FullPage("Accessibility extras", back) { val s = LocalSkin.current; Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
    Text("These need Android's accessibility service:", Modifier.padding(16.dp, 4.dp), 17.sp); Card { listOf("Lock the phone with a double tap" + (if (lockable) ". With Shizuku running, this works without it" else ""), "Take a screenshot, split the screen or open recent apps from the edge panel", "Tap right on the ring, and pull your own shade from the corner of the status bar").forEach { t -> Row(Modifier.padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) { Glyph(Glyphs.CHECK, 20.dp, s.say); Text(t, Modifier.weight(1f), 16.sp) } } }
    Text("Google Pay and some other payment apps may refuse to pay while it is on. That is their own safety rule for every app they don't know. You can turn it off here in one press before you pay, but Android only lets you turn it on again in its own list.", Modifier.padding(16.dp, 8.dp), 16.sp, s.dim); Note("It asks for no screen content, so it can't read anything you do.")
    Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { if (on) Pill("Turn it off", turnOff, main = true) else { Pill("Turn it on", turnOn); Pill("Leave it off", back, main = true) } } } }
@Composable fun PermitPage(x: Access, on: Boolean, restricted: Boolean, name: String, open: () -> Unit, info: () -> Unit, back: () -> Unit) = FullPage(x.label, back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { val s = LocalSkin.current; val dialog = x.id in setOf("calendar", "steps", "place")
    Text(x.why + ".", Modifier.padding(16.dp, 4.dp), 17.sp); if (x.more.isNotEmpty()) Text(x.more, Modifier.padding(16.dp, 8.dp), 16.sp, s.dim)
    if (!dialog) Text(if (on) "This is on. To turn it off, find $name in Android's list." else "If you agree, Android's list opens. Find $name there, turn it on, and come back here.", Modifier.padding(16.dp, 8.dp), 16.sp, s.dim); Agree(on, open, back); Hardly(restricted && !on && !dialog, info)
} }
/** Two answers, always both there. Leaving in any other way is a no. */
@Composable private fun Agree(on: Boolean, yes: () -> Unit, no: () -> Unit) = Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) { if (on) Pill("Open Android's list", yes, main = true) else { Pill("Not now", no, Modifier.weight(1f)); Pill("Agree", yes, Modifier.weight(1f), main = true) } }
@Composable private fun Hardly(show: Boolean, info: () -> Unit) { val s = LocalSkin.current; if (show) { Group("If Android says it's restricted"); Text("Android does this for apps that don't come from a store. It takes three taps, once:\n1. Press App info below.\n2. Tap the three dots at the top right.\n3. Tap \"Allow restricted settings\", then come back and try again.", Modifier.padding(16.dp, 4.dp), 16.sp, s.dim); Note("The three dots only show after you tried the first time."); Row(Modifier.padding(16.dp, 8.dp)) { Pill("App info", info) } } }

/** What the accessibility service is for and what it can see, on a page of its own, before Android's list can open. */
@Composable fun ConsentPage(restricted: Boolean, name: String, agree: () -> Unit, info: () -> Unit, back: () -> Unit) = FullPage("Use the accessibility service?", back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) { val s = LocalSkin.current
    Text("Unplain uses Android's AccessibilityService API only to do these things, at the moment you ask for them:", Modifier.padding(16.dp, 4.dp), 17.sp)
    Card { listOf("Lock the phone when you tap twice or press Lock", "Take a screenshot, split the screen, or open recent apps, quick settings or the power menu from the edge panel", "Take your touches on the camera ring and the top left corner of the screen, to open its card and shade").forEach { t -> Row(Modifier.padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) { Glyph(Glyphs.CHECK, 20.dp, s.say); Text(t, Modifier.weight(1f), 16.sp) } } }
    Text("It collects nothing and shares nothing. It asks Android for no screen content, so it can't read what is on your screen, what you type or what you do in other apps.", Modifier.padding(16.dp, 8.dp), 16.sp)
    Text("Google Pay and some other payment apps may refuse to pay while it is on. You can turn it off here in one press. Everything else in Unplain works without it.", Modifier.padding(16.dp, 4.dp), 16.sp, s.dim)
    Text("If you agree, Android's accessibility list opens. Find \"$name\" there and turn it on.", Modifier.padding(16.dp, 8.dp), 16.sp, s.dim); Agree(false, agree, back); Hardly(restricted, info)
} }

/** What Pro is, once, and nothing that pushes: what it opens, what stays free, and a way back. */
@Composable fun ProPage(part: Pro.Part?, yours: Boolean, price: String?, buy: () -> Unit, again: () -> Unit, back: () -> Unit) = FullPage("Unplain Pro", back) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) { val s = LocalSkin.current
    Text(if (yours) "Pro is yours. Thank you." else if (part == null) "This is what Pro adds." else "${part.words}: that's part of Pro.", Modifier.padding(16.dp, 4.dp), 17.sp); Card { Pro.Part.entries.forEach { t -> Row(Modifier.padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) { Glyph(Glyphs.CHECK, 20.dp, if (t == part || yours) s.say else s.dim); Text(t.words, Modifier.weight(1f), 16.sp) } } }
    Text("One payment, once. No subscription and no ads. Every layout, the dials, shuffle, the ring, the edge lights and other people's setups stay free, whatever is in them.", Modifier.padding(16.dp, 8.dp), 16.sp, s.dim)
    if (!yours) Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) { Pill("Not now", back, Modifier.weight(1f)); Pill(if (price != null) "Get Pro, $price" else "Get Pro", buy, Modifier.weight(1f), main = true, tag = "Get Pro") }; if (!yours) Row(Modifier.padding(16.dp, 2.dp)) { Pill("I bought it before", again) } } }

/** The privacy policy or the licences, as they also stand in the repository. */
@Composable fun TextPage(title: String, text: String, back: () -> Unit) = FullPage(title, back) { val s = LocalSkin.current; Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp).testTag(title.lowercase())) { text.lines().filter { it.isNotBlank() }.forEach { l -> when { l.startsWith("# ") -> Text(l.drop(2), Modifier.padding(16.dp, 4.dp), 20.sp, face = s.display); l.startsWith("## ") -> Group(l.drop(3)); l.startsWith("- ") -> Row(Modifier.padding(16.dp, 5.dp), Arrangement.spacedBy(10.dp)) { Text("•", size = 16.sp, color = s.say); Text(l.drop(2), Modifier.weight(1f), 16.sp) }; else -> Text(l, Modifier.padding(16.dp, 5.dp), 16.sp) } } } }

/** A plain question over home. */
@Composable fun Ask(title: String, text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit, close: () -> Unit = onNo) = Sheet(close) { Head(title); Text(text, Modifier.padding(horizontal = 16.dp), 16.sp, LocalSkin.current.dim); Row(Modifier.fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 4.dp), Arrangement.spacedBy(8.dp)) { Pill(no, onNo, Modifier.weight(1f)); Pill(yes, onYes, Modifier.weight(1f), main = true) } }

/** First run, step one: keep or pass on finished looks. The home behind it is the real one, with the person's own apps. */
/** The very first question: something new, or a home like the one they know. The home behind it shows each answer. */
@Composable fun StartPanel(same: Boolean, pick: (Boolean) -> Unit, go: () -> Unit) { val s = LocalSkin.current
    Column(Modifier.fillMaxWidth().clip(s.sheetTop).background(s.tray).navigationBarsPadding().padding(bottom = 10.dp).testTag("start")) { Head("How would you like to start?")
        for ((v, t, x) in listOf(Triple(false, "Something new", "Pick from looks that no other phone has"), Triple(true, "What I'm used to", "Rows of apps, a dock, your own icons and wallpaper"))) Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp).clip(s.card).background(if (same == v) s.ink else s.soft).clickable { pick(v) }.semantics(mergeDescendants = true) { role = Role.RadioButton; this.selected = same == v }.testTag(t).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(t, size = 18.sp, color = if (same == v) s.onInk else s.say); Text(x, size = 14.5.sp, color = if (same == v) s.onInk.copy(alpha = .75f) else s.dim) }; if (same == v) Glyph(Glyphs.CHECK, 24.dp, s.onInk) }
        Note("You can change everything later, and mix both."); Row(Modifier.padding(16.dp, 6.dp)) { Pill("Go on", go, Modifier.fillMaxWidth().height(56.dp), main = true) } } }
@Composable fun DeckPanel(at: Int, of: Int, keep: () -> Unit, pass: () -> Unit, skip: () -> Unit) { val s = LocalSkin.current
    Column(Modifier.fillMaxWidth().clip(s.sheetTop).background(s.tray).navigationBarsPadding().padding(bottom = 10.dp)) { Head("Keep the looks that pull you in") { Text("${at + 1} of $of", size = 15.sp, color = s.dim) }; Note("These are your own apps. What you keep sets where you start, and you can change everything later.")
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp)) { Pill("Not me", pass, Modifier.weight(1f).height(58.dp)); Pill("Keep it", keep, Modifier.weight(1f).height(58.dp), main = true) }; Box(Modifier.fillMaxWidth(), Alignment.Center) { Pill("Skip to the dials", skip) } } }
/** First run, step two: what it may read, each with its reason, and nothing required. */
@Composable fun SetupPage(access: List<Access>, isHome: Boolean, allow: (String) -> Unit, chooseHome: () -> Unit, done: () -> Unit) = FullPage("Bring it to life", done) { val s = LocalSkin.current
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Note("Everything here is optional, and stays on this phone. The app can't go online at all. Anything you leave off shows as \"Allow\" where it would have been.")
        Spacer(Modifier.height(8.dp)); Card { access.filter { it.id != "lock" && it.id != "over" && it.id != "place" }.forEach { x -> Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(x.label); Text(x.why, size = 14.sp, color = s.dim) }; if (x.on) Glyph(Glyphs.CHECK, 26.dp, s.pop) else Pill("Allow", { allow(x.id) }, tag = "allow ${x.id}") } } } }
    Column(Modifier.navigationBarsPadding().padding(16.dp)) { if (!isHome) { Text("To use it every day, pick it as your home screen. You can switch back in Settings whenever you like.", size = 14.sp, color = s.dim); Spacer(Modifier.height(10.dp)); Pill("Make it my home screen", chooseHome, Modifier.fillMaxWidth(), main = true); Spacer(Modifier.height(8.dp)) }; Pill(if (isHome) "Done" else "Later", done, Modifier.fillMaxWidth(), main = isHome) } }
