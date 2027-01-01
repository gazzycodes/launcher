package com.urujlabs.unplain

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Unplain as it was called to Android until build 13. An app can't change that name, so the one under the new name is a second app to Android,
 * and the old one keeps its setup to itself. This knows the old one, so that it can hand its setup over in a backup and then leave.
 */
object Old {
    /** What the old app is called, and the class of its home. The test version looks for the old test version. */
    val PKG = "com.uruj.launcher" + BuildConfig.APPLICATION_ID.substringAfter("com.urujlabs.unplain", ""); private const val HOME = "com.uruj.launcher.MainActivity"
    private fun info(c: Context): ApplicationInfo? = runCatching { c.packageManager.getApplicationInfo(PKG, 0) }.getOrNull()
    fun here(c: Context) = info(c) != null
    /** Whether the old one can still draw its ring, lights, panel and shade. Then ours wait, so that nobody sees two of each. */
    fun draws(c: Context) = info(c)?.let { it.enabled && it.flags and ApplicationInfo.FLAG_STOPPED == 0 } == true
    fun open(c: Context) = runCatching { c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName(PKG, HOME)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    /** Android asks before it removes anything, and only it can. */
    fun remove(c: Context) = runCatching { c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$PKG")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    /** Whether Shizuku is on the phone. Without it the old one's power tools can't have changed anything. */
    fun powers(c: Context) = runCatching { c.packageManager.getApplicationInfo(com.urujlabs.unplain.power.ShizukuShell.PKG, 0) }.isSuccess
    /** Apps out of [keys] that are switched off. The old one may have frozen them, and Android tells nobody who did. */
    fun frozen(c: Context, keys: Collection<String>): List<String> = keys.map { it.substringBefore('/') }.distinct().filter { p -> runCatching { c.packageManager.getApplicationEnabledSetting(p) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER }.getOrDefault(false) }

    /** How far someone is with moving in. [fresh] means that they chose to start anew. */
    data class Move(/** When the old setup came in, 0 for not yet. */ val came: Long = 0, /** They looked at home and said that it is all there. */ val sure: Boolean = false, val fresh: Boolean = false, /** The reminder on home was put away. */ val later: Boolean = false, /** When the backup that came in was saved, 0 if its folder doesn't say. */ val of: Long = 0)
    private val _move = MutableStateFlow(Move()); val move: StateFlow<Move> = _move; private var read = false
    private fun book(c: Context) = c.getSharedPreferences("move", 0)
    fun start(c: Context) { if (read) return; read = true; book(c).let { _move.value = Move(it.getLong("came", 0), it.getBoolean("sure", false), it.getBoolean("fresh", false), it.getBoolean("later", false), it.getLong("of", 0)) } }
    /** Written at once, so a phone that stops in the middle goes on from there. */
    fun set(c: Context, f: (Move) -> Move) { val m = f(_move.value); _move.value = m; book(c).edit().putLong("came", m.came).putBoolean("sure", m.sure).putBoolean("fresh", m.fresh).putBoolean("later", m.later).putLong("of", m.of).commit() }
}
