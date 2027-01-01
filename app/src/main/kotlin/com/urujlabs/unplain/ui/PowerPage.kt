package com.urujlabs.unplain.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.power.Power
import com.urujlabs.unplain.power.ShizukuShell.State as Shz

class PowerActions(val page: (String) -> Unit, val get: () -> Unit, val openShizuku: () -> Unit, val ask: () -> Unit, val run: (String, suspend () -> String?) -> Unit, val undoAll: () -> Unit, val follow: (Boolean) -> Unit, val thaw: (String) -> Unit, val back: () -> Unit)

@Composable private fun Part(t: String) = Text(t, Modifier.padding(16.dp, 18.dp, 16.dp, 4.dp), 15.sp, LocalSkin.current.say)

/** The tools that need Shizuku. Whatever is changed here shows at the top, with one button that puts all of it back. */
@Composable fun PowerPage(page: String, p: Power, state: Shz, busy: String?, frozen: List<DrawerApp>, icon: @Composable (String) -> androidx.compose.runtime.State<androidx.compose.ui.graphics.ImageBitmap?>, a: PowerActions) {
    val s = LocalSkin.current; val changes by p.changes.collectAsState(); val follow by p.follow.collectAsState(); val ready = state == Shz.READY; val home = { a.page("") }
    when (page) {
        "bar" -> FullPage("Status bar icons", home) { var off by remember { mutableStateOf(p.hiddenIcons()) }; Note("Switch off what you don't want at the top of the screen. Some brands ignore this for some icons.")
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { Card { p.barIcons.forEach { (k, n) -> Switch(n, null, k !in off) { on -> val v = if (on) off - k else off + k; val before = off; off = v; a.run(if (on) "Showing $n" else "Hiding $n") { p.hideIcons(v).also { if (it != null) off = before } } } } } } }
        "frozen" -> FullPage("Frozen apps", home) { Note(if (frozen.isEmpty()) "Nothing is frozen. Hold any app and press Freeze." else "Press an app to unfreeze it. Opening a frozen app unfreezes it too."); LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) { items(frozen, key = { it.key }) { e -> Line(e, icon, { a.thaw(e.key) }, { a.thaw(e.key) }) } } }
        else -> FullPage("Power tools", a.back) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (!ready) { Note(when (state) { Shz.MISSING -> "These tools need Shizuku, a free app that lends other apps the rights a computer gets over a cable. No root. Everything else here works without it."; Shz.STOPPED -> "Shizuku is installed but not running. It has to be started again after each restart of the phone. Open it and follow its steps."; else -> "Shizuku is running. It only needs your OK for this app." })
                Row(Modifier.padding(16.dp, 10.dp)) { when (state) { Shz.MISSING -> Pill("Get Shizuku", a.get, main = true); Shz.STOPPED -> Pill("Open Shizuku", a.openShizuku, main = true); else -> Pill("Allow", a.ask, main = true, tag = "allow shizuku") } } }
            else Note(busy ?: if (changes.isEmpty()) "Ready. Everything you change here can be put back." else "${changes.size} ${if (changes.size == 1) "change is" else "changes are"} in force.")
            if (ready && changes.isNotEmpty()) Row(Modifier.padding(16.dp, 8.dp)) { Pill("Put everything back", a.undoAll, enabled = busy == null) }
            if (ready) {
                if (p.canColour) { Part("Colours"); Card { Switch("Phone follows my look", "The shade, the keyboard and many apps take your look's colour. Works on most phones with Android 12 or newer", follow) { a.follow(it) } } }
                Part("Apps"); Card { Go("Frozen apps", "Frozen apps can't run at all until you open them", frozen.size.takeIf { it > 0 }?.let { if (it == 1) "1 app" else "$it apps" }) { a.page("frozen") }; Go("Clear every app's cache", "Frees space. Nothing you saved is lost") { a.run("Clearing caches") { p.clearCaches() } } }
                Part("Screen and status bar"); Card { Go("Status bar icons", "Pick which ones show", p.hiddenIcons().size.takeIf { it > 0 }?.let { "$it hidden" }) { a.page("bar") }
                p.tweaks.forEach { t -> Switch(t.label, t.why, changes.any { it.id == t.id }) { on -> a.run(t.label) { p.tweak(t, on) } } } }
            } else if (changes.isNotEmpty()) { Part("Still in force"); changes.forEach { Note(it.label) }; Note("To put these back, start Shizuku first. A frozen app can also be turned on in Android's settings, under Apps.") }
        } }
    }
}
