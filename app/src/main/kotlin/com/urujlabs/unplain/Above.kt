package com.urujlabs.unplain

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

/**
 * Keeps what is drawn over other apps in place. The usual way is Android's plain permission to display over other apps. Only when someone turned on the
 * accessibility extras does the service draw instead, because then taps reach the ring itself and the status bar's corner. When that is turned off again, the plain way takes over.
 */
object Above {
    private var mine: Over? = null
    fun can(c: Context) = Settings.canDrawOverlays(c)
    /** Whether anything can be drawn over other apps right now, either way. */
    fun ready(c: Context) = (Hands.on || can(c)) && !Old.draws(c)
    /** While the old Unplain still draws its own, ours rest. They come by themselves once it is gone. */
    fun check(c: Context) { val app = c.applicationContext; Hands.check(); val want = !Hands.on && can(app) && !Old.draws(app); if (want && mine == null) mine = Over(app, null).also { it.start() } else if (!want) { mine?.stop(); mine = null } }
    fun turned() { mine?.turned() }
    /** Plays a pretend call on the camera ring. */
    fun demo() { (Hands.over() ?: mine)?.demo() }
    /** Shows the edge lights on the real screen: [act] is one of Lights' NOTE, RINGS and POWER. */
    fun lights(act: Int) { (Hands.over() ?: mine)?.lights(act) }
    val lit get() = (Hands.over() ?: mine)?.lit == true
    /** The launcher's own shade, over whatever is open. */
    fun shade(): Boolean = (Hands.over() ?: mine)?.let { it.drop(); true } ?: false
    /** Closes whatever is open over other apps, because someone went home. */
    fun tidy() { (Hands.over() ?: mine)?.tidy() }
    /** What is open over other apps right now. */
    fun open(): List<String> = (Hands.over() ?: mine)?.open() ?: emptyList()
    /** Things only the accessibility service can do. */
    fun act(what: Int): Boolean = Hands.act(what)
    /** Locks the phone. With Shizuku it is the same as the power button. Without it, it takes the accessibility extras. */
    fun lock(c: Context): Boolean = (c.applicationContext as LauncherApp).desk.sleep() || (Build.VERSION.SDK_INT >= 28 && act(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN))
    fun home(c: Context) = runCatching { c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}
