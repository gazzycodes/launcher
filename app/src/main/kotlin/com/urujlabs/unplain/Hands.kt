package com.urujlabs.unplain

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Optional extras: locking the phone with a gesture, screenshots from the edge panel, and taps right on the camera ring. Nothing else needs it.
 * It can't see what is on the screen: it asks Android for no content at all. Some payment apps refuse to work while any such service is on, so it can be turned off in one press.
 */
class Hands : AccessibilityService() {
    private var over: Over? = null
    override fun onServiceConnected() { me = this; over?.stop(); over = null; Above.check(this) }
    private fun draw() { val want = !Old.draws(this); if (want && over == null) over = Over(this, this).also { it.start() } else if (!want) { over?.stop(); over = null } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); over?.turned() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {} ; override fun onInterrupt() {}
    override fun onUnbind(i: android.content.Intent?): Boolean { end(); return super.onUnbind(i) }
    override fun onDestroy() { end(); super.onDestroy() }
    private fun end() { over?.stop(); over = null; if (me === this) { me = null; Above.check(this) } }
    companion object {
        private var me: Hands? = null
        val on get() = me != null
        fun over() = me?.over
        /** Draws, or rests while the old Unplain does. */
        fun check() { me?.draw() }
        fun act(what: Int) = me?.performGlobalAction(what) == true
        /** Turns the service off, the same as doing it in Android's own list. Only Android's list can turn it on again. */
        fun off() { me?.disableSelf() }
        fun allowed(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.split(':')?.any { ComponentName.unflattenFromString(it) == ComponentName(c, Hands::class.java) } == true
        /** Opens Android's notification shade or quick settings. */
        fun shade(c: Context, quick: Boolean): Boolean { Over.asked = android.os.SystemClock.elapsedRealtime()
            if (act(if (quick) GLOBAL_ACTION_QUICK_SETTINGS else GLOBAL_ACTION_NOTIFICATIONS)) return true
            return runCatching { val s = c.getSystemService("statusbar")!!; Class.forName("android.app.StatusBarManager").getMethod(if (quick) "expandSettingsPanel" else "expandNotificationsPanel").invoke(s) }.isSuccess
        }
    }
}
