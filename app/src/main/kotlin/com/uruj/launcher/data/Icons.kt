package com.uruj.launcher.data

import android.content.Context
import android.content.res.Resources
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import com.uruj.launcher.draw.Art
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

/** Turns any app icon into one clean symbol the look can colour, and keeps the real icon for looks that want it. */
object Symbols {
    const val SIZE = 144
    private const val RAW = 192

    fun full(d: Drawable): Bitmap = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        if (d is AdaptiveIconDrawable) layers(d, c, 168, d.background, d.foreground) else { val e = render(d, 48); c.drawColor(edge(e)); val i = (168 * .12f).toInt(); d.setBounds(i, i, 168 - i, 168 - i); d.draw(c) }
    }
    /** Adaptive layers are 108 wide and show their middle 72. */
    private fun layers(d: AdaptiveIconDrawable, c: Canvas, size: Int, vararg l: Drawable?) { val o = (size * .25f).toInt(); l.filterNotNull().forEach { it.setBounds(-o, -o, size + o, size + o); it.draw(c) }; d.setBounds(0, 0, size, size) }
    private fun render(d: Drawable, n: Int) = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, n, n); d.draw(Canvas(it)) }
    /** A plate for an old icon with see-through corners: white or near-black, whichever it stands out from. */
    private fun edge(b: Bitmap): Int { val p = pixels(b); var l = 0.0; var n = 0; for (x in p) if (Color.alpha(x) > 200) { l += light(x); n++ }; return if (n > 0 && l / n > 200) 0xff202124.toInt() else Color.WHITE }

    /** The symbol as a white mask, or null when the icon holds none (a photo, say) and a letter is better. */
    fun mono(d: Drawable): Bitmap? {
        if (d is AdaptiveIconDrawable) {
            if (Build.VERSION.SDK_INT >= 33) d.monochrome?.let { m -> val b = Bitmap.createBitmap(RAW, RAW, Bitmap.Config.ARGB_8888); layers(d, Canvas(b), RAW, m); trim(FloatArray(RAW * RAW).also { a -> pixels(b).forEachIndexed { i, x -> a[i] = Color.alpha(x) / 255f } }, .01f, .98f)?.let { return it } }
            val back = Bitmap.createBitmap(RAW, RAW, Bitmap.Config.ARGB_8888); layers(d, Canvas(back), RAW, d.background)
            val all = Bitmap.createBitmap(RAW, RAW, Bitmap.Config.ARGB_8888); layers(d, Canvas(all), RAW, d.background, d.foreground)
            return fromPixels(pixels(all), pixels(back))
        }
        return fromPixels(pixels(render(d, RAW)), null)
    }
    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    private fun light(c: Int) = .3 * Color.red(c) + .59 * Color.green(c) + .11 * Color.blue(c)
    private fun far(a: Int, b: Int): Float { val r = (Color.red(a) - Color.red(b)).toFloat(); val g = (Color.green(a) - Color.green(b)).toFloat(); val z = (Color.blue(a) - Color.blue(b)).toFloat(); return sqrt(.3f * r * r + .59f * g * g + .11f * z * z) / 255f }
    private fun step(v: Float, lo: Float, hi: Float): Float { val t = ((v - lo) / (hi - lo)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /**
     * Finds the symbol in a finished icon. Tries, in order: what differs from the icon's own background layer; what differs from its
     * main colour; its shape, when it isn't a plain tile. A try only counts if it leaves a sensible amount of ink.
     */
    fun fromPixels(p: IntArray, back: IntArray?): Bitmap? {
        val n = sqrt(p.size.toDouble()).toInt(); val solid = p.count { Color.alpha(it) > 128 }; if (solid < p.size * .02) return null
        if (back != null) ink(p, n) { i -> step(far(p[i], over(back[i])), .10f, .30f) }?.let { return it }
        if (back == null && isShape(p, n)) { val inner = tone(p); if (inner == null || p.count { Color.alpha(it) > 128 && far(it, inner) < .14f } > solid * .86) ink(p, n) { i -> Color.alpha(p[i]) / 255f }?.let { return it } }
        var main = tone(p); repeat(2) { // the plate, then a second plate inside it
            val m = main ?: return@repeat; ink(p, n) { i -> step(far(p[i], m), .16f, .34f) * Color.alpha(p[i]) / 255f }?.let { return it }
            main = tone(p.map { if (far(it, m) < .2f) 0 else it }.toIntArray())
        }
        return if (back == null) ink(p, n, .85f) { i -> Color.alpha(p[i]) / 255f } else null
    }
    private fun over(c: Int) = if (Color.alpha(c) > 250) c else { val a = Color.alpha(c) / 255f; Color.rgb((Color.red(c) * a + 255 * (1 - a)).toInt(), (Color.green(c) * a + 255 * (1 - a)).toInt(), (Color.blue(c) * a + 255 * (1 - a)).toInt()) }
    /** The colour that covers the most, or null when nothing is common enough to be a plate. */
    private fun tone(p: IntArray): Int? { val h = HashMap<Int, IntArray>(); var all = 0; for (c in p) if (Color.alpha(c) > 200) { all++; val k = (Color.red(c) shr 5 shl 6) or (Color.green(c) shr 5 shl 3) or (Color.blue(c) shr 5); val z = h.getOrPut(k) { IntArray(4) }; z[0]++; z[1] += Color.red(c); z[2] += Color.green(c); z[3] += Color.blue(c) }
        val b = h.values.maxByOrNull { it[0] } ?: return null; return if (b[0] < all * .16) null else Color.rgb(b[1] / b[0], b[2] / b[0], b[3] / b[0]) }
    /** True for an icon with its own outline, false for a circle or a (rounded) square that is only a plate. */
    private fun isShape(p: IntArray, n: Int): Boolean { var x0 = n; var x1 = 0; var y0 = n; var y1 = 0; var c = 0; for (i in p.indices) if (Color.alpha(p[i]) > 128) { val x = i % n; val y = i / n; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y); c++ }; val w = x1 - x0 + 1; val h = y1 - y0 + 1; return c < w * h * .72 || w > h * 1.25 || h > w * 1.25 }
    private inline fun ink(p: IntArray, n: Int, most: Float = .66f, f: (Int) -> Float): Bitmap? = trim(FloatArray(p.size) { f(it) }, .025f, most)

    /** Cuts the mask to its ink and fits it to the same size as every other symbol. */
    private fun trim(a: FloatArray, least: Float, most: Float): Bitmap? {
        val n = sqrt(a.size.toDouble()).toInt(); var sum = 0f; var x0 = n; var x1 = -1; var y0 = n; var y1 = -1
        for (i in a.indices) { val v = a[i]; if (v > .3f) { val x = i % n; val y = i / n; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }; sum += v }
        val cover = sum / a.size; if (x1 < x0 || cover < least || cover > most) return null
        val w = x1 - x0 + 1; val h = y1 - y0 + 1; if (max(w, h) < n * .16) return null
        if (sum > w * h * .93 && most < .9f) return null // a plain block says nothing
        val src = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); src.setPixels(IntArray(a.size) { (a[it] * 255).toInt() shl 24 or 0xffffff }, 0, n, 0, 0, n, n)
        // a solid block looks heavier than line work, so it gets a little less room
        val room = SIZE * (if (sum / (w * h) > .7f) .86f else .98f); val s = room / max(w, h); val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, Rect(x0, y0, x1 + 1, y1 + 1), RectF((SIZE - w * s) / 2, (SIZE - h * s) / 2, (SIZE + w * s) / 2, (SIZE + h * s) / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}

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
    private val dir = File(ctx.cacheDir, "symbols-1").apply { mkdirs() }; private val mono = ConcurrentHashMap<String, Any>(); private val full = object : LruCache<String, Bitmap>(16 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    @Volatile var pack: IconPack? = null; private set
    fun usePack(p: String?) { if (p == pack?.pkg) return; pack = p?.let { IconPack.load(ctx, it) }; mono.clear(); full.evictAll() }
    fun forget(pkg: String) { mono.keys.removeAll { it.startsWith("$pkg/") }; full.snapshot().keys.filter { it.startsWith("$pkg/") }.forEach { full.remove(it) } }
    private fun drawable(a: App): Drawable? = pack?.icon(a.info.componentName.flattenToString()) ?: runCatching { a.info.getIcon(480) }.getOrNull()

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
