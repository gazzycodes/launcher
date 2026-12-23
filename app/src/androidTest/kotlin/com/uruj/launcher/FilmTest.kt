package com.uruj.launcher

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.uruj.launcher.core.*
import com.uruj.launcher.data.Alerts
import com.uruj.launcher.data.Note
import com.uruj.launcher.data.Usage
import com.uruj.launcher.draw.Reading
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.*
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.*
import kotlin.math.*

/**
 * Not a test: the takes for the product video and the store pictures, with invented apps and invented contents.
 * Everything on the phone runs [slow] times slower than it should while single pictures are taken, and the cut puts the speed back. That makes smooth
 * footage out of a slow emulator. Nothing in the launcher is changed for it: this is Android's own setting for the speed of animations.
 */
@RunWith(AndroidJUnit4::class)
class FilmTest : Walk() {
    private var slow = 16f; private val ua get() = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); private val desk get() = app.desk; private val scope = CoroutineScope(Dispatchers.Default)
    private fun speed(v: Float) { slow = v; sh("settings put global animator_duration_scale $v"); Thread.sleep(900); runCatching { android.animation.ValueAnimator::class.java.getMethod("setDurationScale", Float::class.java).invoke(null, v) }.onFailure { note("speed: $it") } }
    private fun note(t: String) = android.util.Log.i("Film", t)

    // ---- the camera ----
    private inner class Cam(name: String, steady: Boolean = false) {
        // the card shows how much room is left: a file as big as the pictures to come makes way for them, so that number stands still
        private val each = dev.displayWidth * dev.displayHeight * 4L; private val sand = if (steady) java.io.RandomAccessFile(File(app.cacheDir, "sand"), "rw").also { android.system.Os.posix_fallocate(it.fd, 0, each * 140); note("sand ${it.length()}") } else null; private var left = 140L
        private val dir = File(ctx.getExternalFilesDir(null), "film/$name").apply { deleteRecursively(); mkdirs() }; private val log = StringBuffer("slow $slow size ${dev.displayWidth} ${dev.displayHeight}\n"); @Volatile private var on = true; private var n = 0
        // pictures go to the disk just as they are, because squeezing them would take the time that the launcher needs to draw
        private val free = ArrayBlockingQueue<java.nio.ByteBuffer>(6).apply { repeat(6) { add(java.nio.ByteBuffer.allocateDirect(dev.displayWidth * dev.displayHeight * 4)) } }; private val pen = Executors.newFixedThreadPool(2)
        private val eye = Thread { var last: Bitmap? = null
            // sixty and a few pictures for each second of the finished film, and the rest of the time is the launcher's
            while (on) { val a = SystemClock.uptimeMillis(); val b = ua.takeScreenshot() ?: continue; val z = SystemClock.uptimeMillis(); val spare = (slow * 13f).toLong() - (z - a)
                if (last != null && last.sameAs(b)) b.recycle() else { last?.recycle(); last = b; val i = n++; val m = free.take(); m.clear(); b.copyPixelsToBuffer(m); m.flip(); pen.execute { java.io.FileOutputStream(File(dir, "%05d.raw".format(i))).channel.use { it.write(m) }; free.put(m); if (sand != null) synchronized(sand) { if (left > 0) sand.setLength(--left * each) } } }
                log.append("F ${n - 1} $a $z\n"); if (spare > 0) Thread.sleep(spare) } }.apply { priority = Thread.MAX_PRIORITY; start() }
        fun mark(what: String, x: Float = -1f, y: Float = -1f) { log.append("M ${SystemClock.uptimeMillis()} $what $x $y\n") }
        fun cut() { on = false; eye.join(); pen.shutdown(); pen.awaitTermination(120, TimeUnit.SECONDS); File(dir, "log.txt").writeText(log.toString()); note("take done: $n pictures"); sand?.close(); File(app.cacheDir, "sand").delete() }
    }
    private var cam: Cam? = null
    private fun film(name: String, steady: Boolean = false, f: Cam.() -> Unit) { note("take $name"); val c = Cam(name, steady); cam = c; Thread.sleep(400); try { c.mark("start"); c.f(); c.mark("end") } catch (e: Throwable) { shot("fail-$name"); note("take $name: $e"); c.mark("failed"); wrong += "$name: $e" } finally { c.cut(); cam = null } }
    /** Waits as long as [ms] will take in the finished video. */
    private fun rest(ms: Number) = Thread.sleep((ms.toFloat() * slow).toLong())

    // ---- a slow finger ----
    private inner class Hand(var x: Float, var y: Float) { private val t0 = SystemClock.uptimeMillis()
        private fun send(a: Int) { val e = MotionEvent.obtain(t0, SystemClock.uptimeMillis(), a, x, y, 0); e.source = InputDevice.SOURCE_TOUCHSCREEN; ua.injectInputEvent(e, true); e.recycle(); cam?.mark(when (a) { MotionEvent.ACTION_DOWN -> "down"; MotionEvent.ACTION_UP -> "up"; else -> "move" }, x, y) }
        init { send(MotionEvent.ACTION_DOWN) }
        /** A first small jump, so that a slow drag isn't taken for a long press. */
        fun nudge(dx: Float, dy: Float): Hand { x += dx; y += dy; send(MotionEvent.ACTION_MOVE); return this }
        fun to(nx: Float, ny: Float, ms: Int, soft: Boolean = true): Hand { val sx = x; val sy = y; val s = SystemClock.uptimeMillis(); val all = ms * slow
            while (true) { val k = ((SystemClock.uptimeMillis() - s) / all).coerceAtMost(1f); val e = if (soft) k * k * k * (k * (k * 6 - 15) + 10) else k; x = sx + (nx - sx) * e; y = sy + (ny - sy) * e; send(MotionEvent.ACTION_MOVE); if (k >= 1f) break; Thread.sleep(25) }; return this }
        fun stay(ms: Int): Hand { rest(ms); send(MotionEvent.ACTION_MOVE); return this }
        fun lift() = send(MotionEvent.ACTION_UP)
    }
    private fun press(x: Float, y: Float) { cam?.mark("tap", x, y); val h = Hand(x, y); Thread.sleep(70); h.lift() }
    private fun press(t: String) { val b = tag(t).visibleBounds; press(b.exactCenterX(), b.exactCenterY()) }

    // ---- the stage ----
    private val names = listOf("Phone", "Messages", "Camera", "Music", "Maps", "Calendar", "Photos", "Browser", "Notes", "Mail", "Weather", "Clock", "Files", "Fitness", "Podcasts", "Books", "Wallet", "Recipes", "Tasks", "Translate")
    private fun key(n: String) = desk.apps.all.value!!.first { it.name == n }.key
    private fun demo(c: String, a: String = "") = sh("am broadcast -a com.android.systemui.demo -e command $c $a")
    /** The phone's clock, held at a good moment. */
    private fun clock(h: Int, m: Int, s: Int = 1) { sh("date 1220%02d%02d2026.%02d".format(h, m, s)); demo("clock", "-e hhmm %02d%02d".format(h, m)) }
    @Suppress("UNCHECKED_CAST") private fun <T> inside(n: String) = Desk::class.java.getDeclaredField(n).apply { isAccessible = true }.get(desk) as MutableStateFlow<T>
    private val quick get() = inside<Map<String, Reading>>("quick"); private val late get() = inside<Map<String, Reading>>("slow")
    private var badges = mapOf("app.demo.messages" to 3, "app.demo.mail" to 12, "app.demo.tasks" to 1); private var notes = emptyList<Note>()
    /** An ordinary day, invented. */
    private fun day() {
        val mins = mapOf("music" to 47, "messages" to 38, "browser" to 31, "podcasts" to 26, "maps" to 18, "photos" to 12, "mail" to 11, "notes" to 9, "camera" to 7, "calendar" to 4); val used = mins.map { (k, v) -> "app.demo.$k" to v * 60_000L }.toMap(); val now = System.currentTimeMillis()
        val hours = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 6f, 17f, 24f, 12f, 8f, 5f, 21f, 14f, 6f, 9f, 11f, 19f, 27f, 23f, 0f, 0f, 0f, 0f).let { a -> val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY); val m = a.max(); FloatArray(24) { if (it <= h) max(a[it] / m, .08f) else 0f } }
        val u = Usage(used, desk.apps.all.value!!.associate { it.pkg to if (it.pkg.removePrefix("app.demo.") in tired) now - 40 * 86_400_000L else now - 3_600_000L }, used, hours, 41, used.values.sum(), now - 9_000_000_000L)
        val q = mapOf("battery" to Reading("Battery", "82", "%", .82f), "storage" to Reading("Storage", "46", "%", .46f, "138 GB free"), "memory" to Reading("Memory", "53", "%", .53f, "3.8 GB free"), "temp" to Reading("Battery", "29", "°C"), "event" to Reading("Next event", "Dinner with Mira", sub = "Today 19:30"), "steps" to Reading("Steps", "6,482", share = .65f, sub = "of 10,000"), "alarm" to Reading("Next alarm", "06:45", sub = "Tomorrow"), "alerts" to Reading("Notifications", "4"))
        val s = mapOf("screen" to Reading("Screen time", "3h 23m", sub = "today"), "unlocks" to Reading("Unlocks", "41", sub = "today"))
        if (quick.value != q) quick.value = q; if (late.value != s) late.value = s; if (desk.usage.value?.total != u.total || slept != tired || desk.usage.value?.hours?.contentEquals(u.hours) != true) { desk.usage.value = u; slept = tired }; if (Alerts.live.value != badges) Alerts.live.value = badges; if (Alerts.notes.value != notes) Alerts.notes.value = notes
    }
    private var slept = emptySet<String>()
    private var keeper: Job? = null; private var hold: Pair<Int, Int>? = null
    /** From here on the minute doesn't change by itself: a take lasts longer than a minute, and in the film it is seconds. */
    private fun freeze(h: Int = 10, m: Int = 9) { runCatching { ctx.unregisterReceiver(Desk::class.java.getDeclaredField("changed").apply { isAccessible = true }.get(desk) as android.content.BroadcastReceiver) }.onFailure { note("freeze: $it") }; hold = h to m; clock(h, m) }
    private fun stage(k: HomeState.() -> HomeState = { this }, p: Prefs = Prefs(), h: Int = 10, m: Int = 9) {
        com.uruj.launcher.ui.Meet.quiet = true; sh("settings put secure immersive_mode_confirmations confirmed"); sh("cmd package set-home-activity $pkg/com.uruj.launcher.MainActivity"); dev.pressHome(); val end = SystemClock.uptimeMillis() + 60_000; while ((desk.apps.all.value?.count { it.pkg.startsWith("app.demo.") } ?: 0) < 28 && SystemClock.uptimeMillis() < end) Thread.sleep(300)
        if (!store.state.value.setupDone || has("Skip to the dials", 900)) { tag("Skip to the dials", 15000).click(); tag("Done", 9000).click(); tag("Shuffle", 9000); dev.pressBack(); home() }
        sh("svc data disable")  // or the status bar says 3G, whatever it is told
        for (n in 1..2) { demo("enter"); Thread.sleep(700); demo("notifications", "-e visible false"); demo("network", "-e wifi show -e level 4 -e fully true"); demo("network", "-e mobile show -e datatype lte -e level 4 -e fully true"); demo("battery", "-e level 82 -e plugged false -e powersave false"); demo("status", "-e alarm hide -e bluetooth hide -e location hide -e volume hide -e mute hide -e sync hide -e eri hide -e tty hide -e speakerphone hide"); Thread.sleep(500) }
        clock(h, m); desk.choose("net", "unlocks"); val apps = desk.apps.all.value!!; ui { store.update { it.copy(setupDone = true, home = names.map(::key), hidden = apps.filter { !it.pkg.startsWith("app.demo.") }.map { it.key }.toSet(), board = emptyList(), pieces = emptyMap(), scenes = emptyList(), saved = emptyList(), own = emptyMap(), folders = emptyMap(), nudges = emptyMap(), clockColor = null, prefs = p.copy(met = setOf("pay", "ring", "hint"))).k() } }
        keeper?.cancel(); hold = null; keeper = scope.launch { launch { while (isActive) { delay(15_000); hold?.let { (h, m) -> runCatching { sh("date 1220%02d%02d2026.01".format(h, m)) } } } }; while (isActive) { runCatching { day() }; delay(40) } }
        ui { com.uruj.launcher.Above.check(ctx) }; home(); if (keys()) dev.pressBack(); home(); Thread.sleep(2500); freeze(h, m)
    }
    @After fun strike() { keeper?.cancel(); speedBack() }
    private fun speedBack() { sh("settings put global animator_duration_scale 1") }
    private fun set(n: String) = Theme.ALL.first { it.name == n }
    private fun wear(n: String) = ui { store.change { set(n).wear(it) } }
    private fun full(n: String) { dev.waitForIdle(1500); Thread.sleep(900); dev.takeScreenshot(File(dir, "$n.png"), 1f, 100) }
    private val bare = Prefs(navButtons = false)
    private fun journal() { sh("am start -W -n app.demo.journal/android.app.Activity"); dev.wait(Until.hasObject(By.pkg("app.demo.journal")), 8000); Thread.sleep(2500) }
    private fun act(l: String) = Note.Act(l, if (l == "Reply") android.app.PendingIntent.getBroadcast(ctx, 9, Intent("film.reply").setPackage(ctx.packageName), android.app.PendingIntent.FLAG_MUTABLE) else android.app.PendingIntent.getActivity(ctx, l.hashCode(), Intent(ctx, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE), if (l == "Reply") android.app.RemoteInput.Builder("t").setLabel("Reply").build() else null)
    private fun some(): List<Note> { val t = System.currentTimeMillis(); fun n(i: Int, a: String, h: String, w: String, min: Int, l: List<Note.Act> = emptyList(), stays: Boolean = false, f: Float? = null) = Note("n$i", "app.demo.$a", h, w, t - min * 60_000L, stays, null, l, f)
        return listOf(n(1, "messages", "Sunday hike", "Mira: The weather looks perfect\nTheo: I'll bring the coffee", 1, listOf(act("Reply"), act("Mark as read"))), n(2, "calendar", "Band practice in 30 minutes", "Studio B, bring the pedal board", 6, listOf(act("Snooze"))), n(3, "podcasts", "New episode", "How a city learned to listen to its river", 24), n(4, "files", "Moving pictures", "61 of 90 files", 2, stays = true, f = .68f)) }

    // ---- the takes ----
    /** Every finished set, one flying into the next. */
    @Test fun morph() { stage({ set("Quiet slate").wear(this) }, bare); speed(34f)
        film("morph") { rest(150); for (n in listOf("Neon noir", "Candy shop", "Rice paper", "Carbon", "Acid rave", "Deep sea", "Cobalt arcade")) { clock(10, 9); Thread.sleep(500); mark("set:" + n.replace(' ', '_')); wear(n); rest(950) } } }
    /** One hand on the three dials. */
    @Test fun dials() { stage({ copy(look = Look(4, 12, 34, 3)) }); tag("Style").click(); tag("Shuffle"); Thread.sleep(1200); val b = listOf("Minimal", "Calm", "Soft").map { tag("dial $it").visibleBounds }; speed(34f)
        film("dials") { rest(120); for ((i, far) in listOf(.94f, .80f, .84f).withIndex()) { clock(10, 9); Thread.sleep(600); val r = b[i]; mark("dial$i"); val x0 = r.right - 24f; Hand(x0, r.exactCenterY()).nudge(-34f, 0f).to(x0 - r.width() * far, r.exactCenterY(), if (i == 0) 2600 else 1700).stay(80).lift(); rest(650) } } }
    @Test fun shuffle() { stage({ copy(look = Look(60, 70, 40, 77)) }); tag("Style").click(); val b = tag("Shuffle").visibleBounds; Thread.sleep(1200); speed(34f)
        film("shuffle") { rest(100); repeat(10) { clock(10, 9); Thread.sleep(400); press(b.exactCenterX(), b.exactCenterY()); mark("look:" + ShareCode.encode(store.state.value.look)); rest(850) } } }
    /** Tap a piece, change only that; then drag one. */
    @Test fun edit() { stage({ set("Neon noir").wear(this) }); tag("Style").click(); tag("Edit"); Thread.sleep(900); speed(34f)
        film("edit") { rest(100); press("Edit"); rest(700); val c = look(By.desc(java.util.regex.Pattern.compile("[0-9]{1,2}:[0-9]{2}.*")).pkg(pkg), 3000)?.visibleBounds; if (c != null) press(c.exactCenterX(), c.exactCenterY()) else press("Clock"); rest(600); clock(10, 9)
            for (t in listOf("Stacked", "Ring", "Words", "Line")) { press(t); rest(700) }; press("colour 2"); rest(500); clock(10, 9); press("Back"); rest(500)
            val p = look(By.desc(java.util.regex.Pattern.compile("Music.*")).pkg(pkg), 3000)!!.visibleBounds; Hand(p.exactCenterX(), p.exactCenterY()).nudge(0f, 40f).to(p.exactCenterX() + p.width() * 1.1f, p.exactCenterY() + p.height() * .9f, 900).stay(80).lift(); rest(500); press("Undo"); rest(600) } }
    /** The list of all apps comes with the finger, scrolls, jumps to a letter and leaves. */
    @Test fun apps() { stage({ set("Candy shop").wear(this) }, bare); speed(34f); sh("settings put secure long_press_timeout 30000")
        film("apps") { rest(100); Hand(w * .55f, h * .8f).nudge(0f, -50f).to(w * .55f, h * .24f, 900).lift(); rest(700); clock(10, 9); Hand(w * .6f, h * .72f).nudge(0f, -45f).to(w * .6f, h * .3f, 900).lift(); rest(250); clock(10, 9)
            val b = tag("App or command").visibleBounds; val f = Hand(b.left + 60f, b.exactCenterY()).nudge(45f, 0f).to(b.left + b.width() * .455f, b.exactCenterY(), 1100).stay(250); f.lift(); rest(700); clock(10, 9); dev.pressBack(); rest(350); Hand(w * .5f, h * .3f).nudge(0f, 45f).to(w * .5f, h * .85f, 800).lift(); rest(500) }
        sh("settings put secure long_press_timeout 400") }
    @Test fun lists() { sh("settings put secure long_press_timeout 30000"); for (n in listOf("Cobalt arcade", "Poppy print", "Neon noir")) { speed(1f); stage({ set(n).wear(this) }, bare); speed(34f); film("list-" + n.lowercase().replace(' ', '-')) { rest(60); Hand(w * .55f, h * .8f).nudge(0f, -50f).to(w * .55f, h * .24f, 750).lift(); rest(600) } }; sh("settings put secure long_press_timeout 400") }
    /** The ring: a notification, a call, and the card it opens. */
    @Test fun ring() { val sound = ctx.getSystemService(AudioManager::class.java)!!
        stage({ set("Deep sea").wear(this).let { it.copy(prefs = it.prefs.copy(ringKind = 6)) } }, bare.copy(ring = true)); val u = com.uruj.launcher.Over.spotAt(app, com.uruj.launcher.Over.hole(app)); note("hole ${com.uruj.launcher.Over.hole(app)} spot $u")
        speed(34f); film("ring") { rest(100); mark("note"); badges = badges + ("app.demo.messages" to 4); rest(1300); clock(10, 9); mark("rings"); runCatching { sound.mode = AudioManager.MODE_RINGTONE }; rest(3300); clock(10, 9); mark("call"); sound.mode = AudioManager.MODE_IN_COMMUNICATION; rest(2300); mark("over"); sound.mode = AudioManager.MODE_NORMAL; rest(500) }
        speed(1f); val songs = listOf("Paper Lanterns" to "Low Tide Club", "Northbound" to "The Night Ferries", "Slow Morning" to "Ines & Otto"); var i = 0; val player = android.media.session.MediaSession(ctx, "film")
        fun song() { val (t, by) = songs[i % songs.size]; player.setMetadata(android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, t).putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, by).build()); player.setPlaybackState(android.media.session.PlaybackState.Builder().setActions(android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT or android.media.session.PlaybackState.ACTION_PLAY_PAUSE).setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f).build()) }
        ui { player.setCallback(object : android.media.session.MediaSession.Callback() { override fun onSkipToNext() { i++; song() } }); song(); player.isActive = true }; Thread.sleep(1500); clock(10, 9); val d = ctx.resources.displayMetrics.density
        // The card goes away by itself after six real seconds, and one opening lasts longer than that here: while it's filmed, it stays.
        val stay = scope.launch { while (true) { ui { for (v in android.view.inspector.WindowInspector.getGlobalWindowViews()) if (v is com.uruj.launcher.Island) runCatching { v.removeCallbacks(com.uruj.launcher.Island::class.java.getDeclaredField("away").apply { isAccessible = true }.get(v) as Runnable) } }; kotlinx.coroutines.delay(700) } }
        speed(34f); film("card", true) { rest(120); press(u.exactCenterX(), u.exactCenterY()); rest(750); val hole = com.uruj.launcher.Over.hole(app)!!; val y = max(hole.bottom + 8 * d, 40 * d) + 25 * d; val x = w - 12 * d - 16 * d - 44 * d * .5f; press(x, y); rest(750); press(x, y); rest(750); press(w / 2, h * .7f); rest(450) }; stay.cancel(); ui { player.isActive = false; player.release() } }
    /** The edge panel over another app. */
    @Test fun edge() { sh("settings put secure long_press_timeout 30000"); for (n in listOf("Gold leaf", "Cobalt arcade")) { speed(1f); stage({ set(n).wear(this) }, bare.copy(edge = true)); journal(); clock(10, 9); val y = h * .43f; val d = ctx.resources.displayMetrics.density; speed(34f)
        film("edge-" + n.lowercase().replace(' ', '-')) { rest(100); val f = Hand(w - 8, y).nudge(-20 * d, 0f).to(w - 92 * d, y, 450).stay(250); f.to(w - 74 * d, y + 150 * d, 900).to(w - 74 * d, y - 60 * d, 700).stay(120); f.to(w - 6 * d, y - 60 * d, 260).lift(); rest(80); press(w * .2f, h * .8f); rest(350) } }; sh("settings put secure long_press_timeout 400") }
    /** The launcher's own shade, over another app. */
    @Test fun shade() { sh("settings put secure long_press_timeout 30000"); for (n in listOf("Candy shop", "Neon noir")) { speed(1f); notes = some(); stage({ set(n).wear(this) }, bare.copy(shade = true, ring = true)); notes = some(); journal(); clock(10, 9); val u = com.uruj.launcher.Over.spotAt(app, com.uruj.launcher.Over.hole(app)); speed(34f)
        film("shade-" + n.lowercase().replace(' ', '-')) { rest(100); Hand(u.exactCenterX(), u.exactCenterY()).nudge(0f, 46f).to(u.exactCenterX(), h * .72f, 1100).lift(); rest(800); clock(10, 9); mark("open"); Hand(w * .5f, h * .8f).nudge(0f, -46f).to(w * .5f, h * .2f, 750).lift(); rest(500) }; notes = emptyList(); home() }; sh("settings put secure long_press_timeout 400") }
    /** Ten in the evening, and the night scene. */
    @Test fun scene() { for (n in listOf("Mint soda", "Candy shop")) { speed(1f); stage({ set(n).wear(this).let { s -> s.copy(scenes = listOf(SceneIdeas.ALL[0].make(s.look).copy(id = "s1", home = s.home.take(6)))) } }, bare, 21, 59); speed(34f)
        film("scene-" + n.lowercase().replace(' ', '-')) { rest(120); hold = 22 to 0; clock(22, 0); mark("ten"); ui { desk.wear("s1") }; rest(1300) } } }
    @Test fun share() { stage({ set("Candy shop").wear(this) }); tag("Style").click(); tag("Share"); Thread.sleep(900); speed(34f)
        film("share") { rest(100); press("Share"); rest(900); clock(10, 9); mark("page"); press("Share the whole setup"); rest(1100) }; speed(1f); shot("give"); dev.pressBack(); tag("Paste a code"); val o = ShareCode.encode(set("Acid rave").look); speed(34f); clock(10, 9)
        film("load") { rest(150); mark("load"); tag("Paste a code").text = o; rest(1500) } }
    @Test fun sets() { stage({ set("Deep sea").wear(this) }); tag("Style").click(); tag("Finished sets").click(); tag("gallery"); Thread.sleep(6000); speed(34f)
        film("sets") { rest(150); Hand(w * .5f, h * .82f).nudge(0f, -40f).to(w * .5f, h * .18f, 1300).lift(); clock(10, 9); rest(120); Hand(w * .5f, h * .82f).nudge(0f, -40f).to(w * .5f, h * .22f, 1300).lift(); rest(300) } }
    private val shelf get() = listOf(BoardItem(-1, 182, cols = 4, kind = "clock::"), BoardItem(-2, 182, cols = 2, kind = "weather:screen:"), BoardItem(-3, 182, cols = 2, kind = "radar::"), BoardItem(-4, 86, cols = 4, kind = "event:event:"), BoardItem(-5, 86, cols = 1, kind = "steps:steps:ring"), BoardItem(-6, 86, cols = 2, kind = "battery:battery:bar"), BoardItem(-7, 86, cols = 1, kind = "alerts:alerts:ring"), BoardItem(-8, 182, cols = 4, kind = "graph::"))
    @Test fun widgets() { sh("settings put secure long_press_timeout 30000"); for (n in listOf("Mint soda", "Neon noir", "Arctic")) { speed(1f); stage({ set(n).wear(this).copy(board = shelf) }, bare); speed(34f); film("widgets-" + n.lowercase().replace(' ', '-')) { rest(100); Hand(w * .88f, h * .5f).nudge(-50f, 0f).to(w * .1f, h * .5f, 850).lift(); rest(700) }; speed(1f); full("widgets-$n") }; sh("settings put secure long_press_timeout 400") }
    // ---- takes for the short clips, one feature each ----
    private fun words(field: String, t: String, ms: Int = 95) { val f = tag(field); for (i in 1..t.length) { f.text = t.take(i); mark("key"); rest(ms) } }
    private fun mark(t: String) = cam?.mark(t) ?: Unit
    /** Light runs round the screen: a message on home, then the charger, then a message over another app. */
    @Test fun lightsGlow() = lights("Neon noir", com.uruj.launcher.draw.Lights.GLOW)
    @Test fun lightsComets() = lights("Deep sea", com.uruj.launcher.draw.Lights.COMETS)
    private fun lights(n: String, kind: Int) { speed(1f); val p = bare.copy(lights = true, lightKind = kind, lightWide = 70); stage({ set(n).wear(this).copy(prefs = p.copy(met = setOf("pay", "ring", "hint"))) }, p); speed(34f)
        film("lights-" + n.lowercase().replace(' ', '-')) { rest(150); mark("note"); ui { com.uruj.launcher.Above.lights(com.uruj.launcher.draw.Lights.NOTE) }; rest(3200); clock(10, 9); mark("power"); ui { com.uruj.launcher.Above.lights(com.uruj.launcher.draw.Lights.POWER) }; rest(2900) } }
    @Test fun lightsOver() { speed(1f); val p = bare.copy(lights = true, lightKind = com.uruj.launcher.draw.Lights.DASHES, lightWide = 70); stage({ set("Cobalt arcade").wear(this).copy(prefs = p.copy(met = setOf("pay", "ring", "hint"))) }, p); journal(); clock(10, 9); speed(34f)
        film("lights-app") { rest(150); mark("note"); ui { com.uruj.launcher.Above.lights(com.uruj.launcher.draw.Lights.NOTE) }; rest(3200) } }
    /** Words in the search bar: an app, a timer, a sum, and a wish. */
    @Test fun command() { stage({ set("Carbon").wear(this) }); tag("Apps").click(); tag("app list"); Thread.sleep(900); speed(34f)
        film("command") { rest(150); for (t in listOf("mus", "timer 5", "48*12")) { mark("say:" + t.replace(' ', '_')); words("App or command", t); rest(900); clock(10, 9); tag("App or command").text = ""; rest(160) }
            mark("say:more_geek"); words("App or command", "more geek"); rest(500); press("offer More geek"); rest(1500) } }
    /** What the icons say: time spent, what waits, and what was left alone. */
    private var tired = emptySet<String>()
    @Test fun living() { val all = badges; badges = emptyMap(); for (n in listOf("Neon noir", "Mint soda")) { speed(1f); badges = emptyMap(); tired = emptySet(); stage({ set(n).wear(this) }, bare); speed(34f)
        film("living-" + n.lowercase().replace(' ', '-')) { rest(200); for (i in 1..3) { mark("badge"); badges = badges + ("app.demo.messages" to i); rest(300) }; mark("badge"); badges = badges + ("app.demo.mail" to 12); rest(350); mark("badge"); badges = badges + ("app.demo.tasks" to 1); rest(700); clock(10, 9); mark("tired"); tired = setOf("books", "translate", "recipes", "fitness", "wallet"); rest(1300) } }; badges = all; tired = emptySet() }
    /** Hold an app, read what waits, answer it. */
    @Test fun peek() { notes = some(); stage({ set("Mint soda").wear(this) }, bare.copy(peek = true)); notes = some(); val b = look(By.desc(java.util.regex.Pattern.compile("Messages.*")).pkg(pkg), 4000)!!.visibleBounds; speed(34f)
        film("peek") { rest(150); mark("tap", b.exactCenterX(), b.exactCenterY()); val f = Hand(b.exactCenterX(), b.exactCenterY()); Thread.sleep(900); rest(120); f.lift(); mark("open"); rest(1100); clock(10, 9); press("Reply"); rest(500); words("Reply", "See you there!", 60); rest(250); val q = tag("Send").visibleBounds; press(q.exactCenterX(), q.exactCenterY()); mark("sent"); rest(200); notes = some().drop(1); badges = badges - "app.demo.messages"; rest(900); dev.pressBack(); rest(700) }; notes = emptyList(); badges = mapOf("app.demo.messages" to 3, "app.demo.mail" to 12, "app.demo.tasks" to 1) }
    /** One piece, many styles. */
    @Test fun wearing() { for (id in listOf(Piece.EDGE, Piece.CARD)) { speed(1f); stage({ set("Candy shop").wear(this) }); ui { MainActivity.edit(ctx, "wear $id") }; tag("wear stage"); Thread.sleep(1500); speed(34f)
        film("wear-$id") { rest(200); for (n in listOf("Glass", "Black", "Night line", "Paper")) { if (!has(n, 300)) break; press(n); mark("style:" + n.replace(' ', '_')); rest(750); clock(10, 9) } }; speed(1f); shot("wear-$id"); home() } }
    /** The ring's own page: every style, called and noticed. */
    @Test fun rings() { stage({ set("Gold leaf").wear(this) }, Prefs(ring = true)); ui { MainActivity.edit(ctx, "ring") }; tag("ring stage"); Thread.sleep(1500); speed(34f)
        film("rings") { rest(150); press("Ringing"); rest(500); for (n in listOf("Double", "Segments", "Dots")) { press(n); mark("style:$n"); rest(300); press("Ringing"); rest(950); clock(10, 9) } }; speed(1f); shot("rings") }
    /** Two taps on an empty spot. It needs the accessibility extras, which the clip says. */
    @Test fun lock() { speed(1f); sh("settings put secure enabled_accessibility_services $pkg/com.uruj.launcher.Hands"); sh("settings put secure accessibility_enabled 1"); val end = SystemClock.uptimeMillis() + 15_000; while (!com.uruj.launcher.Hands.on && SystemClock.uptimeMillis() < end) Thread.sleep(200)
        stage({ set("Rice paper").wear(this) }, bare); speed(34f); film("lock") { rest(400); press(w * .5f, h * .5f); Thread.sleep(110); press(w * .5f, h * .5f); mark("locked"); val pm = ctx.getSystemService(android.os.PowerManager::class.java)!!; val by = SystemClock.uptimeMillis() + 9000; while (pm.isInteractive && SystemClock.uptimeMillis() < by) Thread.sleep(20); if (!pm.isInteractive) mark("dark") else wrong += "two taps didn't lock"; rest(200) }; dev.wakeUp(); sh("wm dismiss-keyguard"); speed(1f); sh("settings delete secure enabled_accessibility_services") }
    /** The page that says what it can't do. */
    @Test fun privacy() { stage({ set("Gold leaf").wear(this) }); tag("Apps").click(); tag("Settings").click(); repeat(8) { if (!has("Privacy", 600)) { Finger(w * .5f, h * .8f).to(w * .5f, h * .45f, 400).hold(80).up() } }; tag("Privacy").click(); tag("privacy"); Thread.sleep(1200); speed(34f)
        film("privacy") { rest(500); Hand(w * .5f, h * .8f).nudge(0f, -46f).to(w * .5f, h * .45f, 1400).lift(); rest(700) }; speed(1f); shot("privacy") }
    /** Still pictures at full size. */
    @Test fun stills() { stage({ this }, bare); speed(1f); Theme.ALL.forEach { t -> clock(10, 9); wear(t.name); Thread.sleep(1500); full("set-${t.name}") }; ReadyLooks.ALL.forEachIndexed { i, k -> clock(10, 9); look(k); Thread.sleep(1500); full("look-%02d".format(i)) } }
    @Test fun pages() { stage({ set("Deep sea").wear(this) }); speed(1f); fun lookAt(n: String) = n.lowercase().replace(' ', '-')
        for (n in listOf("Candy shop", "Cobalt arcade", "Poppy print", "Neon noir", "Rice paper", "Monolith", "Mint soda", "Arctic", "Terracotta")) { clock(10, 9); wear(n); Thread.sleep(900); tag("Apps").click(); tag("app list"); Thread.sleep(700); full("list-${lookAt(n)}"); tag("Close").click(); gone("app list"); tag("Style").click(); tag("Shuffle"); Thread.sleep(2500); full("dials-${lookAt(n)}"); dev.pressBack(); gone("Shuffle"); Thread.sleep(400) }
        for (n in listOf("Gold leaf", "Deep sea", "Neon noir", "Candy shop")) { clock(10, 9); wear(n); ui { MainActivity.edit(ctx, "ring") }; tag("ring stage"); Thread.sleep(900); full("ringpage-${lookAt(n)}"); home() }
        clock(10, 9); wear("Deep sea"); tag("Style").click(); tag("Finished sets").click(); tag("gallery"); Thread.sleep(6000); full("gallery"); home(); wear("Candy shop"); tag("Style").click(); tag("Explore").click(); tag("explore"); Thread.sleep(1500); full("explore"); home() }
}
