package com.urujlabs.unplain

import android.app.AlarmManager
import android.content.ContentUris
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import com.urujlabs.unplain.ui.follow

/**
 * Opens what a reading is about: the battery page for the battery, the event for the event. It is the same everywhere it can be pressed:
 * on home, on the widgets page, on the ring's card and in the shade. False when nothing on this phone answers.
 */
fun Desk.visit(what: String): Boolean { 
    fun any(vararg i: Intent): Boolean { return i.any { apps.start(it) } }
    val settings = Intent(Settings.ACTION_SETTINGS)
    return when (what) {
        "event" -> phone.next()?.let { (id, from, to) -> any(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, from).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, to)) || day(from) } ?: day(System.currentTimeMillis())
        "date" -> day(System.currentTimeMillis())
        // the alarm itself, as the app that set it wants it shown
        "alarm" -> ctx.service(AlarmManager::class.java).nextAlarmClock?.showIntent?.let { follow(it, it.creatorPackage ?: "", it.creatorUserHandle ?: android.os.Process.myUserHandle()) } == true || any(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        "alarms" -> any(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        "battery", "temp" -> any(Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), settings)
        "storage" -> any(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), settings)
        "memory" -> any(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), settings)
        "net" -> any(Intent(Settings.ACTION_WIRELESS_SETTINGS), settings)
        "call" -> running()
        else -> false } }
private fun Desk.day(at: Long) = apps.start(Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(at.toString()).build())) || apps.start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
private fun Desk.running() = com.urujlabs.unplain.data.Alerts.call()?.let { follow(it, it.creatorPackage ?: "", android.os.Process.myUserHandle()) } == true || apps.start(Intent(Intent.ACTION_DIAL))
