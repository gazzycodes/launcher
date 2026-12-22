package com.uruj.launcher

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** A system service that every phone has. */
fun <T : Any> android.content.Context.service(c: Class<T>): T = getSystemService(c)!!

class LauncherApp : Application() {
    lateinit var desk: Desk; private set
    override fun onCreate() { super.onCreate(); Guard.watch(this); desk = Desk(this, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)); if (!Guard.unsafe(this)) desk.start() }
}
