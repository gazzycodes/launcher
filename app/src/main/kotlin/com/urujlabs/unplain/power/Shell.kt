package com.urujlabs.unplain.power

import android.content.Context
import android.content.pm.PackageManager
import java.util.concurrent.TimeUnit
import rikka.shizuku.Shizuku

class Out(val code: Int, val text: String, val err: String = "") { val ok get() = code == 0 && !BAD.containsMatchIn(text) && !BAD.containsMatchIn(err)
    val why get() = err.ifBlank { text }.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(160) ?: "Android refused this."
    private companion object { val BAD = Regex("^(Failure|Error:|Exception|java\\.|Security)", RegexOption.MULTILINE) } }

/** Runs one line as the phone's shell user, the same rights a computer gets over a cable. Blocks, so call it off the main thread. */
fun interface Shell { fun run(line: String): Out }

/** The shell that Shizuku lends, once the person has started Shizuku and said yes. */
object ShizukuShell : Shell {
    enum class State { MISSING, STOPPED, ASK, READY }
    const val PKG = "moe.shizuku.privileged.api"; private const val CODE = 77
    fun state(c: Context): State = try { when { !Shizuku.pingBinder() || Shizuku.isPreV11() -> if (runCatching { c.packageManager.getPackageInfo(PKG, 0) }.isSuccess) State.STOPPED else State.MISSING; Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> State.ASK; else -> State.READY } } catch (e: Throwable) { State.STOPPED }
    fun ask() { runCatching { Shizuku.requestPermission(CODE) } }
    /** Tells when Shizuku starts, stops or answers. */
    fun watch(changed: () -> Unit) { runCatching { Shizuku.addBinderReceivedListenerSticky { changed() }; Shizuku.addBinderDeadListener { changed() }; Shizuku.addRequestPermissionResultListener { _, _ -> changed() } } }
    private val start by lazy { Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java).apply { isAccessible = true } }
    override fun run(line: String): Out = try {
        val p = start.invoke(null, arrayOf("sh", "-c", line), null, null) as Process; var text = ""; var err = ""
        val a = Thread { text = runCatching { p.inputStream.bufferedReader().readText() }.getOrDefault("") }.apply { start() }; val b = Thread { err = runCatching { p.errorStream.bufferedReader().readText() }.getOrDefault("") }.apply { start() }
        if (!p.waitFor(90, TimeUnit.SECONDS)) { p.destroy(); Out(-1, "", "It took too long.") } else { a.join(2000); b.join(2000); Out(p.exitValue(), text.trim(), err.trim()) }
    } catch (e: Throwable) { Out(-1, "", "Shizuku stopped answering.") }
}
/** Quotes one word for the shell. */
fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
