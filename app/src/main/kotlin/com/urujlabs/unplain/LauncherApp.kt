package com.urujlabs.unplain

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** A system service that every phone has. */
fun <T : Any> android.content.Context.service(c: Class<T>): T = getSystemService(c)!!

class LauncherApp : Application() {
    lateinit var desk: Desk; private set
    override fun onCreate() { super.onCreate(); Guard.watch(this); Old.start(this); Shop.start(this); desk = Desk(this, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)); if (!Guard.unsafe(this)) { desk.start(); Above.check(this) } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); Above.turned() }
}

/**
 * Leaves this window out of Android's long, scrolling screenshots. Compose stops the whole app when a page closes in the middle of one, and here a page can close at any moment.
 * Ordinary screenshots aren't touched.
 */
fun android.view.View.noLongShots() { if (android.os.Build.VERSION.SDK_INT >= 31) scrollCaptureHint = android.view.View.SCROLL_CAPTURE_HINT_EXCLUDE or android.view.View.SCROLL_CAPTURE_HINT_EXCLUDE_DESCENDANTS }
