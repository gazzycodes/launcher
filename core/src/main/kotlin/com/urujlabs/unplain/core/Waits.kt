package com.urujlabs.unplain.core

/**
 * One notification, as far as counting needs to know it: whose it is and what kind of thing it is. Never what it says.
 * [user] is Android's number for the profile it belongs to, 0 for the phone's owner.
 */
data class Posted(
    val key: String, val pkg: String, val user: Long = 0, /** Android's own name for the group it is shown in. */ val group: String = key,
    /** The heading of a group. */ val heading: Boolean = false, /** A heading that Android made itself, over notifications that are there as well. */ val made: Boolean = false,
    /** How many things it says it stands for. */ val number: Int = 0,
    /** It is about something that is running now: a service, a download, a call, a route. */ val runs: Boolean = false, val plays: Boolean = false,
    /** Android keeps it folded away at the very end of the shade. */ val least: Boolean = false,
    /** Android hides it: its app is paused, or Do not disturb keeps it out of sight. */ val held: Boolean = false,
    /** It belongs to a chat bubble and was swiped away. Android keeps it for the bubble, and doesn't show it in the shade any more. */ val tucked: Boolean = false,
    /** Someone cleared it here, and Android kept it all the same. */ val passed: Boolean = false, /** Someone answered it, so nothing about it can have been missed. */ val answered: Boolean = false,
    /** Its app was opened after it came. */ val known: Boolean = false,
    /** When it came last, when its app wrote it, and whether that was only a change nobody has to be told of. Not for what runs: that changes all the time. */ val at: Long = 0, val wrote: Long = 0, val quiet: Boolean = false,
)

/** What waits for someone, the same rule wherever it is counted: on icons, in folders, in lists, on the ring's card and in the shade. */
object Waits {
    /** Why a notification does or doesn't count. */
    enum class Why { COUNTS, HEADING, RUNS, PLAYS, LEAST, HELD, TUCKED, PASSED, KNOWN }
    class Row(val pkg: String, val user: Long, val n: Int, /** What else it has in the shade that isn't counted. */ val rest: Map<Why, Int>)

    fun why(p: Posted, all: List<Posted>): Why = when {
        p.held -> Why.HELD
        p.tucked -> Why.TUCKED
        p.made || (p.heading && all.any { it !== p && !it.heading && it.pkg == p.pkg && it.user == p.user && it.group == p.group }) -> Why.HEADING
        p.plays -> Why.PLAYS
        p.runs -> Why.RUNS
        p.least -> Why.LEAST
        p.passed -> Why.PASSED
        p.known -> Why.KNOWN
        else -> Why.COUNTS }
    /** The heading of a group is left out when what it stands for is there too. One that came alone is the notification itself. */
    fun counts(p: Posted, all: List<Posted>) = why(p, all) == Why.COUNTS

    fun key(pkg: String, user: Long) = "$pkg#$user"
    fun rows(all: List<Posted>): List<Row> = all.groupBy { it.pkg to it.user }.map { (k, l) -> val by = l.groupBy { why(it, l) }; Row(k.first, k.second, by[Why.COUNTS]?.let { sum(it, l) } ?: 0, by.filterKeys { it != Why.COUNTS && it != Why.HEADING }.mapValues { it.value.size }) }
    /** How much waits, by [key]. Nothing that is zero is in it. */
    fun live(all: List<Posted>): Map<String, Int> = rows(all).filter { it.n > 0 }.associate { key(it.pkg, it.user) to it.n }
    /** Some apps write the total of a group on each of its notifications. That is one total, not one for each. */
    private fun sum(l: List<Posted>, all: List<Posted>) = l.groupBy { it.group }.values.sumOf { g -> val head = all.firstOrNull { it.heading && !it.made && it.group == g[0].group && it !in g }?.number ?: 0
        val each = g.map { it.number.coerceIn(1, MOST) }; if (g.size > 1 && each[0] > 1 && each.all { it == each[0] } && (head == each[0] || each[0] == g.size)) each[0] else each.sum().coerceAtMost(MOST) }.coerceAtMost(MOST)
    const val MOST = 999

    /**
     * How much waits for each app in the lists. [apps] are package and profile of everything that has an icon. What belongs to a profile whose apps have no icons of
     * their own goes to the same app of the owner, and what Android's own calling parts post goes to [phone], the app that makes calls.
     */
    fun forApps(live: Map<String, Int>, apps: Set<String>, phone: String?): Map<String, Int> { val out = HashMap<String, Int>()
        for ((k, n) in live) { val to = icon(k, apps, phone); out[to] = (out[to] ?: 0) + n }
        return out }
    /** The icon that speaks for what [k] posts. */
    fun icon(k: String, apps: Set<String>, phone: String?): String { val pkg = k.substringBeforeLast('#'); val user = k.substringAfterLast('#').toLongOrNull() ?: 0L
        return if (k in apps) k else if (key(pkg, 0) in apps) key(pkg, 0) else if (phone != null && pkg in CALLING) key(phone, user).takeIf { it in apps } ?: key(phone, 0) else k }
    val CALLING = setOf("com.android.server.telecom", "com.android.phone", "com.android.incallui")
    fun text(n: Int, kind: Int) = if (n <= 0 || kind == 0) null else if (kind == 1) "" else if (n > 99) "99+" else n.toString()
}
