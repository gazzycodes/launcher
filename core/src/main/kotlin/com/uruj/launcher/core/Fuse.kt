package com.uruj.launcher.core

/** What two apps can become when one is dropped on the other, besides a folder. Only pairs that Android lets a home screen do. */
object Fuse {
    const val FOLDER = "folder"; const val SLEEP = "sleep"; const val PERSON = "person"; const val SNAP = "snap"; const val WAY = "way"; const val PAIR = "pair"
    /** What an app is good for. */
    enum class Is { MUSIC, CLOCK, CHAT, PHONE, CAMERA, CALENDAR, MAPS }
    /** [name] is what the new piece is called at first, [says] what it does. */
    data class Offer(val kind: String, val name: String, val says: String)
    /** A folder always comes first, so a quick drop does what it always did. [pairs] is whether this phone can put two apps side by side. */
    fun offers(a: Set<Is>, nameA: String, b: Set<Is>, nameB: String, pairs: Boolean): List<Offer> {
        fun both(x: Is, y: Is) = (x in a && y in b) || (y in a && x in b)
        fun name(x: Is) = if (x in b) nameB else nameA
        val l = ArrayList<Offer>(); l += Offer(FOLDER, "Folder", "Both in one place")
        if (both(Is.MUSIC, Is.CLOCK)) l += Offer(SLEEP, "Sleep timer", "Stops the music after a while")
        if (both(Is.CHAT, Is.PHONE)) l += Offer(PERSON, "Direct line", "One person, one tap")
        if (both(Is.CAMERA, Is.CHAT)) l += Offer(SNAP, "Snap for ${name(Is.CHAT)}", "Takes a photo and hands it over")
        if (both(Is.CALENDAR, Is.MAPS)) l += Offer(WAY, "Next place", "The way to your next event")
        if (pairs) l += Offer(PAIR, "$nameB + $nameA", "Both open, side by side"); return l }
    val MINUTES = listOf(15, 30, 45, 60, 90)
}
