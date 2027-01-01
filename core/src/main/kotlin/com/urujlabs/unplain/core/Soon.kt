package com.urujlabs.unplain.core

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/** Guesses which apps come next from when they were opened before, at about this time of day. Nothing is learned or kept: it counts what Android still remembers. */
object Soon {
    /** [opens] is app and time. [minute] and [day] turn a time into the minute of its day, and into a number for its day of the week with 1 to 5 for working days. */
    fun rank(opens: List<Pair<String, Long>>, now: Long, minute: (Long) -> Int, day: (Long) -> Int): List<String> {
        val m = minute(now); val work = day(now) in 1..5; val score = HashMap<String, Double>(); val days = HashMap<String, MutableSet<Long>>(); var last: String? = null; var lastAt = 0L
        for ((p, t) in opens.sortedBy { it.second }) { val again = p == last && t - lastAt < 1_800_000; last = p; lastAt = t; if (again) continue; val far = abs(minute(t) - m).let { min(it, 1440 - it) }; if (far >= 100) continue; val ago = (now - t) / 86_400_000.0; if (ago < 0) continue
            score[p] = (score[p] ?: 0.0) + (1 - far / 100.0) * .88.pow(ago) * (if ((day(t) in 1..5) == work) 1.0 else .55); days.getOrPut(p) { HashSet() } += t / 86_400_000 }
        // once is chance, so an app has to have been opened around this time on two days, unless it was opened a lot
        return score.filter { (p, s) -> days[p]!!.size >= 2 || s > 2.2 }.entries.sortedByDescending { it.value }.map { it.key }
    }
}
/** The letters a list of names starts with, in order. Everything that isn't a letter counts as #. */
fun letters(names: List<String>): List<Char> = names.map { initial(it) }.distinct().sortedWith(compareBy({ it == '#' }, { it }))
fun initial(name: String): Char { val c = java.text.Normalizer.normalize(name.trim().take(1), java.text.Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: '#'; return if (c.isLetter()) c else '#' }
