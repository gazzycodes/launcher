package com.uruj.launcher.data

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/** One notification as the launcher's own shade shows it. It lives in memory only, for as long as Android shows it. */
class Note(val key: String, val pkg: String, val title: String, val text: String, val at: Long, val stays: Boolean, val open: PendingIntent?, val acts: List<Act>, val progress: Float?, val user: android.os.UserHandle = android.os.Process.myUserHandle(), /** What a player shows about itself. */ val media: Boolean = false, /** A conversation: its newest words are at the end. */ val talk: Boolean = false) {
    /** Something the notification offers to do. With [reply], it wants words first. */
    class Act(val label: String, val run: PendingIntent, val reply: RemoteInput?)
    override fun equals(other: Any?) = other is Note && other.key == key && other.title == title && other.text == text && other.at == at && other.progress == progress && other.acts.map { it.label } == acts.map { it.label }
    override fun hashCode() = key.hashCode()
}

/** Knows which apps have a notification waiting, for the badges. What notifications say is only looked at while the launcher's own shade, Peek or news on large apps is switched on, or for the ring's card when that is asked for, and is never kept. */
class Alerts : NotificationListenerService() {
    override fun onListenerConnected() { me = this; read(); catchUp() }
    /** After a pause, or when Rewind is switched on: what waits now is written down, and what went meanwhile is closed. */
    private fun catchUp() { if (!Diary.on) return; val all = runCatching { activeNotifications?.filterNotNull() }.getOrNull() ?: return; Diary.sync(this, all.map { it.key }.toSet()); all.forEach { keep(it) } }
    private fun keep(s: StatusBarNotification) { if (Diary.on && s.packageName != packageName && !s.sums && !quiet(s.key)) Diary.came(this, note(s), Diary.secret(s.notification)) }
    override fun onListenerDisconnected() { me = null; live.value = emptyMap(); notes.value = emptyList() }
    /** Something new that Android itself would sound or show: not a quiet one, not an update that asked not to alert again, and nothing Do not disturb holds back. */
    override fun onNotificationPosted(n: StatusBarNotification?, r: RankingMap?) { read(); n?.let { keep(it) }; if (n == null || !rings || !n.isClearable || n.sums || n.packageName == packageName) return; val before = seen.put(n.key, n.postTime); if (before != null && (n.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 || n.postTime - before < 8000)) return; if (seen.size > 200) seen.clear()
        val loud = runCatching { val x = Ranking(); (r ?: currentRanking).getRanking(n.key, x) && x.matchesInterruptionFilter() && x.importance >= android.app.NotificationManager.IMPORTANCE_DEFAULT && !(Build.VERSION.SDK_INT >= 28 && x.isSuspended) }.getOrDefault(true); if (loud) arrived.tryEmit(n.notification.color and 0xffffff) }
    private val seen = HashMap<String, Long>()
    override fun onNotificationRemoved(n: StatusBarNotification?) { n?.let { seen.remove(it.key); Diary.went(this, it.key) }; read() }; override fun onNotificationRankingUpdate(r: RankingMap?) { if (words) read() }
    private fun read() {
        val all = runCatching { activeNotifications?.filterNotNull() }.getOrNull() ?: emptyList()
        live.value = all.filter { it.isClearable && !it.sums }.groupBy { it.packageName }.mapValues { (_, l) -> l.sumOf { it.notification.number.coerceIn(1, 999) } }
        notes.value = if (!words) emptyList() else runCatching { all.filter { s -> s.packageName != packageName && (!s.sums || all.none { it !== s && it.groupKey == s.groupKey }) && !quiet(s.key) }.map { note(it) }.filter { it.title.isNotEmpty() || it.text.isNotEmpty() }.sortedWith(compareBy({ it.stays }, { -it.at })) }.getOrDefault(emptyList())
    }
    /** One app with something waiting: how much, and the newest of it. */
    class Wait(val pkg: String, val user: android.os.UserHandle, val n: Int, val key: String, val open: PendingIntent?, val stays: Boolean, val title: String, val text: String)
    private fun waiting(say: Boolean): List<Wait> { val all = activeNotifications?.filterNotNull() ?: return emptyList(); return all.filter { s -> s.isClearable && s.packageName != packageName && !s.plays && (!s.sums || all.none { it !== s && it.groupKey == s.groupKey && !it.sums }) && !quiet(s.key) }.groupBy { it.packageName to it.user }.map { (_, l) -> val s = l.maxByOrNull { it.postTime }!!; val t = if (say) note(s) else null
        s.postTime to Wait(s.packageName, s.user, l.sumOf { it.notification.number.coerceIn(1, 999) }, s.key, s.notification.contentIntent, s.notification.flags and Notification.FLAG_AUTO_CANCEL == 0, t?.title ?: "", t?.text?.substringAfterLast('\n') ?: "") }.sortedByDescending { it.first }.map { it.second } }
    private val StatusBarNotification.sums get() = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
    /** Android keeps these out of sight too. */
    private fun quiet(key: String): Boolean = runCatching { val r = Ranking(); currentRanking.getRanking(key, r) && (r.importance <= 1 || (Build.VERSION.SDK_INT >= 28 && r.isSuspended)) }.getOrDefault(false)
    private fun note(s: StatusBarNotification): Note { val n = s.notification; val e = n.extras ?: Bundle(); fun t(k: String) = e.getCharSequence(k)?.toString()?.trim() ?: ""
        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") { it.toString() }?.trim() ?: ""
        val talk = runCatching { @Suppress("DEPRECATION") e.getParcelableArray(Notification.EXTRA_MESSAGES)?.mapNotNull { m -> (m as? Bundle)?.let { b -> val who = b.getCharSequence("sender")?.toString() ?: ""; b.getCharSequence("text")?.toString()?.let { if (who.isEmpty()) it else "$who: $it" } } }?.takeLast(4)?.joinToString("\n") }.getOrNull() ?: ""
        val top = e.getInt(Notification.EXTRA_PROGRESS_MAX, 0); val now = e.getInt(Notification.EXTRA_PROGRESS, 0)
        return Note(s.key, s.packageName, t(Notification.EXTRA_CONVERSATION_TITLE).ifEmpty { t(Notification.EXTRA_TITLE) }.take(120), talk.ifEmpty { t(Notification.EXTRA_BIG_TEXT).ifEmpty { lines.ifEmpty { t(Notification.EXTRA_TEXT) } } }.take(1200), if (n.`when` > 0) n.`when` else s.postTime, !s.isClearable, n.contentIntent,
            n.actions?.mapNotNull { a -> val run = a.actionIntent ?: return@mapNotNull null; val label = a.title?.toString()?.trim() ?: ""; if (label.isEmpty()) null else Note.Act(label.take(30), run, a.remoteInputs?.firstOrNull { it.allowFreeFormInput }) }?.take(3) ?: emptyList(), if (top > 0) (now / top.toFloat()).coerceIn(0f, 1f) else null, s.user, s.plays, talk.isNotEmpty()) }
    private val StatusBarNotification.plays get() = notification.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

    companion object {
        private var me: Alerts? = null
        /** Package to how many things wait: what each notification says it stands for, or one. */
        val live = MutableStateFlow<Map<String, Int>>(emptyMap())
        /** What waits, for the launcher's own shade. Empty while that is off. */
        val notes = MutableStateFlow<List<Note>>(emptyList())
        private var words = false
        /** The colour an app gave a notification that just arrived, 0 when it gave none. Nothing else about it. Only while [rings] is on. */
        val arrived = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 4, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
        @Volatile var rings = false
        fun words(on: Boolean) { if (words == on) return; words = on; me?.read() ?: run { notes.value = emptyList() } }
        fun diary() { me?.catchUp() }
        fun dismiss(key: String) { runCatching { me?.cancelNotification(key) } }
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
