package com.urujlabs.unplain.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.core.*

class SceneActions(val page: (String) -> Unit, val add: (Scene) -> Unit, val set: (String?, Scene) -> Unit, val drop: (Scene) -> Unit, val wear: (String?) -> Unit, val style: (Scene) -> Unit, val allowUsage: () -> Unit, val here: (Scene) -> Unit, val back: () -> Unit)
class SceneData(val all: List<Scene>, val everyday: Look, val home: List<String>, val worn: String?, val h24: Boolean, val usage: Boolean, val finding: Boolean, val name: (String) -> String?, val mini: @Composable (Look) -> State<ImageBitmap?>)

@Composable private fun Mini(k: Look, d: SceneData, w: Int = 40) { val s = LocalSkin.current; val img by d.mini(k); Box(Modifier.size(w.dp, (w * 2.1f).dp).clip(s.small).background(s.soft).border(1.dp, s.soft2, s.small)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }
@Composable private fun Title(t: String) = Text(t, Modifier.padding(16.dp, 16.dp, 16.dp, 6.dp), 15.sp, LocalSkin.current.say)

@Composable fun ScenesPage(page: String, d: SceneData, a: SceneActions) {
    val c = d.all.find { it.id == page.substringAfter(':', "") }
    when { page == "new" -> Ideas(d, a); page.startsWith("app:") && c != null -> Unit; page.startsWith("scene:") && c != null -> Editor(c, d, a); else -> All(d, a) }
}
@Composable private fun All(d: SceneData, a: SceneActions) = FullPage("Scenes", a.back, { Pill("New scene", { a.page("new") }, glyph = Glyphs.PLUS, main = true) }) {
    val s = LocalSkin.current; val on = d.all.find { it.id == d.worn }
    Note("A scene changes your whole home by itself, then changes it back when its time is over.")
    if (on != null) Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text("${on.name} is on now", Modifier.weight(1f)); Pill("Turn it off", { a.wear(null) }) }
    if (d.all.isEmpty()) Note("None yet. Press New scene to start from an idea or from the look you have now.")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) { items(d.all, key = { it.id }) { c ->
        Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp).clip(s.card).background(s.soft).clickable { a.page("scene:" + c.id) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag("scene ${c.name}").padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Mini(c.look, d); Column(Modifier.weight(1f)) { Text(c.name, size = 18.sp, lines = 1); Text(if (!c.on) "Off" else Scenes.words(c, d.h24, d.name), size = 14.sp, color = s.dim, lines = 3) }; Glyph(Glyphs.NEXT, 18.dp, s.dim) }
    } }
}
@Composable private fun Ideas(d: SceneData, a: SceneActions) = FullPage("New scene", { a.page("") }) { val s = LocalSkin.current
    Note("Each one bends your own look, so it still feels like yours. You can change everything about it next.")
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { (SceneIdeas.ALL + SceneIdeas.Idea("From scratch", "Starts from the look you have now") { Scene("", "Scene ${d.all.size + 1}", it) }).forEach { i -> val c = remember(d.everyday) { i.make(d.everyday) }
        Row(Modifier.fillMaxWidth().padding(16.dp, 5.dp).clip(s.card).background(s.soft).clickable { a.add(c) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag(i.name).padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Mini(c.look, d); Column(Modifier.weight(1f)) { Text(i.name, size = 18.sp); Text(i.why, size = 14.sp, color = s.dim) }; Glyph(Glyphs.PLUS, 20.dp, s.dim) } } }
}
private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
@Composable private fun Choose(label: String, now: Boolean?, any: String, yes: String, no: String, set: (Boolean?) -> Unit) { Title(label); Scroller { Pill(any, { set(null) }, on = now == null, tag = "$label any"); Pill(yes, { set(true) }, on = now == true, tag = "$label yes"); Pill(no, { set(false) }, on = now == false, tag = "$label no") } }
@Composable private fun Editor(c: Scene, d: SceneData, a: SceneActions) = FullPage(c.name, { a.page("") }, { Pill(if (d.worn == c.id) "Turn off" else "Show it now", { a.wear(if (d.worn == c.id) null else c.id) }, main = d.worn != c.id) }) {
    var name by remember(c.id) { mutableStateOf(c.name) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Mini(c.look, d, 64); Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Pill("Change its look", { a.style(c) }, Modifier.fillMaxWidth(), Glyphs.STYLE); Pill("Copy my everyday look", { a.set(null, c.copy(look = d.everyday)) }, Modifier.fillMaxWidth()) } }
        Card { Switch("Starts by itself", if (c.hasTrigger) Scenes.words(c, d.h24, d.name) else "Pick a time or something else below first", c.on) { a.set(null, c.copy(on = it)) }
        Switch("Its own apps", if (c.home != null) "Show it now, then move, add and remove apps. The everyday home keeps its own" else "Now it shows the same apps as always", c.home != null) { a.set(null, c.copy(home = if (it) d.home else null)) }
        Switch("At a set time", null, c.from != null) { a.set(null, if (it) c.copy(from = 22 * 60, to = 6 * 60) else c.copy(from = null, to = null)) }
        c.from?.let { f -> Slide("From " + Scenes.clock(f, d.h24), f / 15, 0..95, 124.dp) { v -> a.set("from", c.copy(from = v * 15)) }; Slide("To " + Scenes.clock(c.to ?: 0, d.h24), (c.to ?: 0) / 15, 0..95, 124.dp) { v -> a.set("to", c.copy(to = v * 15)) }; if (c.from == c.to) Note("The same start and end means all day.") } }
        Title("Days"); Scroller { Pill("Every day", { a.set(null, c.copy(days = emptySet())) }, on = c.days.isEmpty()); DAYS.forEachIndexed { i, n -> Pill(n, { a.set(null, c.copy(days = if (i + 1 in c.days) c.days - (i + 1) else c.days + (i + 1))) }, on = i + 1 in c.days) } }
        Choose("Charging", c.charging, "Doesn't matter", "While charging", "On battery") { a.set(null, c.copy(charging = it)) }
        Choose("Headphones", c.headphones, "Doesn't matter", "When connected", "When not") { a.set(null, c.copy(headphones = it)) }
        Choose("Wi-Fi", c.wifi, "Doesn't matter", "On Wi-Fi", "Off Wi-Fi") { a.set(null, c.copy(wifi = it)) }
        Title("After leaving an app"); Card { Go(c.afterApp?.let { d.name(it) ?: "An app that is gone" } ?: "Doesn't matter", if (c.afterApp != null && !d.usage) "Needs usage access, which is off" else "Home wears this scene when you come back from that app") { if (!d.usage) a.allowUsage() else a.page("app:" + c.id) } }
        Title("At a place"); Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { Pill(if (d.finding) "Finding you…" else if (c.place == null) "Use where I am now" else "Move it to where I am", { a.here(c) }, enabled = !d.finding, tag = "place here"); if (c.place != null) Pill("Any place", { a.set(null, c.copy(place = null)) }) }; Note("Within about two kilometres, so home and work can tell apart but two shops can't. The place stays on this phone, and is looked up only while home is on screen.")
        Title("Name"); Field(name, { name = it.take(24); if (name.isNotBlank()) a.set("name", c.copy(name = name.trim())) }, "Scene name", Modifier.padding(horizontal = 16.dp))
        Row(Modifier.padding(16.dp, 18.dp)) { Pill("Delete this scene", { a.drop(c) }, glyph = Glyphs.TRASH) }
    }
}
/** Which app a scene waits for. */
@Composable fun SceneApp(apps: List<DrawerApp>, icon: @Composable (String) -> State<ImageBitmap?>, cur: String?, pick: (String?) -> Unit, back: () -> Unit) = FullPage("After which app?", back, { if (cur != null) Pill("No app", { pick(null) }) }) { var q by remember { mutableStateOf("") }
    Field(q, { q = it }, "Find an app", Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)); val shown = Search.rank(apps, q, { it.name }); if (shown.isEmpty()) Note("No app found."); LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) { items(shown, key = { it.key }) { e -> Line(e, icon, { pick(e.key.substringBefore('/')) }, { pick(e.key.substringBefore('/')) }) } } }
