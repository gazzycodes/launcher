package com.urujlabs.unplain.data

import android.content.Context
import com.urujlabs.unplain.core.HomeState
import com.urujlabs.unplain.core.Style
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Everything the launcher remembers, in one JSON file. The last file that loaded is kept beside it, so a bad write never costs the home screen. */
class Store(ctx: Context, private val scope: CoroutineScope) {
    private val file = File(ctx.filesDir, "home.json"); private val spare = File(ctx.filesDir, "home.last-good.json")
    private val undo = ArrayDeque<Style>(); private val redo = ArrayDeque<Style>(); private var job: Job? = null; private var lastTag: String? = null; private var lastAt = 0L
    /** True when neither file could be read and the launcher had to start over. */
    var startedOver = false; private set
    private val _state = MutableStateFlow(load()); val state: StateFlow<HomeState> = _state
    private val _steps = MutableStateFlow(0 to 0)
    /** How many steps can be undone and redone. */
    val steps: StateFlow<Pair<Int, Int>> = _steps

    private fun load(): HomeState {
        if (!file.exists() && !spare.exists()) return HomeState()
        file.takeIf { it.exists() }?.let { f -> HomeState.read(f.readText())?.let { runCatching { f.copyTo(spare, overwrite = true) }; return it } }
        spare.takeIf { it.exists() }?.let { f -> HomeState.read(f.readText())?.let { return it } }
        startedOver = true; return HomeState()
    }
    /** A change that undo doesn't cover, such as a setting. */
    fun update(f: (HomeState) -> HomeState) { val s = f(_state.value).seated(); if (s == _state.value) return; _state.value = s; save() }
    /** A change to how home looks. Changes with the same [tag] close together, such as one drag of a slider, count as one step. */
    fun change(tag: String? = null, f: (HomeState) -> HomeState) {
        val before = _state.value; val s = f(before).seated(); if (s == before) return
        val now = System.nanoTime() / 1_000_000; if (tag == null || tag != lastTag || now - lastAt > 900) { undo.addLast(before.style); if (undo.size > 80) undo.removeFirst() }
        redo.clear(); lastTag = tag; lastAt = now; _state.value = s; count(); save()
    }
    fun undo() { val s = undo.removeLastOrNull() ?: return; redo.addLast(_state.value.style); step(s) }
    fun redo() { val s = redo.removeLastOrNull() ?: return; undo.addLast(_state.value.style); step(s) }
    private fun step(s: Style) { lastTag = null; _state.value = _state.value.with(s); count(); save() }
    private fun count() { _steps.value = undo.size to redo.size }
    fun replaceAll(s: HomeState) { change { s } }

    private fun save() { job?.cancel(); job = scope.launch(Dispatchers.IO) { delay(400); write() } }
    /** Writes at once. Called when home goes out of sight. */
    fun flush() { if (job?.isActive == true) { job?.cancel(); scope.launch(Dispatchers.IO) { write() } } }
    @Synchronized private fun write() { val t = File(file.path + ".new"); runCatching { t.outputStream().use { it.write(HomeState.write(_state.value).toByteArray()); it.fd.sync() }; t.renameTo(file) } }
}
