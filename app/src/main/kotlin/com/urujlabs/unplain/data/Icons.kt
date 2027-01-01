package com.urujlabs.unplain.data

import android.content.Context
import android.content.res.Resources
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import com.urujlabs.unplain.draw.Art
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Icon packs from other makers: a list of which picture belongs to which app. */
class IconPack private constructor(val pkg: String, private val res: Resources, private val of: Map<String, String>) {
    fun has(component: String) = component in of
    fun icon(component: String): Drawable? = of[component]?.let { named(it) }
    fun named(name: String): Drawable? = runCatching { val id = res.getIdentifier(name, "drawable", pkg); if (id == 0) null else res.getDrawableForDensity(id, 480, null) }.getOrNull()
    companion object {
        fun load(ctx: Context, pkg: String): IconPack? = runCatching {
            val res = ctx.packageManager.getResourcesForApplication(pkg); val id = res.getIdentifier("appfilter", "xml", pkg)
            val p: XmlPullParser = if (id != 0) res.getXml(id) else android.util.Xml.newPullParser().apply { setInput(res.assets.open("appfilter.xml"), null) }
            val m = HashMap<String, String>(); while (p.next() != XmlPullParser.END_DOCUMENT) if (p.eventType == XmlPullParser.START_TAG && p.name == "item") { val c = p.getAttributeValue(null, "component"); val d = p.getAttributeValue(null, "drawable"); if (c != null && d != null) m.putIfAbsent(c.removePrefix("ComponentInfo{").removeSuffix("}"), d) }
            IconPack(pkg, res, m)
        }.getOrNull()
        fun installed(ctx: Context): List<Pair<String, String>> = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME").flatMap { runCatching { ctx.packageManager.queryIntentActivities(android.content.Intent(it), 0) }.getOrDefault(emptyList()) }.map { it.activityInfo.packageName }.distinct().map { p -> p to runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p, 0)).toString() }.getOrDefault(p) }.sortedBy { it.second.lowercase() }
    }
}

/** Symbols are worked out once per app version and kept on disk, so home is ready at once after a restart. */
class Icons(private val ctx: Context) {
    private val dir = File(ctx.cacheDir, "symbols-2").apply { mkdirs() }; private val mono = ConcurrentHashMap<String, Any>(); private val full = object : LruCache<String, Bitmap>(16 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    @Volatile var pack: IconPack? = null; private set
    fun usePack(p: String?) { if (p == pack?.pkg) return; pack = p?.let { IconPack.load(ctx, it) }; mono.clear(); full.evictAll() }
    fun forget(pkg: String) { mono.keys.removeAll { it.startsWith("$pkg/") }; full.snapshot().keys.filter { it.startsWith("$pkg/") }.forEach { full.remove(it) } }
    private fun drawable(a: App): Drawable? = pack?.icon(a.component.flattenToString()) ?: runCatching { a.icon() }.getOrNull()

    /** What is already in memory. Never waits. */
    fun ready(key: String): Art? { val m = mono[key] ?: return null; return Art(m as? Bitmap, full.get(key)) }
    /** Call off the main thread. */
    fun load(a: App, needFull: Boolean): Art {
        val m = mono[a.key] ?: (disk(a) ?: work(a)).also { mono[a.key] = it }
        val f = full.get(a.key) ?: if (needFull || m !is Bitmap) drawable(a)?.let { d -> runCatching { Symbols.full(d) }.getOrNull() }?.also { full.put(a.key, it) } else null
        return Art(m as? Bitmap, f)
    }
    private fun file(a: App): File { val v = runCatching { ctx.packageManager.getPackageInfo(a.pkg, 0).lastUpdateTime }.getOrDefault(0); return File(dir, Integer.toHexString("${a.key}|$v|${pack?.pkg}|${Build.VERSION.SDK_INT}".hashCode()) + "-" + a.pkg.takeLast(40)) }
    private fun disk(a: App): Any? { val f = file(a); if (!f.exists()) return null; if (f.length() == 0L) return NONE; return BitmapFactory.decodeFile(f.path)?.takeIf { it.width == Symbols.SIZE } }
    private fun work(a: App): Any { val b = runCatching { drawable(a)?.let { Symbols.mono(it) } }.getOrNull(); runCatching { file(a).outputStream().use { b?.compress(Bitmap.CompressFormat.PNG, 100, it) } }; return b ?: NONE }
    private object None; private val NONE: Any = None
}
