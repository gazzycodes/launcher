package com.urujlabs.unplain.data

import com.urujlabs.unplain.service
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One app someone can open. [key] stays the same across restarts and updates, and tells a work app from its personal twin. */
class App(val component: ComponentName, val user: UserHandle, label: CharSequence?, private val flags: Int, val serial: Long, val main: Boolean, val quiet: Boolean = false, val frozen: Boolean = false, val installed: Long = 0, val icon: () -> Drawable?) {
    constructor(i: LauncherActivityInfo, serial: Long, main: Boolean, quiet: Boolean) : this(i.componentName, i.user, if (i.componentName.packageName == com.urujlabs.unplain.Old.PKG) "Old ${i.label}" else i.label, i.applicationInfo.flags, serial, main, quiet, false, i.firstInstallTime, { i.getIcon(480) })
    val pkg: String = component.packageName
    val key = "$pkg/${component.className}#$serial"
    val name: String = label?.toString()?.trim()?.ifEmpty { null } ?: pkg
    /** Its package and profile, as waiting notifications are counted. */
    val whose = com.urujlabs.unplain.core.Waits.key(pkg, if (main) 0L else serial)
    val system get() = flags and ApplicationInfo.FLAG_SYSTEM != 0
}

/** The apps on the phone, kept up to date by Android itself. Nothing is polled. */
class Apps(private val ctx: Context, private val scope: CoroutineScope) {
    private val la = ctx.service(LauncherApps::class.java); private val um = ctx.service(UserManager::class.java)
    private val _all = MutableStateFlow<List<App>?>(null)
    /** Null until the first read is done. */
    val all: StateFlow<List<App>?> = _all
    /** Called with a package whose icon may have changed. */
    var onChanged: (String) -> Unit = {}

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String, u: UserHandle) = load(p); override fun onPackageAdded(p: String, u: UserHandle) = load(p); override fun onPackageChanged(p: String, u: UserHandle) = load(p)
        override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = load(null); override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = load(null)
        override fun onPackagesSuspended(p: Array<out String>, u: UserHandle) = load(null); override fun onPackagesUnsuspended(p: Array<out String>, u: UserHandle) = load(null)
    }
    fun start() { runCatching { la.registerCallback(callback, Handler(Looper.getMainLooper())) }; load(null) }

    fun load(changed: String?) { changed?.let { onChanged(it) }; scope.launch(Dispatchers.IO) { read()?.let { _all.value = it } } }
    /** Packages this launcher turned off. Android leaves them out of its list, so they are looked up one by one. */
    var off: () -> Set<String> = { emptySet() }
    private fun frozen(serial: Long, u: UserHandle): List<App> { val pm = ctx.packageManager; return off().flatMap { p -> runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(p), android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS).filter { !it.activityInfo.applicationInfo.enabled && it.activityInfo.enabled }.map { r -> App(ComponentName(p, r.activityInfo.name), u, r.loadLabel(pm), r.activityInfo.applicationInfo.flags, serial, true, frozen = true) { r.loadIcon(pm) } } }.getOrDefault(emptyList()) } }
    private fun read(): List<App>? = runCatching {
        val me = Process.myUserHandle()
        la.profiles.flatMap { u -> val quiet = runCatching { um.isQuietModeEnabled(u) }.getOrDefault(false); val serial = um.getSerialNumberForUser(u); runCatching { la.getActivityList(null, u) }.getOrDefault(emptyList()).map { App(it, serial, u == me, quiet) } + if (u == me) frozen(serial, u) else emptyList() }
            .filter { it.pkg != ctx.packageName }.distinctBy { it.key }.sortedBy { com.urujlabs.unplain.core.Search.fold(it.name) }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** Whether an app is really gone, as opposed to being on a card or in a profile that is off for now. */
    fun isGone(key: String): Boolean {
        if (all.value?.any { it.key == key } == true) return false
        val pkg = key.substringBefore('/'); val u = key.substringAfter('#', "").toLongOrNull()?.let { um.getUserForSerialNumber(it) } ?: return true
        if (runCatching { um.isQuietModeEnabled(u) }.getOrDefault(false) || !um.isUserUnlocked(u)) return false
        val from = { runCatching { la.getApplicationInfo(pkg, android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES, u) }.getOrNull() ?: if (u == Process.myUserHandle()) runCatching { ctx.packageManager.getApplicationInfo(pkg, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS) }.getOrNull() else null }
        return runCatching { from()?.let { it.flags and ApplicationInfo.FLAG_INSTALLED == 0 || (it.enabled && la.getActivityList(pkg, u).isEmpty()) } ?: true }.getOrDefault(true)
    }

    fun open(a: App, from: Rect?): Boolean = runCatching { la.startMainActivity(a.component, a.user, from, options(from)); Alerts.opened(a.pkg, a.user); true }.getOrDefault(false)
    private fun options(from: Rect?): Bundle? = null.takeIf { from == null } ?: ActivityOptions.makeBasic().toBundle()
    fun details(a: App, from: Rect?) = runCatching { la.startAppDetailsActivity(a.component, a.user, from, null) }.isSuccess
    fun uninstall(a: App) = runCatching { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")).putExtra(Intent.EXTRA_USER, a.user).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    fun limit(a: App) = start(Intent("android.settings.action.APP_USAGE_SETTINGS").putExtra(Intent.EXTRA_PACKAGE_NAME, a.pkg)) || details(a, null)
    fun start(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** An app's own shortcuts. Android only gives these to the phone's current home app. */
    fun shortcuts(a: App): List<ShortcutInfo> = runCatching {
        if (!la.hasShortcutHostPermission()) return emptyList()
        la.getShortcuts(LauncherApps.ShortcutQuery().setPackage(a.pkg).setActivity(a.component).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED), a.user)?.filter { it.isEnabled }?.distinctBy { it.id }?.sortedBy { it.rank }?.take(4) ?: emptyList()
    }.getOrDefault(emptyList())
    fun openShortcut(s: ShortcutInfo, from: Rect?) = runCatching { la.startShortcut(s, from, null); Alerts.opened(s.`package`, s.userHandle) }.isSuccess

    /** A first set of apps for a home screen nobody has arranged yet: the phone's own phone, messages, camera and browser, then what is used most. */
    fun suggest(all: List<App>, used: Map<String, Long>): List<String> {
        val pm = ctx.packageManager; fun of(i: Intent) = runCatching { pm.resolveActivity(i, 0)?.activityInfo?.packageName }.getOrNull()
        val basics = listOfNotNull(runCatching { ctx.service(TelecomManager::class.java).defaultDialerPackage }.getOrNull(), runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull(), of(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)), of(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))))
        val wanted = listOf("com.whatsapp", "com.google.android.apps.maps", "com.google.android.gm", "com.google.android.apps.photos", "com.google.android.youtube", "com.spotify.music", "com.google.android.calendar", "com.google.android.deskclock", "com.google.android.calculator", "com.google.android.keep", "com.android.vending", "com.android.settings", "com.google.android.apps.nbu.files")
        val mine = all.filter { it.main && it.pkg != com.urujlabs.unplain.Old.PKG }; val byPkg = mine.groupBy { it.pkg }; val most = mine.sortedByDescending { used[it.pkg] ?: 0 }.filter { (used[it.pkg] ?: 0) > 60_000 }.map { it.pkg }
        return (basics + most + wanted + mine.filter { !it.system }.map { it.pkg } + mine.map { it.pkg }).distinct().mapNotNull { byPkg[it]?.first()?.key }.take(20)
    }
    fun home(): String? = runCatching { ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
    /** The phone's other home screens, for leaving or for an emergency. */
    fun otherHomes(): List<ComponentName> = runCatching { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }.filter { it.packageName != ctx.packageName && !it.className.contains("FallbackHome") } }.getOrDefault(emptyList())
    fun chooseHome() = start(Intent(Settings.ACTION_HOME_SETTINGS))
}
