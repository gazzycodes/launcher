package com.uruj.launcher.ui

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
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
import androidx.compose.ui.viewinterop.AndroidView
import com.uruj.launcher.core.BoardItem
import kotlin.math.roundToInt

/** Holds widgets that belong to other apps. */
class Host(val ctx: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(ctx); val host = AppWidgetHost(ctx, 0x4c55)
    fun listen(on: Boolean) { runCatching { if (on) host.startListening() else host.stopListening() } }
    fun view(id: Int): AppWidgetHostView? = runCatching { manager.getAppWidgetInfo(id)?.let { host.createView(ctx, id, it) } }.getOrNull()
    fun remove(id: Int) { runCatching { host.deleteAppWidgetId(id) } }
    class Choice(val info: AppWidgetProviderInfo, val app: String, val name: String)
    fun choices(): List<Choice> = runCatching { manager.installedProviders.map { i -> Choice(i, runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(i.provider.packageName, 0)).toString() }.getOrDefault(i.provider.packageName), i.loadLabel(ctx.packageManager) ?: "") } }.getOrDefault(emptyList()).sortedWith(compareBy({ it.app.lowercase() }, { it.name.lowercase() }))
    fun size(id: Int, w: Int, h: Int) { runCatching { manager.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h) }) } }
}

/** One swipe from home: widgets from any app, stacked, each as tall as it needs. The controls stay at the top however long it gets. */
@Composable fun BoardPage(items: List<BoardItem>, host: Host, add: () -> Unit, change: ((List<BoardItem>) -> List<BoardItem>) -> Unit, close: () -> Unit) { val s = LocalSkin.current; var edit by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(s.tray.copy(alpha = .94f)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding()) {
        Head("Widgets") { if (items.isNotEmpty()) Pill(if (edit) "Done" else "Arrange", { edit = !edit }, on = edit); Pill("Add", add, glyph = Glyphs.PLUS, main = true); Round(Glyphs.CLOSE, "Close", close) }
        if (items.isEmpty()) Note("Widgets from your other apps live here. Press Add to pick the first one.")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(items, key = { it.id }) { w -> Column(Modifier.fillMaxWidth()) {
            val view = remember(w.id) { host.view(w.id) }; var wide by remember { mutableIntStateOf(0) }
            BoxWithConstraints(Modifier.fillMaxWidth().height(w.height.dp).clip(RoundedCornerShape(22.dp))) { val now = maxWidth.value.roundToInt(); LaunchedEffect(now, w.height) { wide = now; host.size(w.id, now, w.height) }
                if (view == null) Box(Modifier.fillMaxSize().background(s.soft), Alignment.Center) { Text("This widget's app is gone or updating", color = s.dim) } else AndroidView({ (view.parent as? android.view.ViewGroup)?.removeView(view); view }, Modifier.fillMaxSize()) }
            if (edit) Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Pill("Shorter", { change { l -> l.map { if (it.id == w.id) it.copy(height = (it.height - 40).coerceAtLeast(60)) else it } } }); Pill("Taller", { change { l -> l.map { if (it.id == w.id) it.copy(height = (it.height + 40).coerceAtMost(760)) else it } } }); Round(Glyphs.UP, "Move up", { change { l -> val i = l.indexOfFirst { it.id == w.id }; if (i <= 0) l else l.toMutableList().apply { add(i - 1, removeAt(i)) } } }); Round(Glyphs.TRASH, "Remove", { host.remove(w.id); change { l -> l.filter { it.id != w.id } } }) }
        } } }
    }
}
@Composable fun WidgetPicker(all: List<Host.Choice>?, pick: (Host.Choice) -> Unit, back: () -> Unit) = FullPage("Add a widget", back) { var q by remember { mutableStateOf("") }; val s = LocalSkin.current
    Field(q, { q = it }, "Find a widget", Modifier.padding(horizontal = 16.dp)); if (all == null) Note("Looking for widgets…") else { val shown = all.filter { q.isBlank() || com.uruj.launcher.core.Search.score(it.app, q) > 0 || com.uruj.launcher.core.Search.score(it.name, q) > 0 }; if (shown.isEmpty()) Note("No widget found."); LazyColumn { items(shown) { c -> Go(c.name.ifEmpty { c.app }, c.app, glyph = Glyphs.PLUS) { pick(c) } } } } }
