package com.uruj.launcher

import android.app.ActivityOptions
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import com.uruj.launcher.core.Fuse
import com.uruj.launcher.data.Alerts
import com.uruj.launcher.data.App
import kotlinx.coroutines.flow.MutableStateFlow

/** What two apps can do together. Everything here is an ordinary thing any app may ask Android for. */
class Fusion(private val c: Context, private val desk: Desk) {
    private val pm = c.packageManager
    private fun who(i: Intent): Set<String> = runCatching { pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.toSet() }.getOrDefault(emptySet())
    /** Asked anew now and then, because apps come and go. */
    private class Known(val at: Long, val of: Map<Fuse.Is, Set<String>>); private var known: Known? = null
    private fun known(): Map<Fuse.Is, Set<String>> { val now = android.os.SystemClock.elapsedRealtime(); known?.takeIf { now - it.at < 60_000 }?.let { return it.of }
        val music = runCatching { pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).map { it.serviceInfo.packageName }.toSet() }.getOrDefault(emptySet()); val text = who(Intent(Intent.ACTION_SEND).setType("text/plain")); val sms = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull(); val cam = who(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        return mapOf(Fuse.Is.MUSIC to music, Fuse.Is.CLOCK to who(Intent(AlarmClock.ACTION_SHOW_ALARMS)) + who(Intent(AlarmClock.ACTION_SET_TIMER)), Fuse.Is.CHAT to text, Fuse.Is.PHONE to who(Intent(Intent.ACTION_DIAL)) + who(Intent(Intent.ACTION_VIEW, Uri.parse("content://contacts/people"))), Fuse.Is.CAMERA to cam, Fuse.Is.CALENDAR to desk.phone.calendars, Fuse.Is.MAPS to who(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=home")))).also { known = Known(now, it) } }
    fun traits(a: App) = of(a)
    private fun of(a: App): Set<Fuse.Is> { val k = known(); val s = k.filterValues { a.pkg in it }.keys.toMutableSet(); val kind = runCatching { pm.getApplicationInfo(a.pkg, 0).category }.getOrDefault(-1); if (kind == ApplicationInfo.CATEGORY_AUDIO || desk.playing?.pkg == a.pkg) s += Fuse.Is.MUSIC
        // many apps take text. A chat is one that is about people, or that has people to write to
        if (Fuse.Is.CHAT in s && !(kind == ApplicationInfo.CATEGORY_SOCIAL || a.pkg == runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull() || people(a).any { isPerson(it) })) s -= Fuse.Is.CHAT; return s }
    /** What would come out if [a] were dropped on [b]. Nothing where they can't be put together at all. */
    fun offers(a: String, b: String): List<Fuse.Offer> { val f = desk.seen.folders[b]; if (f != null) return if (f.fuse != null) emptyList() else listOf(Fuse.Offer(Fuse.FOLDER, f.name, "Goes in there too")); val x = desk.app(a) ?: return emptyList(); val y = desk.app(b) ?: return emptyList(); return Fuse.offers(of(x), x.name, of(y), y.name, pairs && x.main && y.main) }
    /** Android lets a home screen like ours open two apps side by side only on tablets and unfolded phones, from version 12L on. On ordinary phones it just opens one after the other, so there it is never offered. */
    val pairs get() = Build.VERSION.SDK_INT >= 32 && c.resources.configuration.smallestScreenWidthDp >= 600

    // ---- people ----
    /** The conversations an app offers to a home screen. */
    fun people(a: App): List<ShortcutInfo> = runCatching { val la = c.service(LauncherApps::class.java); if (!la.hasShortcutHostPermission()) return emptyList(); la.getShortcuts(LauncherApps.ShortcutQuery().setPackage(a.pkg).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or (if (Build.VERSION.SDK_INT >= 30) LauncherApps.ShortcutQuery.FLAG_MATCH_CACHED else 0)), a.user)?.filter { it.isEnabled }?.distinctBy { it.id }?.sortedBy { it.rank } }.getOrNull() ?: emptyList()
    private fun isPerson(s: ShortcutInfo) = s.categories?.any { "SHARE" in it || "CONVERSATION" in it || "MESSAGE" in it } == true || (Build.VERSION.SDK_INT >= 30 && s.isCached)
    fun face(s: ShortcutInfo, px: Int = 256): Bitmap? = runCatching { c.service(LauncherApps::class.java).getShortcutIconDrawable(s, 480)?.let { d -> Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, px, px); d.draw(Canvas(it)) } } }.getOrNull()
    /** Android forgets a person nobody wrote to for a while, unless the home screen holds on to them. */
    fun keep() { runCatching { val la = c.service(LauncherApps::class.java); if (!la.hasShortcutHostPermission()) return; val s = desk.store.state.value; for ((pkg, l) in s.folders.values.filter { it.fuse == Fuse.PERSON }.mapNotNull { f -> f.apps.mapNotNull { desk.app(it) }.firstOrNull { a -> people(a).any { it.id == f.with } }?.let { it to f.with!! } }.groupBy({ it.first }, { it.second })) la.pinShortcuts(pkg.pkg, l.distinct(), pkg.user) } }

    // ---- using them ----
    fun pair(a: App, b: App, from: android.app.Activity): Boolean = runCatching {
        fun go(x: App) = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(x.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        from.startActivity(go(a)); from.startActivity(go(b).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT), ActivityOptions.makeBasic().toBundle()); true }.getOrDefault(false)
    fun way(): Boolean? { val (t, at) = desk.phone.place() ?: return null; return desk.apps.start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(at))).putExtra("title", t)) }
    fun hand(chat: App, photo: Uri): Boolean = runCatching { c.startActivity(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, photo).setPackage(chat.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", photo) }); true }.getOrDefault(false)
}

/** Stops what is playing after a while. It counts while something plays, when the phone is awake anyway, and wakes nothing. */
object Sleep {
    /** When the music stops, as the phone's clock says it, or 0. */
    val until = MutableStateFlow(0L); private val hand = Handler(Looper.getMainLooper()); private var app: Context? = null
    private val end = Runnable { until.value = 0; app?.let { c -> playing(c).forEach { it.transportControls.pause() } } }
    private fun playing(c: Context): List<MediaController> = runCatching { c.service(MediaSessionManager::class.java).getActiveSessions(Alerts.name(c)).filter { it.playbackState?.state == PlaybackState.STATE_PLAYING } }.getOrDefault(emptyList())
    fun start(c: Context, minutes: Int) = begin(c, minutes * 60_000L)
    fun begin(c: Context, ms: Long) { app = c.applicationContext; hand.removeCallbacks(end); until.value = System.currentTimeMillis() + ms; hand.postDelayed(end, ms) }
    fun stop() { hand.removeCallbacks(end); until.value = 0 }
    fun left(now: Long = System.currentTimeMillis()) = until.value.let { if (it <= now) 0 else ((it - now + 59_999) / 60_000).toInt() }
}
