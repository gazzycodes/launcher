package com.uruj.launcher.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/** Knows which apps have a notification waiting, for the dots. It never keeps or reads what they say. */
class Alerts : NotificationListenerService() {
    override fun onListenerConnected() = read(); override fun onListenerDisconnected() { live.value = emptyMap() }
    override fun onNotificationPosted(n: StatusBarNotification?) = read(); override fun onNotificationRemoved(n: StatusBarNotification?) = read()
    private fun read() { live.value = runCatching { activeNotifications?.filter { it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }?.groupingBy { it.packageName }?.eachCount() }.getOrNull() ?: emptyMap() }
    companion object {
        /** Package to number of notifications. */
        val live = MutableStateFlow<Map<String, Int>>(emptyMap())
        val count get() = live.value.values.sum()
        fun name(c: Context) = ComponentName(c, Alerts::class.java)
        fun allowed(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.split(':')?.any { ComponentName.unflattenFromString(it) == name(c) } == true
    }
}
