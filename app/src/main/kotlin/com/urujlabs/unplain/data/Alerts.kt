package com.urujlabs.unplain.data

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.urujlabs.unplain.core.Left
import com.urujlabs.unplain.core.Posted
import com.urujlabs.unplain.core.Since
import com.urujlabs.unplain.core.Waits
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** One notification as the launcher's own shade shows it. It lives in memory only, for as long as Android shows it. */
class Note(val key: String, val pkg: String, val title: String, val text: String, val at: Long, val stays: Boolean, val open: PendingIntent?, val acts: List<Act>, val progress: Float?, val user: android.os.UserHandle = android.os.Process.myUserHandle(), /** What a player shows about itself. */ val media: Boolean = false, /** A conversation: its newest words are at the end. */ val talk: Boolean = false) {
    /** Something the notification offers to do. With [reply], it wants words first. */
    class Act(val label: String, val run: PendingIntent, val reply: RemoteInput?)
    override fun equals(other: Any?) = other is Note && other.key == key && other.title == title && other.text == text && other.at == at && other.progress == progress && other.acts.map { it.label } == acts.map { it.label }
    override fun hashCode() = key.hashCode()
}

/**
 * Knows which apps have a notification waiting, for the badges. It keeps a short record of each one, without its words, so nothing has to be asked again when
 * another app updates its own. What notifications say is only looked at while the launcher's own shade, Peek or news on large apps is switched on, or for the
 * ring's card when that is asked for, and is never kept.
 */
class Alerts : NotificationListenerService() {
    private val here = LinkedHashMap<String, Posted>(); private val hand = Handler(Looper.getMainLooper()); private val tell = Runnable { due = false; publish() }
    override fun onListenerConnected() { me = this; since = android.os.SystemClock.elapsedRealtime(); on.value = true; if (written == null) past = Since.read(book.getString("since", null)); read(); catchUp() }
    /** After a pause, or when Rewind is switched on: what waits now is written down, and what went meanwhile is closed. */
    private fun catchUp() { if (!Diary.on) return; val all = active() ?: return; Diary.sync(this, all.map { it.key }.toSet()); all.forEach { keep(it) } }
    private fun keep(s: StatusBarNotification) { if (!Diary.on || s.packageName == packageName) return; val p = here[s.key] ?: post(s, null); if (p.tucked) return Diary.went(this, s.key); if (p.held || p.least || p.made) return; if (!p.heading) return Diary.came(this, note(s), Diary.secret(s.notification))
        // the heading of a group often comes a moment before what belongs under it. One that is still alone is the notification itself
        hand.postDelayed({ here[s.key]?.let { if (Waits.why(it, here.values.toList()) != Waits.Why.HEADING) Diary.came(this, note(s), Diary.secret(s.notification)) } }, 1500) }
    /** Android lets go of this now and then and takes it back a moment later. Only when it stays away, or someone took the access away, do the numbers go. */
    override fun onListenerDisconnected() { if (me === this) me = null; on.value = false; hand.removeCallbacks(tell); due = false; hand.removeCallbacks(sure); for (ms in listOf(200L, 1500L, 4000L, 12_000L)) hand.postDelayed({ if (me == null && (ms == 12_000L || !allowed(this))) { rows.value = emptyList(); live.value = emptyMap(); left.value = emptyMap(); notes.value = emptyList() } }, ms) }
    /** Something new that Android itself would sound or show: not a quiet one, not an update that asked not to alert again, and nothing Do not disturb holds back. */
    override fun onNotificationPosted(n: StatusBarNotification?, r: RankingMap?) { turns++; if (n == null) return read(); val was = here[n.key]; val now = post(n, r).let { if (it.quiet && was != null && !it.runs) it.copy(at = was.at, wrote = was.wrote) else it }; here[n.key] = now; if (was != now || words) soon(); if (was == null) check(); keep(n); if (!rings || !n.isClearable || now.runs || now.heading || now.tucked || n.packageName == packageName) return; val before = seen.put(n.key, n.postTime); if (before != null && (n.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 || n.postTime - before < 8000)) return; if (seen.size > 200) seen.clear()
        val loud = runCatching { val x = Ranking(); (r ?: currentRanking).getRanking(n.key, x) && x.matchesInterruptionFilter() && x.importance >= android.app.NotificationManager.IMPORTANCE_DEFAULT && !(Build.VERSION.SDK_INT >= 28 && x.isSuspended) }.getOrDefault(true); if (loud) arrived.tryEmit(n.notification.color and 0xffffff) }
    private val seen = HashMap<String, Long>()
    override fun onNotificationRemoved(n: StatusBarNotification?, r: RankingMap?, reason: Int) { turns++; if (n == null) return read(); seen.remove(n.key); Diary.went(this, n.key); check(); val p = here.remove(n.key); went(n, p, reason); if (p != null || words) soon() }
    /** The headings that went a moment ago, and why: what was under them goes for the same reason. */
    private val heads = HashMap<String, Pair<Int, Long>>()
    private fun went(n: StatusBarNotification, p: Posted?, reason: Int) { val k = Since.sign(n.key); val now = android.os.SystemClock.elapsedRealtime(); val g = n.groupKey ?: n.key; if (n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) { heads.values.removeAll { now - it.second > 5000 }; heads[g] = reason to now }
        val why = if (n.key == taken) Since.Went.TAPPED else if (n.notification.flags and ANSWERED != 0) Since.Went.SETTLED else Since.went(reason, heads[g]?.takeIf { now - it.second < 5000 }?.first); val who = Waits.key(n.packageName, p?.user ?: serial(n.user))
        // one that went before it was told is told first, or it would be forgotten
        if (p != null && k !in past.came && Waits.why(p, here.values.toList() + p) == Waits.Why.COUNTS) past = past.here(k, who, p.at, p.wrote, p.quiet)
        when (why) { Since.Went.MISSED -> past = past.missed(k, System.currentTimeMillis()); Since.Went.SETTLED -> past = past.settled(k); Since.Went.TAPPED -> open(n.packageName, n.user) } }
    private var taken: String? = null
    /** Times and counts of what came since each app was opened. They outlive a restart, and nothing else is kept. */
    private var past = Since(); private var written: Since? = null
    /** Without [at] it is being opened right now, and that ends everything, even when the clock was put back meanwhile. */
    private fun open(pkg: String, user: android.os.UserHandle, at: Long? = null) { val u = serial(user); val all = if (pkg == dialer()) Waits.CALLING + pkg else setOf(pkg); val was = past; for (p in all) { val w = Waits.key(p, u); past = past.opened(w, latest(w, at)) }; if (past !== was) soon() }
    private fun latest(w: String, at: Long?): Long { val t = at ?: System.currentTimeMillis(); return maxOf(t, past.came.values.filter { it.who == w && (at == null || it.at - t <= CLOCK) }.maxOfOrNull { it.at } ?: 0) }
    private fun dialer() = runCatching { getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
    /** Writes down what came, by what the shade holds now. */
    private fun account(all: List<Posted>) { val now = System.currentTimeMillis(); for (p in all) { val k = Since.sign(p.key); when (Waits.why(p, all)) { Waits.Why.COUNTS, Waits.Why.KNOWN -> past = past.here(k, Waits.key(p.pkg, p.user), p.at, p.wrote, p.quiet); Waits.Why.TUCKED, Waits.Why.PASSED -> { if (p.answered) past = past.settled(k) else if (past.came[k]?.gone.let { it == null || it == 0L }) past = past.here(k, Waits.key(p.pkg, p.user), p.at, p.wrote, p.quiet).missed(k, now) }; Waits.Why.HELD -> {}; else -> past = past.settled(k) } }
        past = past.trim(now); for (p in all) { val known = past.known(Since.sign(p.key)); if (known != p.known) here[p.key] = p.copy(known = known) }; if (past != written) { written = past; book.edit().putString("since", past.text()).apply() }; left.value = past.left() }
    /** Android moved something: an app was paused, a channel made quiet, Do not disturb began. */
    override fun onNotificationRankingUpdate(r: RankingMap?) { var new = false; for ((k, p) in here) { val n = rank(p, k, r); if (n != p) { here[k] = n; new = true } }; if (new || words) soon() }
    private fun active(): List<StatusBarNotification>? = runCatching { activeNotifications?.filterNotNull() }.getOrNull()
    /** Everything afresh. When Android doesn't answer, what was known stays. */
    private fun read() { val all = active() ?: return; fill(all); publish(all) }
    private fun fill(all: List<StatusBarNotification>) { val was = HashMap(here); here.clear(); for (s in all) here[s.key] = post(s, null).let { n -> was[s.key]?.let { if (n.quiet && !n.runs) n.copy(at = it.at, wrote = it.wrote) else n } ?: n }; past = past.only(all.map { Since.sign(it.key) }.toSet(), System.currentTimeMillis()) }
    /** The same, asked away from the screen's own thread. If something came or went meanwhile, that is newer, and it is asked once more. */
    private suspend fun again() { repeat(3) { val n = turns; val all = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { active() } ?: return; if (me !== this) return; if (n == turns) { fill(all); return publish(all) } } }
    private var turns = 0
    /** Apps often change several at once, and some every second. They are told together. */
    private fun soon() { if (!due) { due = true; hand.postDelayed(tell, 70) } }
    private var due = false
    /** When very much happens at once, Android can lose a word of it. So once it is calm again after something came or went, everything is looked at once more. */
    private val sure: Runnable = Runnable { scope.launch { again() } }; private val scope = kotlinx.coroutines.MainScope()
    private fun check() { hand.removeCallbacks(sure); hand.postDelayed(sure, 1500) }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    private fun publish(all: List<StatusBarNotification>? = null) { account(here.values.filter { it.pkg != packageName }); val now = here.values.filter { it.pkg != packageName }; val r = Waits.rows(now); rows.value = r; live.value = r.filter { it.n > 0 }.associate { Waits.key(it.pkg, it.user) to it.n }
        notes.value = if (!words) emptyList() else (all ?: active())?.let { l -> runCatching { l.filter { s -> s.packageName != packageName && (here[s.key] ?: post(s, null)).let { p -> Waits.why(p, now) !in HIDDEN } }.map { note(it) }.filter { it.title.isNotEmpty() || it.text.isNotEmpty() }.sortedWith(compareBy({ it.stays }, { -it.at })) }.getOrNull() } ?: notes.value }
    /** The short record of one notification. */
    private fun post(s: StatusBarNotification, r: RankingMap?): Posted { val n = s.notification; val e = n.extras; val top = e?.getInt(Notification.EXTRA_PROGRESS_MAX, 0) ?: 0
        val busy = e != null && (e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) || (top > 0 && e.getInt(Notification.EXTRA_PROGRESS, 0) < top))
        return rank(Posted(s.key, s.packageName, serial(s.user), s.groupKey ?: s.key, n.flags and Notification.FLAG_GROUP_SUMMARY != 0, n.flags and MADE != 0, n.number, n.flags and RUNNING != 0 || busy || n.category in RUNS, s.plays, passed = mark(s) in passed, answered = n.flags and ANSWERED != 0).let { if (it.runs || it.plays) it else it.copy(at = s.postTime, wrote = n.`when`.coerceAtLeast(0), quiet = n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0, known = here[s.key]?.known == true) }, s.key, r, n, s.isClearable) }
    private fun rank(p: Posted, key: String, r: RankingMap?, n: Notification? = null, goes: Boolean = false): Posted = runCatching { val x = Ranking(); if (!(r ?: currentRanking).getRanking(key, x)) p else p.copy(least = x.importance <= android.app.NotificationManager.IMPORTANCE_MIN, held = (Build.VERSION.SDK_INT >= 28 && (x.isSuspended || x.suppressedVisualEffects and UNSEEN != 0)), tucked = if (n == null) p.tucked else goes && tucked(n, x)) }.getOrDefault(p)
    /**
     * A chat that is in a bubble, or was: swiping its notification away takes it out of the shade, but Android keeps it for as long as it remembers the bubble, and
     * tells nobody that it went. It only marks it. An app can set the same mark by itself, which means nothing while its chats may not bubble.
     */
    private fun tucked(n: Notification, x: Ranking) = Build.VERSION.SDK_INT >= 29 && n.bubbleMetadata?.isNotificationSuppressed == true && (n.flags and Notification.FLAG_BUBBLE != 0 || x.canBubble())
    /** A notification at this moment, without anything it says or whom it is from. When its app changes it, it is another one. */
    private fun mark(s: StatusBarNotification) = Integer.toHexString("${s.key} ${s.postTime}".hashCode())
    private val passed by lazy { HashSet(book.getStringSet("passed", emptySet())!!) }; private val book by lazy { getSharedPreferences("alerts", 0) }
    /** Clears one, the way a swipe does. When Android keeps it, it isn't counted any more until its app changes it. Says whether it is gone. */
    private suspend fun away(key: String): Boolean { runCatching { cancelNotification(key) }; repeat(8) { kotlinx.coroutines.delay(200); if (key !in here) return true }
        val all = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { active() } ?: return false; val s = all.firstOrNull { it.key == key }; if (s != null) { passed.retainAll(all.map { mark(it) }.toSet()); passed += mark(s); book.edit().putStringSet("passed", HashSet(passed)).apply() }; read(); return s == null }
    /** One notification for the page that says what is counted: when it came and what kind it is. Never what it says. */
    class Piece(val key: String, val pkg: String, val user: Long, val at: Long, val why: Waits.Why, val kind: List<String>, val goes: Boolean, /** All that Android tells about it, for whoever has to find a fault. */ val raw: String)
    private suspend fun pieces(): List<Piece> { val all = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { active() } ?: return emptyList(); val now = all.filter { it.packageName != packageName }.map { it to (here[it.key] ?: post(it, null)) }; val l = now.map { it.second }
        return now.mapNotNull { (s, p) -> val why = Waits.why(p, l); if (why == Waits.Why.HEADING) null else Piece(s.key, p.pkg, p.user, s.postTime, why, kind(s, p), s.notification.flags and Notification.FLAG_ONGOING_EVENT == 0, raw(s, p)) }.sortedByDescending { it.at } }
    private fun raw(s: StatusBarNotification, p: Posted): String { val n = s.notification; val x = Ranking(); val has = runCatching { currentRanking.getRanking(s.key, x) }.getOrDefault(false); val v = Build.VERSION.SDK_INT; val f = { t: Long -> android.text.format.DateFormat.format("d MMM HH:mm", t) }
        return listOfNotNull("app ${s.packageName}", "Android $v", "flags 0x${Integer.toHexString(n.flags)}", "category ${n.category ?: "none"}", n.extras?.getString(Notification.EXTRA_TEMPLATE)?.substringAfterLast('$')?.let { "style $it" }, "group ${if (n.group == null) "none" else if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) "heading" else "member"}", if (v >= 24 && s.overrideGroupKey != null) "regrouped by Android" else null, "number ${n.number}", "visibility ${n.visibility}", "clearable ${s.isClearable}", "posted ${f(s.postTime)}", if (n.`when` > 0) "written ${f(n.`when`)}" else null, if (v >= 26 && n.timeoutAfter > 0) "timeout ${n.timeoutAfter / 1000}s" else null, "profile ${p.user}",
            if (!has) "no ranking" else "rank ${x.rank}, importance ${x.importance}, passes Do not disturb ${x.matchesInterruptionFilter()}, ambient ${x.isAmbient}", if (has && v >= 28) "hidden effects 0x${Integer.toHexString(x.suppressedVisualEffects)}, paused ${x.isSuspended}, badge ${x.canShowBadge()}, feeling ${x.userSentiment}" else null, if (has) x.channel?.let { "kind's importance ${it.importance}, on the lock screen ${it.lockscreenVisibility}" + (if (v >= 30) ", important chat ${it.isImportantConversation}" else "") } else null, if (has && v >= 30) "chat ${x.isConversation}" else null,
            if (v >= 29) "bubble ${n.flags and Notification.FLAG_BUBBLE != 0}, may bubble ${has && x.canBubble()}, has one ${n.bubbleMetadata != null}, hidden for it ${n.bubbleMetadata?.isNotificationSuppressed}" else null).joinToString(". ") }
    private fun kind(s: StatusBarNotification, p: Posted): List<String> { val n = s.notification; val x = Ranking(); val has = runCatching { currentRanking.getRanking(s.key, x) }.getOrDefault(false); val f = n.flags; val out = ArrayList<String>()
        // the name of the kind, as the app wrote it for Android's settings. A single chat has one named after the person: then it stays unsaid
        val ch = if (has) x.channel else null; val chat = Build.VERSION.SDK_INT >= 30 && has && x.isConversation
        if (p.user != 0L) out += "in a second profile"; if (chat) out += "A chat" else ch?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() && ch.id != android.app.NotificationChannel.DEFAULT_CHANNEL_ID && (Build.VERSION.SDK_INT < 30 || ch.conversationId == null) }?.let { out += "\"${it.take(40)}\"" }
        if (Build.VERSION.SDK_INT >= 29 && f and Notification.FLAG_BUBBLE != 0) out += "in a bubble"; if (f and ANSWERED != 0) out += "kept since you answered it"; if (p.heading) out += "the heading of a group"; if (has && x.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT) out += "silent"; if (!s.isClearable) out += "can't be swiped away"; if (p.number > 1) out += "says it stands for ${p.number}"
        return out }
    private val serials = HashMap<android.os.UserHandle, Long>()
    private fun serial(u: android.os.UserHandle) = if (u == android.os.Process.myUserHandle()) 0L else serials.getOrPut(u) { runCatching { getSystemService(android.os.UserManager::class.java)!!.getSerialNumberForUser(u) }.getOrDefault(0L).coerceAtLeast(0L) }
    /** One app with something waiting: how much, and the newest of it. */
    class Wait(val pkg: String, val user: android.os.UserHandle, val n: Int, val key: String, val open: PendingIntent?, val stays: Boolean, val title: String, val text: String)
    private fun waiting(say: Boolean): List<Wait> { val all = active() ?: return emptyList(); val now = here.values.toList(); return all.filter { s -> s.packageName != packageName && here[s.key]?.let { Waits.counts(it, now) } == true }.groupBy { it.packageName to it.user }.map { (k, l) -> val s = l.maxByOrNull { it.postTime }!!; val t = if (say) note(s) else null
        s.postTime to Wait(s.packageName, s.user, live.value[Waits.key(k.first, serial(k.second))] ?: l.size, s.key, s.notification.contentIntent, s.notification.flags and Notification.FLAG_AUTO_CANCEL == 0, t?.title ?: "", t?.text?.substringAfterLast('\n') ?: "") }.sortedByDescending { it.first }.map { it.second } }
    private fun note(s: StatusBarNotification): Note { val n = s.notification; val e = n.extras ?: Bundle(); fun t(k: String) = e.getCharSequence(k)?.toString()?.trim() ?: ""
        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") { it.toString() }?.trim() ?: ""
        val talk = runCatching { @Suppress("DEPRECATION") e.getParcelableArray(Notification.EXTRA_MESSAGES)?.mapNotNull { m -> (m as? Bundle)?.let { b -> val who = b.getCharSequence("sender")?.toString() ?: ""; b.getCharSequence("text")?.toString()?.let { if (who.isEmpty()) it else "$who: $it" } } }?.takeLast(4)?.joinToString("\n") }.getOrNull() ?: ""
        val top = e.getInt(Notification.EXTRA_PROGRESS_MAX, 0); val now = e.getInt(Notification.EXTRA_PROGRESS, 0)
        return Note(s.key, s.packageName, t(Notification.EXTRA_CONVERSATION_TITLE).ifEmpty { t(Notification.EXTRA_TITLE) }.take(120), talk.ifEmpty { t(Notification.EXTRA_BIG_TEXT).ifEmpty { lines.ifEmpty { t(Notification.EXTRA_TEXT) } } }.take(1200), if (n.`when` > 0) n.`when` else s.postTime, !s.isClearable, n.contentIntent,
            n.actions?.mapNotNull { a -> val run = a.actionIntent ?: return@mapNotNull null; val label = a.title?.toString()?.trim() ?: ""; if (label.isEmpty()) null else Note.Act(label.take(30), run, a.remoteInputs?.firstOrNull { it.allowFreeFormInput }) }?.take(3) ?: emptyList(), if (top > 0) (now / top.toFloat()).coerceIn(0f, 1f) else null, s.user, s.plays, talk.isNotEmpty()) }
    private val StatusBarNotification.plays get() = notification.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

    companion object {
        private var me: Alerts? = null
        /** Whether Android is telling us right now. */
        val on = MutableStateFlow(false)
        /** Whether what is told now is news. Right after Android begins to tell, it is what waited already. */
        val fresh get() = android.os.SystemClock.elapsedRealtime() - since > 2500
        private var since = 0L
        /** Every app that has something in the shade: how much of it counts, and why the rest doesn't. */
        val rows = MutableStateFlow<List<Waits.Row>>(emptyList())
        private val HIDDEN = setOf(Waits.Why.HEADING, Waits.Why.HELD, Waits.Why.LEAST, Waits.Why.TUCKED)
        /** A heading that Android put over notifications of an app that didn't group them itself. */
        private const val MADE = 0x400
        /** Since Android 15 one that was answered stays for a while although its app took it away. */
        private const val ANSWERED = 0x10000
        /** How far a clock may be off without anything being taken for new. */
        private const val CLOCK = 5000L
        /** Ongoing, a service in the foreground, or a transfer someone started. Since Android 13 those can be swiped away, but they still only say that something runs. */
        private const val RUNNING = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or 0x8000
        /** What says so by its kind alone. Not calls and downloads: a missed call and a finished file are of those kinds, too, and they wait. */
        private val RUNS = setOf(Notification.CATEGORY_SERVICE, Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_TRANSPORT, "stopwatch", "location_sharing")
        private const val UNSEEN = android.app.NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE or android.app.NotificationManager.Policy.SUPPRESSED_EFFECT_NOTIFICATION_LIST
        /** Home is back: looks once at everything, in case something was missed. When Android has stopped telling us although it may, it is asked to begin again. */
        suspend fun look(c: Context) { val m = me; if (m != null) m.again() else if (allowed(c)) runCatching { NotificationListenerService.requestRebind(name(c)) } }
        /** Package and profile ([Waits.key]) to how many things wait. */
        val live = MutableStateFlow<Map<String, Int>>(emptyMap())
        /** The same apps to what came since they were last opened. */
        val left = MutableStateFlow<Map<String, Left>>(emptyMap())
        /** What waits, for the launcher's own shade. Empty while that is off. */
        val notes = MutableStateFlow<List<Note>>(emptyList())
        private var words = false
        /** The colour an app gave a notification that just arrived, 0 when it gave none. Nothing else about it. Only while [rings] is on. */
        val arrived = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 4, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
        @Volatile var rings = false
        fun words(on: Boolean) { if (words == on) return; words = on; me?.read() ?: run { notes.value = emptyList() } }
        fun diary() { me?.catchUp() }
        suspend fun clear(key: String): Boolean = me?.away(key) ?: false
        suspend fun pieces(): List<Piece> = me?.pieces() ?: emptyList()
        /** Clears one. With [read], because it was opened from here. */
        fun dismiss(key: String, read: Boolean = false) { runCatching { me?.let { if (read) it.taken = key; it.cancelNotification(key) } } }
        /** An app was opened from here. */
        fun opened(pkg: String, user: android.os.UserHandle) { me?.open(pkg, user) }
        /** From when on somebody has to look up which apps were opened. Null when nothing depends on it. */
        fun oldest(): Long? = me?.past?.let { p -> p.came.values.filter { it.at > (p.opened[it.who] ?: 0) }.minOfOrNull { it.at } }
        /** Which apps were in front, and until when, as Android remembers it for whoever has usage access. */
        fun fronts(all: Map<String, Long>) { val m = me ?: return; for ((p, t) in all) m.open(p, android.os.Process.myUserHandle(), t) }
        /** Forgets what came for an app, as if it had been opened. */
        fun forget(whose: String) { val m = me ?: return; m.past = m.past.opened(whose, m.latest(whose, null)); m.soon() }
        /** What the notification of the player [pkg] opens, and whose app it is. */
        fun player(pkg: String): Pair<PendingIntent?, android.os.UserHandle> = runCatching { me?.activeNotifications?.firstOrNull { it.packageName == pkg && it.notification.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true } }.getOrNull().let { it?.notification?.contentIntent to (it?.user ?: android.os.Process.myUserHandle()) }
        /** Which apps have something waiting, the newest first, asked for while the ring's card is open. What they say is only looked at with [say], and never kept. */
        fun waiting(say: Boolean): List<Wait> = runCatching { me?.waiting(say) }.getOrNull() ?: emptyList()
        /** What the notification of a running call opens. */
        fun call(): PendingIntent? = runCatching { me?.activeNotifications?.firstOrNull { it.notification.category == Notification.CATEGORY_CALL }?.notification?.contentIntent }.getOrNull()
        fun clear() { runCatching { me?.cancelAllNotifications() } }
        /** Answers from the shade, the way Android's own does. */
        fun reply(c: Context, a: Note.Act, words: String): Boolean = runCatching { val r = a.reply!!; val i = Intent(); RemoteInput.addResultsToIntent(arrayOf(r), i, Bundle().apply { putCharSequence(r.resultKey, words) }); a.run.send(c, 0, i); true }.getOrDefault(false)
        val count get() = live.value.values.sum()
        fun name(c: Context) = ComponentName(c, Alerts::class.java)
        fun allowed(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.split(':')?.any { ComponentName.unflattenFromString(it) == name(c) } == true
    }
}
