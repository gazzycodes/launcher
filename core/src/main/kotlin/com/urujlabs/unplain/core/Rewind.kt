package com.urujlabs.unplain.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Today, to look back at: which notifications waited at any moment, and which apps were in front around then.
 * It only ever knows one day. The next day begins with an empty page.
 */
class Rewind(lines: List<Line>) {
    /** A notification that came ([t] is the moment, with words) or went ([gone]). [u] is whose it is, on phones with a work profile. */
    @Serializable data class Line(val k: String, val t: Long, val p: String = "", val u: Long = 0, val h: String = "", val x: String = "", val gone: Boolean = false)
    /** One notification as it was, from one moment to another. [to] is null while it still waits. */
    class Trace(val key: String, val pkg: String, val user: Long, val head: String, val text: String, val from: Long, val to: Long?)
    val all: List<Trace>
    init { val open = LinkedHashMap<String, Line>(); val l = ArrayList<Trace>(); fun close(k: String, t: Long) { open.remove(k)?.let { l += Trace(k, it.p, it.u, it.h, it.x, it.t, maxOf(t, it.t + 1)) } }
        for (x in lines.sortedBy { it.t }) if (x.gone) close(x.k, x.t) else { val o = open[x.k]; if (o == null || o.h != x.h || o.x != x.x) { close(x.k, x.t); open[x.k] = x } }; open.values.forEach { l += Trace(it.k, it.p, it.u, it.h, it.x, it.t, null) }; all = l.sortedBy { it.from } }
    /** What waited at [t], newest first. */
    fun at(t: Long): List<Trace> = all.filter { it.from <= t && (it.to == null || it.to > t) }.sortedByDescending { it.from }
    /** How much came in each of [n] equal parts between [from] and [to]. */
    fun bars(from: Long, to: Long, n: Int): IntArray = IntArray(n).also { b -> val w = (to - from).coerceAtLeast(1); for (x in all) if (x.from in from until to) b[((x.from - from) * n / w).toInt().coerceIn(0, n - 1)]++ }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun write(l: Line): String = json.encodeToString(l)
        /** Lines that were cut off when the phone stopped in the middle of writing are left out. */
        fun read(text: String, since: Long): Rewind = Rewind(text.lineSequence().filter { it.isNotBlank() }.mapNotNull { runCatching { json.decodeFromString<Line>(it) }.getOrNull() }.filter { it.t >= since }.toList())
        private val DIGITS = Regex("(?<![\\d.,/+-])(?<!\\d:)(\\d[ -]?){3,7}\\d(?![\\d.,:/-]*\\d)"); private val ABOUT = Regex("(?i)\\b(code|otp|pin|password|passcode|verif\\w*|one[- ]time|2fa|cvv|kod|código|codice)\\b")
        /** Sign-in codes are for one moment only and are never kept. */
        fun safe(t: String): String = if (ABOUT.containsMatchIn(t) && DIGITS.containsMatchIn(t)) DIGITS.replace(t, "••••") else t
        /** Which minute a finger that turned by [turn] rounds has reached: one round is one hour. */
        fun turned(from: Int, turn: Float, most: Int): Int = (from + Math.round(turn * 60)).coerceIn(0, most)
    }
}
