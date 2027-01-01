package com.urujlabs.unplain.data

import android.app.Notification
import android.content.Context
import android.os.Process
import com.urujlabs.unplain.core.Rewind
import java.io.File
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * What Rewind remembers of today. One small file in the app's own storage that Android's backup never sees. It is emptied when a new day begins,
 * when someone switches Rewind off and when they press Erase. Nothing is written while Rewind is off.
 */
object Diary {
    private val line = Executors.newSingleThreadExecutor { Thread(it, "diary") }
    @Volatile var on = false; private set
    /** Apps that are never written down. */
    @Volatile private var out: Set<String> = emptySet()
    private fun file(c: Context) = File(c.noBackupFilesDir, "today.jsonl")
    fun today(): Long = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun set(c: Context, on: Boolean, out: Set<String>) { val new = out - this.out; this.on = on; this.out = out; if (!on) erase(c) else if (new.isNotEmpty()) forget(c, new) else fresh(c) }
    /** Yesterday goes, also when nothing new came today. */
    fun fresh(c: Context) { line.execute { old(c) } }
    private fun old(c: Context) { val f = file(c); if (f.exists() && f.lastModified() < today()) f.delete() }
    fun erase(c: Context) { line.execute { file(c).delete() } }
    private fun forget(c: Context, pkgs: Set<String>) { line.execute { old(c); val f = file(c); if (f.exists()) { val all = Rewind.read(f.readText(), today()).all.filter { it.pkg !in pkgs }; f.writeText(all.joinToString("") { t -> Rewind.write(Rewind.Line(t.key, t.from, t.pkg, t.user, t.head, t.text)) + "\n" + (t.to?.let { Rewind.write(Rewind.Line(t.key, it, gone = true)) + "\n" } ?: "") }) } } }
    fun came(c: Context, n: Note, secret: Boolean) { if (!on || n.media || n.pkg in out || secret || (n.stays && n.progress != null) || (n.title.isEmpty() && n.text.isEmpty())) return; put(c, Rewind.Line(n.key, System.currentTimeMillis(), n.pkg, serial(c, n), Rewind.safe(n.title).take(120), Rewind.safe(n.text).take(500))) }
    fun went(c: Context, key: String) { if (on) put(c, Rewind.Line(key, System.currentTimeMillis(), gone = true)) }
    fun sync(c: Context, here: Set<String>) { line.execute { runCatching { old(c); val f = file(c); if (f.exists()) Rewind.read(f.readText(), today()).all.filter { it.to == null && it.key !in here }.forEach { f.appendText(Rewind.write(Rewind.Line(it.key, System.currentTimeMillis(), gone = true)) + "\n") } } } }
    private fun serial(c: Context, n: Note): Long = if (n.user == Process.myUserHandle()) 0 else runCatching { c.getSystemService(android.os.UserManager::class.java)!!.getSerialNumberForUser(n.user) }.getOrDefault(0)
    private fun put(c: Context, l: Rewind.Line) { line.execute { runCatching { old(c); val f = file(c); if (f.length() < MOST) f.appendText(Rewind.write(l) + "\n") } } }
    /** Everything there is of today. Not to be asked from the main thread. */
    fun read(c: Context): Rewind = line.submit<Rewind> { runCatching { old(c); file(c).takeIf { it.exists() }?.readText()?.let { Rewind.read(it, today()) } }.getOrNull() ?: Rewind(emptyList()) }.get()
    fun size(c: Context): Long = file(c).length()
    private const val MOST = 4_000_000L
    fun secret(n: Notification) = n.visibility == Notification.VISIBILITY_SECRET
}
