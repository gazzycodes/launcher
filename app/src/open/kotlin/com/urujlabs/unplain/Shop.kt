package com.urujlabs.unplain

import android.app.Activity
import android.content.Context
import com.urujlabs.unplain.core.Pro

/** The open version sells nothing, and everything in it is there for everyone. */
object Shop {
    fun start(c: Context) { Pro.sold = false }
    fun buy(a: Activity, say: (String) -> Unit) {}
    fun again(say: (String) -> Unit) {}
    val price: String? get() = null
    /** Whether it was bought, as something the screen notices when it changes. */
    val mine get() = false
}
