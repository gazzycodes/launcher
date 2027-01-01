package com.urujlabs.unplain.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.Old
import com.urujlabs.unplain.core.HomeState

class MoveActions(val beHome: () -> Unit, val openOld: () -> Unit, val pick: () -> Unit, val fresh: () -> Unit, val look: () -> Unit, val sure: () -> Unit, val allow: (String) -> Unit, val photo: () -> Unit, val widgets: () -> Unit, val remove: () -> Unit, val done: () -> Unit)

/** One step: its number, or a tick once it is done. Only the step that comes next has the strong button. */
@Composable private fun Step(n: Int, done: Boolean, title: String, text: String?, m: Modifier = Modifier, more: @Composable ColumnScope.() -> Unit = {}) { val s = LocalSkin.current
    Card(m.testTag("step $n")) { Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(32.dp).clip(s.button).background(if (done) s.pop else s.soft2).semantics { contentDescription = if (done) "Done" else "Step $n" }, Alignment.Center) { if (done) Glyph(Glyphs.CHECK, 20.dp, s.onPop) else Text("$n", size = 16.sp, face = s.display) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Text(title, Modifier.padding(top = 4.dp), 18.sp, if (done) s.dim else s.ink); if (!done && text != null) Text(text, size = 15.sp, color = s.dim); more() } } } }
@Composable private fun Small(glyph: String, t: String) { val s = LocalSkin.current; Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(glyph, 20.dp, s.say); Text(t, Modifier.weight(1f), 15.sp) } }

/**
 * Moving in from the old Unplain, or from a backup of any kind. First the setup comes over, then someone looks at it and says that it is all there,
 * and only then the old one can be removed. Each step can be left and taken up again later.
 */
@Composable fun MovePage(old: Boolean, move: Old.Move, from: Pair<String, Boolean>?, isHome: Boolean, s: HomeState, photo: Boolean, powers: Boolean, access: List<Access>, a: MoveActions, back: () -> Unit) = FullPage(if (move.came == 0L) "Bring your home over" else if (!old && isHome && move.sure) "You've moved in" else "Moving in", back) { val k = LocalSkin.current; var opened by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.testTag("move").verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        if (move.came == 0L) {
            if (old) Note("Unplain now comes from URUJ Labs. To Android that makes it a new app, so your old Unplain is still here with your whole setup in it. Three steps bring it over, and the old one stays as it is until you remove it.") else Note("Pick a backup you saved in Unplain, on this phone or another one.")
            var n = 1
            if (old) { Step(n++, isHome, "Make this your home screen", "Then pressing Home always brings you back to this page. Android may list Unplain twice: pick the one that isn't ticked.") { if (!isHome) Row { Pill("Make it my home screen", a.beHome, main = true) } }
                Step(n++, false, "Save a backup in the old one", null) { Small(Glyphs.UPP, "There, swipe up or press Apps"); Small(Glyphs.GEAR, "Press the gear, for Settings"); Small(Glyphs.SAVE, "Scroll down to Your setup, press Save a backup, then Save"); Small(Glyphs.HOME, "Press Home to come back here"); Row { Pill("Open the old Unplain", { opened = true; a.openOld() }, main = isHome && !opened, glyph = Glyphs.NEXT) } } }
            Step(n, false, "Pick that backup here", "The file is called unplain-backup. You'll usually find it in Downloads. If there are several, take the newest.") { Row { Pill("Pick the backup", a.pick, main = opened || !old, glyph = Glyphs.LOAD) } }
            if (old) Row(Modifier.padding(16.dp, 12.dp)) { Pill("Start fresh instead", a.fresh) }
        } else {
            Card(Modifier.testTag("came")) { Text("Your setup is here", Modifier.padding(16.dp, 6.dp), 20.sp, face = k.display)
                // an older file lies right beside the new one in the same folder, and picking it by mistake would look like something got lost
                if (from != null && !move.sure) Text(if (from.second) "This backup is from ${from.first}. What you changed after that isn't in it. If you saved a newer one, press Pick another backup." else "From the backup you saved at ${from.first}", Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp).testTag(if (from.second) "older backup" else "this backup"), 15.sp, if (from.second) k.ink else k.dim)
                s.carried().forEach { (n, v) -> Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), Arrangement.spacedBy(12.dp)) { Glyph(Glyphs.CHECK, 20.dp, k.say); Column(Modifier.weight(1f)) { Text(n, size = 15.sp); Text(v, size = 14.sp, color = k.dim) } } }
                Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Pill("See my home", a.look, glyph = Glyphs.EYE); if (!move.sure) Pill("It's all there", a.sure, main = true) else Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Glyph(Glyphs.CHECK, 20.dp, k.say); Text("You checked it", size = 15.sp) } }
                if (!move.sure) Row(Modifier.padding(16.dp, 0.dp, 16.dp, 6.dp)) { Pill("Pick another backup", a.pick, glyph = Glyphs.LOAD) } }
            val n = s.spots.size; if (n > 0 || photo) Card(Modifier.testTag("needs you")) { Text("Only you can bring these", Modifier.padding(16.dp, 6.dp), 18.sp)
                if (n > 0) Go(if (n == 1) "1 widget of another app" else "$n widgets of other apps", "Android ties a widget to the app that added it. " + (if (n == 1) "Its place is" else "Their places are") + " kept: tap the plus there to choose it again") { a.widgets() }
                if (photo) Go("The picture behind your home", "Old backups don't hold it. Pick it once more") { a.photo() } }
            if (old) Note("Starting anew here: the hollow rings, the day you can turn back, how big apps were, and which readings you picked for small widgets.")
            var i = 2; if (!isHome) Step(i++, false, "Make this your home screen", if (old) "Your old one opens when you press Home until you do. Android may list Unplain twice: pick the one that isn't ticked." else "Another one opens when you press Home until you do.") { Row { Pill("Make it my home screen", a.beHome, main = move.sure) } }
            val open = access.filter { !it.on }; if (access.isNotEmpty()) Step(i++, open.isEmpty(), if (open.isEmpty()) "Everything you use is allowed" else "Allow what your setup uses", "Android asks anew for a new app. All of it is optional and stays on this phone.") { open.forEach { x -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(x.label); Text(x.why, size = 14.sp, color = k.dim) }; Pill("Allow", { a.allow(x.id) }, tag = "allow ${x.id}") } } }
            if (old) Step(i, false, "Remove the old Unplain", if (!move.sure) "Look at your home first. Once you've said that it's all there, the old one can go." else if (!isHome) "Make this one your home screen first, so that you're never without one." else "Android asks you once more. Nothing here changes, and your ring, lights, panel and shade start as soon as it's gone.") {
                if (powers) Text("Did you use its power tools? Open it and press Put everything back first, under Settings, Power tools. Only the old one knows how things were before.", size = 15.sp, color = k.dim); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Remove it", a.remove, main = move.sure && isHome, enabled = move.sure && isHome, glyph = Glyphs.TRASH, tag = "Remove the old one"); if (powers) Pill("Open it", a.openOld) } }
            else if (isHome && move.sure) Note("The backup file is still where you saved it. Keep it in case you ever need it, or delete it in your files.")
            Row(Modifier.padding(16.dp, 12.dp)) { Pill(if (old || !isHome || !move.sure) "Later" else "Done", a.done, main = !old && isHome && move.sure) }
        }
    }
}
