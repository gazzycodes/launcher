package com.uruj.launcher

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/** Optional. Draws the edge panel and the camera ring over other apps, and lets a gesture lock the phone or open the shade. It can't see what is on the screen: it asks Android for no content at all. */
class Hands : AccessibilityService() {
    private var over: Over? = null
    override fun onServiceConnected() { me = this; over?.stop(); over = Over(this).also { it.start() } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); over?.turned() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {} ; override fun onInterrupt() {} ; override fun onDestroy() { me = null; over?.stop(); over = null; super.onDestroy() }
    companion object {
        private var me: Hands? = null
        fun allowed(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.split(':')?.any { ComponentName.unflattenFromString(it) == ComponentName(c, Hands::class.java) } == true
        /** Plays a pretend call on the camera ring. */
        fun demo() { me?.over?.demo() }
        fun lock() = Build.VERSION.SDK_INT >= 28 && me?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
        /** Opens the notification shade or quick settings. */
        fun shade(c: Context, quick: Boolean): Boolean {
            if (me?.performGlobalAction(if (quick) GLOBAL_ACTION_QUICK_SETTINGS else GLOBAL_ACTION_NOTIFICATIONS) == true) return true
            return runCatching { val s = c.getSystemService("statusbar")!!; Class.forName("android.app.StatusBarManager").getMethod(if (quick) "expandSettingsPanel" else "expandNotificationsPanel").invoke(s) }.isSuccess
        }
    }
}
