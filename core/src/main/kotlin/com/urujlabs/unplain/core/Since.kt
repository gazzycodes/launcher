package com.urujlabs.unplain.core

/** What is remembered of one notification: whose it is, when it came last, when its app says it wrote it, how often something new came with it since its app was opened, and when it went without being read. */
data class Came(val who: String, val at: Long, val wrote: Long = 0, val times: Int = 1, val gone: Long = 0)

/** What came for one app since it was last opened: how many, when the newest did, and when the last one that is out of sight went. 0 when everything is still in the shade. */
data class Left(val times: Int, val newest: Long, val gone: Long) {
    /** How strongly the ring shows: fully at first, and less with every hour. Null once a day has passed, or when nothing went. In steps, so home isn't drawn again for nothing. */
    fun ring(now: Long): Float? { if (gone <= 0) return null; val age = (now - gone).coerceAtLeast(0) / Since.DAY.toFloat(); return if (age >= 1f) null else 1f - .6f * ((age * 12).toInt() / 12f) }
    fun with(o: Left) = Left((times + o.times).coerceAtMost(Waits.MOST), maxOf(newest, o.newest), maxOf(gone, o.gone))
}

/**
 * What came since each app was last opened. A notification that is in the shade gives a number. Once it is out of sight and its app wasn't opened, a ring stays
 * for a day. It holds times and counts, and never a word of what they say.
 */
data class Since(val came: Map<String, Came> = emptyMap(), val opened: Map<String, Long> = emptyMap()) {
    /** What it means that one went: it is out of sight and may have been missed, its app took it back because it was dealt with, or someone tapped it. */
    enum class Went { MISSED, SETTLED, TAPPED }

    /** One is in the shade. Something new came with it when its app wrote it later than the last time and doesn't ask to stay [quiet] about it. */
    fun here(k: String, who: String, at: Long, wrote: Long, quiet: Boolean): Since { val o = came[k]; val new = o == null || (!quiet && at > o.at && (wrote == 0L || wrote > o.wrote))
        val n = if (o == null) Came(who, at, wrote) else if (new) Came(who, at, wrote, if (o.at > (opened[who] ?: 0)) (o.times + 1).coerceAtMost(Waits.MOST) else 1) else if (o.gone > 0) o.copy(gone = 0) else o
        return if (n == o) this else copy(came = came + (k to n)) }
    /** One is out of sight, and Android may even still keep it. */
    fun missed(k: String, now: Long): Since { val o = came[k] ?: return this; return if (o.at <= (opened[o.who] ?: 0)) settled(k) else if (o.gone > 0) this else copy(came = came + (k to o.copy(gone = now))) }
    fun settled(k: String) = if (k in came) copy(came = came - k) else this
    /** The app was in front at [at]: what came until then is known. What is still in the shade is kept, so that it isn't taken for new. */
    fun opened(who: String, at: Long): Since { if (came.values.none { it.who == who } || (opened[who] ?: 0) >= at) return this
        return copy(came = came.filterValues { it.who != who || it.gone == 0L || it.at > at }, opened = opened + (who to at)) }
    /** Whether an app was opened after this one came. Then nobody has to be told of it any more. */
    fun known(k: String) = came[k]?.let { it.at <= (opened[it.who] ?: 0) } == true
    /** Everything that Android has now is [keys]. What else was thought to be there went while nobody looked, for instance when the phone was restarted. */
    fun only(keys: Set<String>, now: Long): Since { var s = this; for ((k, c) in came) if (c.gone == 0L && k !in keys) s = s.missed(k, now); return s }
    /** Forgets what is older than a day, and apps nothing is known of any more. An app opened in the future means that the clock was put back: what comes now is new. */
    fun trim(now: Long): Since { if (opened.values.any { it > now + 5000 }) return copy(opened = opened.mapValues { minOf(it.value, now) }).trim(now); val old = came.values.filter { it.gone > 0 }.groupBy { it.who }.filterValues { l -> l.maxOf { it.gone } <= now - DAY }.keys; val c = if (old.isEmpty()) came else came.filterValues { it.gone == 0L || it.who !in old }; val who = c.values.map { it.who }.toSet(); val o = if (opened.keys.all { it in who }) opened else opened.filterKeys { it in who }; return if (c.size == came.size && o === opened) this else Since(c, o) }
    fun left(): Map<String, Left> = came.entries.filter { (_, c) -> c.at > (opened[c.who] ?: 0) }.groupBy { it.value.who }.mapValues { (_, l) -> Left(l.sumOf { it.value.times }.coerceAtMost(Waits.MOST), l.maxOf { it.value.at }, l.maxOf { it.value.gone }) }

    fun text(): String = (came.map { (k, c) -> "$k ${c.who} ${c.at} ${c.wrote} ${c.times} ${c.gone}" } + opened.map { (w, t) -> "! $w $t" }).joinToString("\n")
    companion object {
        const val DAY = 86_400_000L
        fun read(t: String?): Since { val c = HashMap<String, Came>(); val o = HashMap<String, Long>(); for (l in (t ?: "").lines()) { val p = l.split(' '); runCatching { if (p.size == 3 && p[0] == "!") o[p[1]] = p[2].toLong() else if (p.size == 6) c[p[0]] = Came(p[1], p[2].toLong(), p[3].toLong(), p[4].toInt().coerceIn(1, Waits.MOST), p[5].toLong()) } }; return Since(c, o) }
        /** A short sign for a notification, that says nothing about it. */
        fun sign(key: String) = Integer.toHexString(key.hashCode()) + Integer.toHexString(key.reversed().hashCode())
        /**
         * Why Android says one went, in its own numbers. [head] is why the heading of its group went a moment before, when one did. Tapping it opens its app.
         * Its app takes it back when it was read there or on another device. All the rest only means that it is out of sight.
         */
        fun went(reason: Int, head: Int? = null): Went = when (reason) { 1 -> Went.TAPPED; 8, 9, 7, 13, 14, 16, 17, 20, 21 -> Went.SETTLED; 12 -> if (head == null || head == 12) Went.MISSED else went(head); else -> Went.MISSED }
    }
}
