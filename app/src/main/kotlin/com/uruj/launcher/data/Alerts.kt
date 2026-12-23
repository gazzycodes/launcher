package com.uruj.launcher.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/** Knows which apps have a notification waiting, for the badges. It never keeps or reads what they say. */
class Alerts : NotificationListenerService() {
    override fun onListenerConnected() = read(); override fun onListenerDisconnected() { live.value = emptyMap() }
    override fun onNotificationPosted(n: StatusBarNotification?) = read(); override fun onNotificationRemoved(n: StatusBarNotification?) = read()
    private fun read() { live.value = runCatching { activeNotifications?.filter { it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }?.groupBy { it.packageName }?.mapValues { (_, l) -> l.sumOf { it.notification.number.coerceIn(1, 999) } } }.getOrNull() ?: emptyMap() }
    companion object {
        /** Package to how many things wait: what each notification says it stands for, or one. */
        val live = MutableStateFlow<Map<String, Int>>(emptyMap())
        val count get() = live.value.values.sum()
        fun name(c: Context) = ComponentName(c, Alerts::class.java)
        fun allowed(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.split(':')?.any { ComponentName.unflattenFromString(it) == name(c) } == true
    }
}
