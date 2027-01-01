package com.urujlabs.unplain.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urujlabs.unplain.core.Search

/** One card of the guide: its moving picture, what it says, and what can be tried or chosen right there. */
class Step(val id: String, val title: String, val text: String)
/** What someone new needs on the first day, and nothing more. The rest introduces itself where it is met, and is all in Explore. */
val GUIDE = listOf(
    Step("swipe", "Everything is one swipe away", "Up opens your apps, left your widgets, down your notifications. Swipe back the way you came to go home."),
    Step("hold", "Hold anything to change it", "An app, the clock, a widget. An app tells you what its number and its grey bar mean. Move it, or pull its edge: a large app shows its latest message or song. Hold one over another to join them."),
    Step("marks", "A number, then a hollow ring", ""),
    Step("dials", "Style changes it all at once", "Turn a dial or press Shuffle until you like it. Undo is always there, so nothing can go wrong."),
    Step("grid", "Free or tidy, as you like", "A free look arranges itself. On a tidy grid, everything sits in rows and stays exactly where you put it. With a dock, it is the home you may know from other phones. The lock keeps all of it in place."),
    Step("command", "Type instead of looking", "Open your apps and type a name, a sum or \"timer 10\". Or slide a thumb along the search bar to jump to a letter."),
    Step("ring", "More when you want it", "A ring around the camera, lights along the edges, a panel at the side, pieces that fall and tumble, a day you can turn back. They are off until you turn them on in Explore."),
)
/** Where a card of the guide is, to open it right there. */
fun guideAt(id: String) = GUIDE.indexOfFirst { it.id == id }
/** The four things the coloured marks go through. The picture shows them in the same order, and the one it is at stands out. */
val MARKS = listOf("Something new comes. The number is what's in your shade now, not how many messages are unread.", "You clear it without opening the app. A hollow ring stays, and fades over a day.", "More come. Hold the icon to see how many since you last opened it.", "You open the app, and both are gone.")
@Composable private fun Marks(live: Boolean, h: androidx.compose.ui.unit.Dp) { val s = LocalSkin.current; var at by remember { mutableIntStateOf(0) }; Moving("marks", live, Modifier.size(h * .613f, h)) { at = (it * 4).toInt().coerceIn(0, 3) }
    Text(GUIDE[guideAt("marks")].title, size = 27.sp * s.headSize, face = s.display, align = TextAlign.Center)
    Column(Modifier.fillMaxWidth().testTag("marks steps"), Arrangement.spacedBy(6.dp)) { MARKS.forEachIndexed { i, t -> val on = i == at; Row(Modifier.fillMaxWidth().clip(s.card).background(if (on) s.soft else androidx.compose.ui.graphics.Color.Transparent).padding(12.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.Top) { Text("${i + 1}", size = 16.sp, color = if (on) s.say else s.dim, face = s.display); Text(t, Modifier.weight(1f), 15.5.sp, if (on) s.ink else s.dim) } } }
    Text("Android tells a home screen about notifications only. So Unplain can't know how many messages are unread inside an app, or that you read one on another device after clearing it here.", size = 14.sp, color = s.dim, align = TextAlign.Center) }
/** The guide: one card at a time, to swipe or press through. It can be left at any point and opened again from Settings or Explore. */
@Composable fun GuidePage(at: Int, tidy: Boolean, locked: Boolean, lock: (Boolean) -> Unit, go: (Int) -> Unit, choose: (Boolean) -> Unit, familiar: () -> Unit, explore: () -> Unit, done: () -> Unit, /** Set when only this card is shown: leads to the whole guide. */ whole: (() -> Unit)? = null) { val s = LocalSkin.current; val n = GUIDE.size; val one by rememberUpdatedState(whole != null); val now by rememberUpdatedState(at); val move by rememberUpdatedState(go); val end by rememberUpdatedState(done)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().testTag("guide").pointerInput(Unit) { var x = 0f; detectHorizontalDragGestures(onDragStart = { x = 0f }, onDragEnd = { if (one) Unit else if (x < -60 * density) { if (now < n - 1) move(now + 1) else end() } else if (x > 60 * density && now > 0) move(now - 1) }) { c, d -> c.consume(); x += d } }) {
        if (whole == null) Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Row(Modifier.weight(1f).semantics { contentDescription = "Step ${at + 1} of $n" }, Arrangement.spacedBy(6.dp)) { repeat(n) { i -> Box(Modifier.size(if (i == at) 26.dp else 9.dp, 9.dp).clip(s.button).background(if (i <= at) s.pop else s.soft2)) } }; if (at < n - 1) Pill("Skip", done) }
        AnimatedContent(at, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { val k = if (targetState > initialState) 1 else -1; (slideInHorizontally(tween(300)) { it / 3 * k } + fadeIn(tween(240))) togetherWith (slideOutHorizontally(tween(260)) { -it / 3 * k } + fadeOut(tween(160))) }, label = "step") { i -> val c = GUIDE[i]
            BoxWithConstraints(Modifier.fillMaxSize()) { val tall = maxHeight; Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { val h = (tall * .5f).coerceIn(150.dp, 330.dp); if (c.id == "marks") Marks(i == at, (tall * .36f).coerceIn(130.dp, 240.dp)) else { Moving(c.id, i == at, Modifier.size(h * .613f, h))
                Text(c.title, size = 27.sp * s.headSize, face = s.display, align = TextAlign.Center); Text(c.text, size = 17.sp, color = s.dim, align = TextAlign.Center) }
                if (c.id == "grid") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Keep it free", { choose(false) }, on = !tidy); Pill("Tidy grid", { choose(true) }, on = tidy); Pill("With a dock", familiar) }; if (c.id == "grid") Pill(if (locked) "Home is locked" else "Lock home", { lock(!locked) }, glyph = Glyphs.LOCK, on = locked, tag = "Lock home") } } }
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp)) { if (whole != null) { Pill("Whole guide", whole, Modifier.weight(1f)); Pill("Got it", done, Modifier.weight(1.2f), main = true) } else { if (at > 0) Pill("Back", { go(at - 1) }, Modifier.weight(1f), tag = "Before") ; if (at < n - 1) Pill("Next", { go(at + 1) }, Modifier.weight(1.6f), main = true) else { Pill("Explore", explore, Modifier.weight(1f)); Pill("Start", done, Modifier.weight(1.2f), main = true) } } } } }

/** Picks the app for a place on home: those used most come first. [close] closes the gap instead, and [widget] puts a widget there. */
@Composable fun FillPage(title: String, note: String?, apps: List<DrawerApp>, icon: @Composable (String) -> State<ImageBitmap?>, pick: (String) -> Unit, close: (() -> Unit)?, widget: (() -> Unit)?, back: () -> Unit) = FullPage(title, back) { var q by remember { mutableStateOf("") }; val s = LocalSkin.current
    if (close != null || widget != null) Scroller(Modifier.padding(bottom = 8.dp)) { if (widget != null) Pill("A widget instead", widget, glyph = Glyphs.PLUS); if (close != null) Pill("Close this spot", close, glyph = Glyphs.CLOSE) }
    note?.let { Note(it) }; if (apps.size > 12) Field(q, { q = it }, "Find an app", Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp)); val shown = remember(apps, q) { if (q.isBlank()) apps else Search.rank(apps, q, { it.name }) }
    LazyColumn(Modifier.fillMaxSize().testTag("fill"), contentPadding = PaddingValues(top = 4.dp, bottom = 60.dp)) { items(shown, key = { it.key }) { a -> Row(Modifier.fillMaxWidth().padding(16.dp, 3.dp).clip(s.card).background(s.soft).clickable { pick(a.key) }.semantics(mergeDescendants = true) { role = Role.Button }.testTag("fill ${a.name}").padding(10.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { val b by icon(a.key); Box(Modifier.size(44.dp), Alignment.Center) { b?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(a.name, Modifier.weight(1f), 17.sp, lines = 1); Glyph(Glyphs.NEXT, 18.dp, s.dim) } }
        if (shown.isEmpty()) item { Note("Nothing found.") } } }
