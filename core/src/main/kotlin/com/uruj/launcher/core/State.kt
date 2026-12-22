package com.uruj.launcher.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Changes to one app's icon. Null means "as the look decides". */
@Serializable
data class Own(val icon: Int? = null, val color: Int? = null, val size: Int? = null, val shape: Int? = null, val label: String? = null, val art: String? = null) {
    val isEmpty get() = this == Own()
}

@Serializable data class Folder(val name: String, val apps: List<String>)
/** A widget from another app on the board, one swipe from home. Height in dp. */
@Serializable data class BoardItem(val id: Int, val height: Int, val half: Boolean = false)

/** A look that switches itself on. Every condition that is set must hold; days use 1 = Monday. */
@Serializable
data class Scene(
    val id: String, val name: String, val look: Look, val home: List<String>? = null, val on: Boolean = true,
    val from: Int? = null, val to: Int? = null, val days: Set<Int> = emptySet(), val charging: Boolean? = null, val headphones: Boolean? = null, val wifi: Boolean? = null, val afterApp: String? = null,
) {
    val hasTrigger get() = from != null || days.isNotEmpty() || charging != null || headphones != null || wifi != null || afterApp != null
}

/** What the phone is doing, for scenes. minute = minutes since midnight. */
data class Moment(val minute: Int, val day: Int, val charging: Boolean, val headphones: Boolean, val wifi: Boolean, val lastApp: String?)

object Scenes {
    fun holds(s: Scene, m: Moment): Boolean {
        if (!s.on || !s.hasTrigger) return false
        val f = s.from; val t = s.to
        if (f != null && t != null && f != t) {
            val night = f > t; if (if (night) m.minute < f && m.minute >= t else m.minute < f || m.minute >= t) return false
            // after midnight a night scene still belongs to the day it began
            val day = if (night && m.minute < t) (m.day + 5) % 7 + 1 else m.day
            if (s.days.isNotEmpty() && day !in s.days) return false
        } else if (s.days.isNotEmpty() && m.day !in s.days) return false
        return (s.charging == null || s.charging == m.charging) && (s.headphones == null || s.headphones == m.headphones) && (s.wifi == null || s.wifi == m.wifi) && (s.afterApp == null || s.afterApp == m.lastApp)
    }
    /** The scene with the most conditions wins, and the first in the list between equals. */
    fun pick(all: List<Scene>, m: Moment): Scene? = all.filter { holds(it, m) }.maxByOrNull { s -> listOf(s.from, s.charging, s.headphones, s.wifi, s.afterApp).count { it != null } * 2 + (if (s.days.isNotEmpty()) 1 else 0) }
    /** Minutes until a time condition may change, so the phone sleeps until then. */
    fun nextCheck(all: List<Scene>, minute: Int): Int? = all.filter { it.on }.flatMap { listOfNotNull(it.from, it.to, if (it.days.isNotEmpty()) 0 else null) }.map { ((it - minute) % 1440 + 1440) % 1440 }.map { if (it == 0) 1440 else it }.minOrNull()
}

@Serializable
data class Prefs(
    val gestures: Map<String, String> = DEFAULT_GESTURES,
    val iconPack: String? = null,
    val clock24: Boolean? = null,
    val haptics: Boolean = true,
    val showStatusBar: Boolean = true,
    val navButtons: Boolean = true,
    val lockHome: Boolean = false,
    val drawerIcons: Boolean = true,
    val wallDim: Int = 0,
) {
    companion object { val DEFAULT_GESTURES = mapOf("up" to "apps", "down" to "notifications", "double" to "none", "left" to "board", "right" to "none", "hold" to "style", "clock" to "alarms") }
}

/** Everything the launcher remembers. Saved as one JSON file, which is also the backup file. */
@Serializable
data class HomeState(
    val version: Int = 1,
    val look: Look = START,
    val own: Map<String, Own> = emptyMap(),
    val clockColor: Int? = null,
    val home: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val folders: Map<String, Folder> = emptyMap(),
    val saved: List<Look> = emptyList(),
    val taste: Taste = Taste(),
    val board: List<BoardItem> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    val prefs: Prefs = Prefs(),
    val setupDone: Boolean = false,
) {
    /** What one step of undo brings back. */
    val style get() = Style(look, own, clockColor, home, folders)
    fun with(s: Style) = copy(look = s.look, own = s.own, clockColor = s.clockColor, home = s.home, folders = s.folders)
    fun own(key: String, f: (Own) -> Own): HomeState { val o = f(own[key] ?: Own()); return copy(own = if (o.isEmpty) own - key else own + (key to o)) }

    /** Drops apps that are gone and folders that emptied. [gone] is asked per app, so a phone that is still starting up loses nothing. */
    fun without(gone: (String) -> Boolean): HomeState {
        val f = folders.mapValues { (_, v) -> v.copy(apps = v.apps.filterNot(gone)) }; val dead = f.filterValues { it.apps.isEmpty() }.keys
        val h = home.filterNot { it in dead || (!it.startsWith(FOLDER) && gone(it)) }.flatMap { k -> val a = f[k]; if (a != null && a.apps.size == 1) a.apps else listOf(k) }.distinct()
        val keep = f.filterKeys { it in h }; return if (h == home && keep == folders) this else copy(home = h, folders = keep)
    }
    /** Puts [key] on [target]: joins its folder, or makes one of the two apps. */
    fun group(key: String, target: String, name: String): HomeState {
        if (key == target || key.startsWith(FOLDER)) return this
        val f = folders[target]; if (f != null) return copy(folders = folders + (target to f.copy(apps = (f.apps + key).distinct())), home = home - key)
        val id = FOLDER + (1..9999).first { FOLDER + it !in folders }
        return copy(folders = folders + (id to Folder(name, listOf(target, key))), home = home.map { if (it == target) id else it } - key)
    }
    fun move(key: String, to: Int): HomeState { val l = (home - key).toMutableList(); l.add(to.coerceIn(0, l.size), key); return copy(home = l) }

    companion object {
        const val FOLDER = "folder:"
        val START = Look(121, 92, 88, 11, mapOf("palette" to 11, "layout" to 9, "font" to 9))
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }
        fun read(text: String): HomeState? = runCatching { json.decodeFromString<HomeState>(text).safe() }.getOrNull()
        fun write(s: HomeState): String = json.encodeToString(s)
    }
    private fun Look.safe() = Look(d.coerceIn(0, 127), e.coerceIn(0, 127), s.coerceIn(0, 127), seed and 65535, pins.filter { (k, v) -> k in ShareCode.PINS && v in 0..63 })
    private fun safe() = copy(look = look.safe(), saved = saved.map { it.safe() }, scenes = scenes.map { it.copy(look = it.look.safe()) })
}
@Serializable data class Style(val look: Look, val own: Map<String, Own>, val clockColor: Int?, val home: List<String>, val folders: Map<String, Folder>)

/** The looks to start from, chosen to sit far apart. */
object ReadyLooks {
    private fun l(d: Int, e: Int, s: Int, seed: Int, vararg p: Pair<String, Int>) = Look(d, e, s, seed, p.toMap())
    val ALL = listOf(
        l(122, 92, 88, 11, "palette" to 11, "layout" to 9, "font" to 9), l(24, 108, 96, 8, "palette" to 5, "layout" to 2, "font" to 5, "clock" to 1, "icon" to 3),
        l(70, 54, 18, 14, "palette" to 10, "layout" to 5, "font" to 7, "clock" to 3, "wall" to 4), l(52, 118, 4, 21, "palette" to 7, "layout" to 6, "font" to 3, "wall" to 9),
        l(4, 22, 66, 3, "palette" to 1, "layout" to 0, "font" to 0, "clock" to 0), l(96, 72, 104, 40, "palette" to 17, "layout" to 8, "font" to 8),
        l(80, 84, 58, 33, "palette" to 22, "layout" to 7, "font" to 4), l(14, 40, 14, 17, "palette" to 13, "layout" to 1, "font" to 1, "wall" to 1, "icon" to 0),
        l(121, 20, 122, 5, "palette" to 21, "layout" to 10, "font" to 10, "clock" to 5, "wall" to 0), l(40, 122, 116, 9, "palette" to 4, "layout" to 3, "font" to 12, "clock" to 6),
        l(46, 44, 112, 77, "palette" to 0, "layout" to 4, "font" to 7),
    )
    val DECK = ALL.take(8)
}
