package com.uruj.launcher

import android.graphics.*
import android.util.LruCache
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.uruj.launcher.core.*
import com.uruj.launcher.data.App
import com.uruj.launcher.draw.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Small true pictures of looks and icons, drawn with the same code as home, on a thread of their own. */
class Minis(private val desk: Desk) {
    private val thread: CoroutineDispatcher = Executors.newSingleThreadExecutor { Thread(it, "minis").apply { priority = Thread.NORM_PRIORITY - 1 } }.asCoroutineDispatcher()
    private val type = Type { f, v -> runCatching { Typeface.Builder(desk.ctx.assets, f).apply { v?.let { setFontVariationSettings(it) } }.build() }.getOrNull() }; private val painter = HomePainter(Pen(type)); private val density = desk.ctx.resources.displayMetrics.density
    private val looks = LruCache<String, Bitmap>(80); private val icons = LruCache<String, Bitmap>(400)

    private fun home(k: Look, w: Float, h: Float, scale: Float, safe: Boolean): Bitmap {
        val q = Engine.derive(k); val s = desk.store.state.value; val b = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b); val photo = desk.photo.value
        if (q.wall == 12 && photo != null) Wall.photo(c, photo, q, b.width.toFloat(), b.height.toFloat(), s.prefs.wallDim) else { c.save(); c.scale(scale, scale); Wall.draw(c, q, w, h); c.restore() }
        val seen = desk.seen; val worn = (if (k == seen.look) seen else seen.copy(look = k)).seated(); val items = desk.items(worn, places = true).let { l -> if (safe) l.map { Item(it.key, it.name, it.art, it.own, members = it.members, face = it.face, text = it.text, gap = it.gap, away = it.away) } else l }; val now = desk.now(s); val all = desk.readings(items)
        val data = if (safe) Readings(all.of.filterKeys { it in setOf("battery", "storage", "memory", "alarm") } + ("event" to Reading("Next event", "Your day", sub = "at a glance")) + ("screen" to Reading("Screen time", "–")), FloatArray(24)) else all
        val p = HomePainter(Pen(type)); val (arr, shown) = p.compose(q, items, now, worn.trims, emptyMap(), emptyMap(), worn.cells, w.toDouble(), h.toDouble(), 40.0, 28.0); p.show(Frame(q, arr, shown, now, data, desk.picks.value, s.clockColor, worn.trims, !safe && s.prefs.gaps != Prefs.EMPTY)); p.draw(c, scale, 1f)
        // widgets on the grid: ours as they are, and a plain plate for those that another app draws
        val pen = Pen(type); arr.boxes.forEach { (id, o) -> val x = worn.board.find { Grid.board(it.id) == id } ?: return@forEach; c.save(); c.scale(scale, scale); c.translate(o.x.toFloat(), o.y.toFloat()); pen.c = c; pen.alpha = 1f; val wq = Engine.trim(q, worn.trims[id]); if (x.kind.isNotEmpty()) Widgets.own(pen, wq, x.kind, o.w.toFloat(), o.h.toFloat(), now, data) else pen.shape(0f, 0f, o.w.toFloat(), o.h.toFloat(), q.shape, q.surface, maxR = .2); c.restore() }; return b
    }
    /** [version] changes when apps or their icons do. */
    suspend fun look(k: Look, version: Int): Bitmap? { val s = desk.seen; val key = ShareCode.encode(k) + version + s.home.hashCode() + s.own.hashCode() + s.trims.hashCode() + s.prefs.gaps + (if (Grid.on(k)) "" + s.grids.hashCode() + s.board.hashCode() else ""); looks.get(key)?.let { return it }; return withContext(thread) { runCatching { home(k, 400f, 846f, .13f * density, false) }.getOrNull()?.also { looks.put(key, it) } } }
    suspend fun icon(app: App, q: Derived, own: Own?, n: Int): Bitmap? { val art = desk.art(app, (own?.icon ?: q.icon) == 7); val key = "${app.key}|${q.icon}|${q.bg}|${q.accent}|${q.ink}|${q.second}|${q.shape}|$own|${art?.mono?.generationId}|${art?.full?.generationId}|${if (q.icon == 5) n % 6 else 0}"; icons.get(key)?.let { return it }
        return withContext(thread) { runCatching { val z = 44 * density; Bitmap.createBitmap(z.toInt(), z.toInt(), Bitmap.Config.ARGB_8888).also { painter.icon(Canvas(it).apply { translate(this@Minis.density, this@Minis.density) }, this@Minis.density, q, Item(app.key, app.name, art, own?.copy(size = null)), n, 42.0) } }.getOrNull()?.also { if (art != null) icons.put(key, it) } } }

    suspend fun qr(k: Look, size: Int): Bitmap? = withContext(thread) { runCatching { code(SCHEME + ShareCode.encode(k), size, Color.BLACK, Color.WHITE) }.getOrNull() }
    private fun code(t: String, size: Int, dark: Int, light: Int): Bitmap { val m = QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 2)); return Bitmap.createBitmap(IntArray(m.width * m.height) { if (m[it % m.width, it / m.width]) dark else light }, m.width, m.height, Bitmap.Config.ARGB_8888) }
    /** The look in one picture with its code, to send to someone. Nothing personal goes in: no events, no usage, no dots. */
    suspend fun card(k: Look): Bitmap? = withContext(thread) { runCatching {
        val q = Engine.derive(k); val w = 1080; val h = 2160; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val pen = Pen(type); pen.c = c; c.drawColor(Engine.mix(q.bg, if (q.dark) 0 else 0xffffff, .3) or (0xff shl 24)); val a = 0xff shl 24
        val shot = home(k, 400f, 846f, 2f, true); val r = RectF(140f, 90f, 940f, 1782f); c.drawPath(Path().apply { addRoundRect(r, 70f, 70f, Path.Direction.CW) }, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(shot, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setTranslate(140f, 90f) }) } }); c.drawPath(Path().apply { addRoundRect(r, 70f, 70f, Path.Direction.CW) }, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; color = Engine.mix(q.bg, q.ink, .3) or a })
        c.drawBitmap(code(SCHEME + ShareCode.encode(k), 260, Color.BLACK, Color.WHITE), 140f, 1840f, null); val back = Engine.mix(q.bg, if (q.dark) 0 else 0xffffff, .3); val ink = if (Engine.contrast(q.ink, back) > 4.5) q.ink else Engine.on(back, 0xffffff, 0x0b0b0b)
        pen.text(q.name, 440f, 1920f, 58f, ink, 's', pen.display(q), 520f); val t = ShareCode.encode(k); val rows = t.split('-').chunked(3).map { it.joinToString("-") }; rows.forEachIndexed { i, x -> pen.text(x, 440f, 1995f + i * 50, 42f, ink, 's', type.face("JetBrains Mono", 500), 520f) }; b
    }.getOrNull() }
    /** Finds what a QR code in a picture says, also when it was photographed from the side or in poor light. */
    fun text(b: Bitmap): String? { for (s in listOf(1f, .5f, 2f, .3f)) { val z = if (s == 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true); if (z.width > 4000 || z.height > 6000) continue; val p = IntArray(z.width * z.height); z.getPixels(p, 0, z.width, 0, 0, z.width, z.height); val l = RGBLuminanceSource(z.width, z.height, p)
        for (f in listOf(HybridBinarizer(l), GlobalHistogramBinarizer(l))) runCatching { QRCodeReader().decode(BinaryBitmap(f), mapOf(DecodeHintType.TRY_HARDER to true)).text }.getOrNull()?.let { return it } }; return null }
    /** A look or a whole setup from a picture, whichever it holds. */
    fun scan(b: Bitmap): Any? = text(b)?.let { t -> Setup.find(t) ?: ShareCode.find(t.removePrefix(SCHEME)) }
    /** A whole setup as a QR picture that any camera app can open with, or null when it is too long for one that a phone can read. */
    fun setup(code: String): Bitmap? = if (code.length > QR_MOST) null else runCatching { code(SCHEME + code, 900, Color.BLACK, Color.WHITE) }.getOrNull()
    companion object { const val SCHEME = "uruj-look:"; const val QR_MOST = 1100 }
}
