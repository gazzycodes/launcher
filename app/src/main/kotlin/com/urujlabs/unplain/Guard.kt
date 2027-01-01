package com.urujlabs.unplain

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import java.io.File

/**
 * A home screen must never leave someone without one. If it stops twice in a row right after starting,
 * the next start shows [simple] instead: a plain list of apps made of nothing but Android's own parts.
 */
object Guard {
    private fun file(c: Context) = File(c.filesDir, "stops.txt"); private fun trace(c: Context) = File(c.filesDir, "last-stop.txt")
    fun watch(c: Context) { val before = Thread.getDefaultUncaughtExceptionHandler(); Thread.setDefaultUncaughtExceptionHandler { t, e -> runCatching { trace(c).writeText("Build ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n" + e.stackTraceToString().take(12_000)); file(c).writeText("${stops(c) + 1}") }; before?.uncaughtException(t, e) ?: Process.killProcess(Process.myPid()) } }
    private fun stops(c: Context) = runCatching { file(c).readText().trim().toInt() }.getOrDefault(0)
    fun unsafe(c: Context) = stops(c) >= 2
    /** Home has been up for a while, so all is well. */
    fun fine(c: Context) { runCatching { file(c).delete() } }
    fun lastStop(c: Context): String? = runCatching { trace(c).readText() }.getOrNull()

    fun simple(a: Activity, again: () -> Unit, fresh: () -> Unit) {
        val d = a.resources.displayMetrics.density; fun dp(v: Int) = (v * d).toInt()
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xff111214.toInt()); setPadding(dp(20), dp(48), dp(20), dp(12)) }
        fun say(t: String, size: Float) = TextView(a).apply { text = t; textSize = size; setTextColor(Color.WHITE); setPadding(0, dp(4), 0, dp(8)) }
        root.addView(say("Simple home", 26f)); root.addView(say("Your home screen stopped twice in a row, so this plain one is standing in. Your setup is safe.", 15f))
        fun button(t: String, f: () -> Unit) = root.addView(Button(a).apply { text = t; isAllCaps = false; setOnClickListener { f() } }, LinearLayout.LayoutParams(MATCH_PARENT, dp(52)))
        button("Try my home screen again") { fine(a); again() }; button("Start with a fresh look, keep my apps") { fine(a); fresh() }; button("Go to another home screen") { runCatching { a.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } }
        lastStop(a)?.let { log -> button("Send what went wrong") { runCatching { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log), null)) } } }
        val la = a.service(LauncherApps::class.java); val apps = runCatching { la.getActivityList(null, Process.myUserHandle()).filter { it.componentName.packageName != a.packageName }.sortedBy { it.label.toString().lowercase() } }.getOrDefault(emptyList())
        root.addView(ListView(a).apply { divider = null; adapter = object : BaseAdapter() { override fun getCount() = apps.size; override fun getItem(i: Int) = apps[i]; override fun getItemId(i: Int) = i.toLong(); override fun getView(i: Int, v: View?, p: android.view.ViewGroup?) = ((v as? TextView) ?: say("", 18f).apply { setPadding(0, dp(12), 0, dp(12)); gravity = Gravity.CENTER_VERTICAL }).apply { text = apps[i].label } }; setOnItemClickListener { _, _, i, _ -> runCatching { la.startMainActivity(apps[i].componentName, apps[i].user, null, null) } } }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        a.setContentView(root)
    }
}
