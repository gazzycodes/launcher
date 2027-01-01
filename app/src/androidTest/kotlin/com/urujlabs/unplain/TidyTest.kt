package com.urujlabs.unplain

import android.graphics.Point
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.*
import com.urujlabs.unplain.core.*
import com.urujlabs.unplain.ui.Meet
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Hands for moving, sizing and choosing single pieces of home. */
abstract class Tidy : Walk() {
    /** No app on home lies on another. */
    /** Honeycomb cells reach into the row above and below them, so there a little of that is right. */
    protected fun apart(why: String) { val hive = Engine.derive(store.state.value.look).layout == 8; val a = spots(); for ((k, x) in a) for ((l, y) in a) if (k < l && Rect.intersects(Rect(x).apply { inset(12, if (hive) height() / 7 else 12) }, Rect(y).apply { inset(12, if (hive) height() / 7 else 12) })) wrong += "$why: ${name(k)} at $x lies on ${name(l)} at $y" }
    protected val d get() = ctx.resources.displayMetrics.density
    protected fun name(k: String) = store.state.value.let { s -> s.folders[k]?.name ?: s.own[k]?.label ?: app.desk.app(k)!!.name }
    protected fun spot(k: String): Rect? = look(By.desc(Pattern.compile(Pattern.quote(name(k)) + "(, .*)?")).pkg(pkg), 2500)?.visibleBounds
    /** Where every app on home is right now. */
    protected fun spots(): Map<String, Rect> { Thread.sleep(900); return store.state.value.home.filter { !it.startsWith(HomeState.GAP) }.mapNotNull { k -> spot(k)?.let { k to it } }.toMap() }
    protected fun stay(why: String, a: Map<String, Rect>, but: Set<String> = emptySet()) { val b = spots(); for ((k, r) in a) if (k !in but) { val n = b[k]; if (n == null || kotlin.math.abs(n.left - r.left) > 3 || kotlin.math.abs(n.top - r.top) > 3) wrong += "$why: ${name(k)} was at $r and is at $n" } }
    protected fun box() = look(By.desc("Add an app here"), 2500)
    protected fun tap(r: Rect) { dev.click(r.centerX(), r.centerY()); Thread.sleep(600) }
    protected fun holdOn(r: Rect) { val f = Finger(r.exactCenterX(), r.exactCenterY()); Thread.sleep(900); f.up() }
    /** Finds something in a sheet that may have to be scrolled, down or along the row that [near] is in. */
    protected fun reach(t: String, near: String? = null, far: Boolean = false): UiObject2 { val ok = { o: UiObject2 -> o.visibleBounds.let { it.width() > 40 && it.height() > 40 && it.bottom <= h && it.exactCenterY() < h * .9f } }; look(By.res(t), 700)?.let { if (ok(it)) return it }
        repeat(if (far) 24 else 9) { n -> val o = near?.let { look(By.res(it), 400) }; if (o != null) { val y = o.visibleBounds.exactCenterY(); Finger(w * .8f, y).to(w * .3f, y, 350).hold(80).up() } else { val y = h * .9f; Finger(w * .06f, y).to(w * .06f, if (far) h * .45f else y - 260, 350).hold(80).up() }; look(By.res(t), 500)?.let { if (ok(it)) return it } }; return tag(t) }
    protected fun row(t: String, start: String): UiObject2 { look(By.res(t), 500)?.let { if (it.visibleBounds.width() > 60) return it }; val y = tag(start).visibleBounds.exactCenterY(); repeat(12) { Finger(w * .8f, y).to(w * .4f, y, 350).hold(80).up(); look(By.res(t), 400)?.let { if (it.visibleBounds.width() > 60) return it } }; return tag(t) }
    protected fun fresh(k: Look, n: Int = 10) { ready(k); ui { store.update { s -> s.copy(home = s.home.filter { !it.startsWith(HomeState.GAP) && !it.startsWith(HomeState.FOLDER) }.take(n), folders = emptyMap(), grids = emptyMap(), nudges = emptyMap(), stretch = emptyMap(), trims = emptyMap(), own = emptyMap(), scenes = emptyList(), clockColor = null) } }; Thread.sleep(900); remember() }
    protected val s get() = store.state.value
    protected fun edit(page: String? = null) { tag("Style").click(); tag("Edit").click(); Thread.sleep(700); if (page != null) { tag(page).click(); Thread.sleep(600) } }
    protected fun done() { repeat(4) { if (!atHome()) { dev.pressBack(); Thread.sleep(500) } }; home() }
    /** Drags the grip on the right lower corner of the piece that is picked. The preview is smaller than the screen, and so are the steps. */
    protected fun corner(r: Rect, dx: Float, dy: Float) { Finger(r.right.toFloat() - 3, r.bottom.toFloat() - 3).to(r.right + dx, r.bottom + dy, 700).hold(120).up(); Thread.sleep(500) }
    protected fun act() = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).first()
    protected fun find(v: android.view.View): com.urujlabs.unplain.ui.HomeView? = v as? com.urujlabs.unplain.ui.HomeView ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
}

/** Places that stay, the tidy grid, sizes and fonts of single pieces, seconds, and the guide: all by finger, as someone would. */
@RunWith(AndroidJUnit4::class) class TidyTest : Tidy() {
    /** What the messy looks do now: an app that goes leaves its place, and one that comes takes it. Nothing else moves. */
    @Test fun a_placesStay() {
        for (l in listOf(6, 5, 0)) { val k = ReadyLooks.ALL[l]; fresh(k); val was = spots(); assertTrue("all of them are there: ${was.size}", was.size >= 5); val key = s.home[1]; holdOn(was.getValue(key)); tag("Take off home").click(); Thread.sleep(900); shot("a-$l-gone"); stay("${k.pins["layout"]}: one taken off", was, setOf(key)); val b = box(); assertNotNull("a box is there instead", b)
            val near = was.getValue(key); assertTrue("right where it was", Rect.intersects(near, b!!.visibleBounds)); b.click(); tag("fill"); shot("a-$l-pick"); val row = look(By.res(Pattern.compile("fill .*")), 3000)!!; val new = row.resourceName.removePrefix("fill "); row.click(); Thread.sleep(900); shot("a-$l-filled"); stay("another one put in", was, setOf(key)); assertNull("the box is gone", dev.findObject(By.desc("Add an app here"))); assertEquals(new, name(s.home[1])); clean("after a place was filled") }
        // from the list of all apps, without anything on home moving
        fresh(ReadyLooks.ALL[6], 10); ui { store.change { it.leave(it.home[4]) } }; val was = spots(); val new = app.desk.apps.all.value!!.first { it.main && it.key !in s.home && it.key !in s.hidden }; list(); tag("App or command").click(); keysUp("list"); tag("App or command").text = new.name; Thread.sleep(700); holdOn(tag("app ${new.name}").visibleBounds); tag("Put on home").click(); Thread.sleep(800); home(); shot("a-from-list"); assertEquals("it took the free place", new.key, s.home[4]); stay("one added from the list", was)
        // home is full: it asks
        val more = app.desk.apps.all.value!!.first { it.main && it.key !in s.home }; ui { store.update { x -> x.copy(home = (x.home + app.desk.apps.all.value!!.map { it.key }.filter { it != more.key }).distinct().take(24)) } }; Thread.sleep(600); val full = spots(); list(); tag("App or command").click(); keysUp("list"); tag("App or command").text = more.name; Thread.sleep(700); holdOn(tag("app ${more.name}").visibleBounds); tag("Put on home").click(); tag("fill"); shot("a-full"); val out = s.home[2]; tag("fill ${name(out)}").click(); Thread.sleep(900); home(); shot("a-swapped"); assertEquals(more.key, s.home[2]); assertFalse(out in s.home); stay("one swapped for another", full, setOf(out))
        // the other two ways
        edit("Layout"); reach("Empty").click(); Thread.sleep(300); shot("a-choice"); assertEquals(Prefs.EMPTY, s.prefs.gaps); done(); val x = spots(); val e = s.home[3]; ui { store.change { it.leave(e) } }; Thread.sleep(800); shot("a-empty"); assertNull("nothing shows there", dev.findObject(By.desc("Add an app here"))); stay("an empty spot", x, setOf(e)); ui { store.change { it.copy(prefs = it.prefs.copy(gaps = Prefs.CLOSE)) } }; val n = s.home.size; ui { store.change { it.leave(it.home[0]) } }; assertEquals(n - 1, s.home.size)
    }
    @Test fun b_grid() {
        fresh(ReadyLooks.ALL[0], 12); val before = s; val n0 = app.desk.store.steps.value.first; edit("Layout"); Thread.sleep(1800); shot("b-layouts"); tag("Tidy grid").click(); Thread.sleep(1200); shot("b-grid"); assertEquals(Grid.LAYOUT, s.look.pins["layout"]); assertEquals("everything has a spot", 13, s.cells.size)
        for ((c, r) in listOf(5 to 5, 6 to 6, 8 to 8, 10 to 10)) { row("grid $c x $r", "grid 4 x 6").click(); Thread.sleep(900); shot("b-$c-$r-edit"); assertEquals(c to r, Grid.size(s.look)); assertTrue("all fit on $c by $r", s.unseated.isEmpty()); done(); val a = spots(); shot("b-$c-$r"); assertEquals("each app is there once on $c by $r", 12, a.values.toSet().size); assertTrue("none lies on another", a.values.all { x -> a.values.count { Rect.intersects(Rect(it).apply { inset(2, 2) }, Rect(x).apply { inset(2, 2) }) } == 1 }); edit("Layout"); Thread.sleep(500) }
        done(); ui { repeat(app.desk.store.steps.value.first - n0) { store.undo() } }; assertEquals("undo brings the free look back", before.look, s.look); Thread.sleep(700)
        ReadyLooks.ALL.forEachIndexed { i, k -> val (c, r) = Grid.SIZES[i % Grid.SIZES.size]; look(k.pin("layout", Grid.LAYOUT).pin("cols", c).pin("rows", r).pin("seconds", i % 2)); Thread.sleep(900); shot("b-look-%02d".format(i)) }
        look(ReadyLooks.ALL[4].pin("layout", Grid.LAYOUT)); remember(); list(); Thread.sleep(800); shot("b-list"); button(); clean("the list over a tidy grid")
    }
    @Test fun c_gridByHand() {
        fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 10); val was = spots(); val a = s.home[0]; val b = s.home[1]; val cell = s.cells.getValue(a)
        // hold and drag on home itself
        val r = was.getValue(a); val rw = r.width().toFloat(); val rh = r.height().toFloat(); val to = Cell(cell.x, cell.y - 1); assertTrue("free above: ${s.cells}", s.cells.values.none { it.hits(to) }); val f = Finger(r.exactCenterX(), r.exactCenterY()); Thread.sleep(900); f.to(r.exactCenterX(), r.exactCenterY() - rh * .5f, 300).to(r.exactCenterX(), r.exactCenterY() - rh, 300); shot("c-dragging"); f.hold(200).up(); Thread.sleep(700); shot("c-dropped"); assertEquals(to, s.cells[a]); stay("one app moved up", was, setOf(a)); assertNull("no box for one that was only moved", dev.findObject(By.desc("Add an app here")))
        // dropped on another app's edge they change places, in its middle they make a folder
        val p = spots(); val g = Finger(p.getValue(b).exactCenterX(), p.getValue(b).exactCenterY()); Thread.sleep(900); val t = p.getValue(s.home[2]); g.to(t.exactCenterX(), p.getValue(b).exactCenterY() - 60, 200).to(t.exactCenterX(), t.exactCenterY(), 300).hold(200).up(); Thread.sleep(900); shot("c-folder"); assertEquals("a folder", 1, s.folders.size); stay("a folder was made", p, setOf(b, s.folders.values.first().apps[0])); assertNotNull(box()); ui { store.undo() }; Thread.sleep(700)
        // larger by its corner, while editing
        edit(); spot(a)!!.let { tap(it) }; assertTrue("its page opens", has("Take off home")); val z = spot(a)!!; val now = s.cells.getValue(a); corner(z, z.width() * 1.1f, z.height() * 1.1f); shot("c-larger"); s.cells.getValue(a).let { assertEquals("two by two", 2 to 2, it.w to it.h); assertEquals(now.x to now.y, it.x to it.y) }; val big = spot(a)!!; corner(big, -z.width() * 1.05f, 0f); shot("c-narrow"); assertEquals(1 to 2, s.cells.getValue(a).let { it.w to it.h })
        tag("Size").click(); Thread.sleep(300); val bar = reach("slider Width").visibleBounds; Finger(bar.left + 30f, bar.exactCenterY()).to(bar.left + bar.width() * .5f, bar.exactCenterY(), 300).up(); Thread.sleep(500); shot("c-slider"); assertTrue("wide by the slider", s.cells.getValue(a).w >= 2); tag("Undo").click(); Thread.sleep(400); assertEquals(1, s.cells.getValue(a).w)
        // the clock, and a free spot
        look(By.desc(Pattern.compile("\\d+:\\d\\d")).pkg(pkg), 3000)!!.let { val c = it.visibleBounds; tap(Rect(c.left + 20, c.top + 10, c.left + 60, c.top + 40)) }; assertTrue(has("Segments")); val c0 = s.cells.getValue("clock"); val c = look(By.desc(Pattern.compile("\\d+:\\d\\d")).pkg(pkg), 3000)!!.visibleBounds; corner(c, -c.width() * .42f, c.height() * .9f); shot("c-clock"); s.cells.getValue("clock").let { assertTrue("the clock is narrower and taller: $c0 to $it", it.w < c0.w && it.h > c0.h) }
        dev.pressBack(); Thread.sleep(600); shot("c-pluses"); done(); clean("after editing the grid"); shot("c-end"); edit("Layout"); reach("Arrange").click(); Thread.sleep(900); shot("c-arranged"); assertTrue(s.unseated.isEmpty()); done()
    }
    @Test fun d_widgetsOnTheGrid() {
        fresh(ReadyLooks.ALL[0].pin("layout", Grid.LAYOUT), 8); val was = spots(); edit(); reach("Add a widget to home").click(); row("own Battery", "own Clock").click(); Thread.sleep(1200); shot("d-added"); val id = s.board.single().id; val key = Grid.board(id); assertTrue("it has a spot", key in s.cells); assertTrue("ready to resize", has("Size")); val b = tag("widget Battery").visibleBounds; val c0 = s.cells.getValue(key); corner(b, b.width() * .5f, b.height() * 1.0f); shot("d-larger"); assertTrue("larger: $c0 to ${s.cells[key]}", s.cells.getValue(key).let { it.w > c0.w || it.h > c0.h })
        tag("Text").click(); row("font Doto", "font auto").click(); Thread.sleep(500); shot("d-font"); assertEquals(11, s.trims[key]?.font); done(); stay("a widget came", was.filterKeys { s.cells[it] != null && !s.cells.getValue(it).hits(s.cells.getValue(key)) }.filterKeys { k -> true }); remember(); val r = tag("widget Battery").visibleBounds
        val f = Finger(r.exactCenterX(), r.exactCenterY()); Thread.sleep(900); f.up(); assertTrue("holding it opens its page", has("Size")); done(); Finger(r.exactCenterX(), r.exactCenterY()).to(r.exactCenterX(), r.exactCenterY() - h * .3f, 140).up(); assertTrue("a swipe that starts on it still opens the apps", has("app list")); button(); clean("a widget on the grid")
        // one that another app draws, taken away and brought back
        val host = com.urujlabs.unplain.ui.Host(app); val pick = host.choices().filter { it.info.configure == null && it.info.provider.packageName != pkg }.let { l -> l.firstOrNull { it.app == "Clock" || it.name.contains("clock", true) } ?: l.first() }; edit(); reach("Add a widget to home").click(); tag("Find a widget").text = pick.name; Thread.sleep(1500); tag(pick.name).click(); Thread.sleep(2500); shot("d-theirs"); assertEquals(2, s.board.size); val t = s.board.last().id; assertTrue(Grid.board(t) in s.cells); done(); shot("d-both")
        ui { store.change { x -> x.copy(board = x.board.filter { it.id != t }) } }; Thread.sleep(600); assertFalse(Grid.board(t) in s.cells); ui { store.undo() }; Thread.sleep(1200); shot("d-undone"); assertTrue("undo brings the widget back", Grid.board(t) in s.cells); assertNull(look(By.text("This widget's app is gone or updating"), 800)); look(ReadyLooks.ALL[6]); Thread.sleep(900); shot("d-free-again"); assertNull("widgets of the grid wait there", dev.findObject(By.res("widget Battery"))); look(ReadyLooks.ALL[0].pin("layout", Grid.LAYOUT)); assertTrue(has("widget Battery"))
    }
    /** The phone turned, with bigger text and after a new start: the grid keeps its order and comes back as it was. */
    @Test fun h_otherWays() {
        fresh(ReadyLooks.ALL[6].pin("layout", Grid.LAYOUT).pin("labels", 1), 10); ui { store.change { it.size(it.home[0], 2, 2).leave(it.home[3]) } }; val was = spots(); val cells = s.cells
        try { dev.setOrientationLeft(); Thread.sleep(2500); shot("h-side") } finally { dev.setOrientationNatural(); Thread.sleep(2000); dev.unfreezeRotation() }
        assertEquals("turning changes nothing", cells, s.cells); stay("back upright", was)
        try { sh("settings put system font_scale 1.5"); Thread.sleep(3500); home(); shot("h-large"); edit("Layout"); Thread.sleep(600); shot("h-large-layout"); done(); edit(); tap(spot(s.home[1])!!); Thread.sleep(500); shot("h-large-app"); done() } finally { sh("settings put system font_scale 1.0"); Thread.sleep(3500); home() }
        assertEquals(cells, s.cells); stay("text at its usual size again", was)
        // Android can throw the launcher away and start it again: the same spots
        ui { act().recreate() }; Thread.sleep(2500); home(); stay("after a new start", was); clean("the grid at the end")
    }
    /** Sizes and fonts on a look that isn't a grid. */
    @Test fun e_onePiece() {
        fresh(ReadyLooks.ALL[6].pin("labels", 1), 10); val was = spots(); edit(); val a = s.home[2]; tap(spot(a)!!); val z = spot(a)!!; corner(z, z.width() * .4f, z.height() * .3f); shot("e-tile"); val st = s.stretch.values.singleOrNull(); assertTrue("wider and taller: $st", st != null && st.w in 120..175 && st.h in 110..160); val y = spot(a)!!; assertTrue("on screen, too: $z to $y", y.width() > z.width() * 1.15f)
        reach("Name").click(); Thread.sleep(400); row("font Doto", "font auto").click(); Thread.sleep(400); shot("e-name-dots"); assertEquals("the dots font for one name", 11, s.own[a]?.font); reach("Font for all names").click(); row("font Anton", "font auto").click(); Thread.sleep(400); shot("e-all-names"); assertEquals(5, s.trims[Trim.NAMES]?.font); dev.pressBack(); Thread.sleep(300); done(); apart("one tile was resized")
        // a widget of the look
        edit(); val w0 = look(By.desc(Pattern.compile("(Battery|Storage|Screen time).*")).pkg(pkg), 3000)!!; tap(w0.visibleBounds); assertTrue(has("Shows")); reach("Text").click(); Thread.sleep(300); val global = s.look; row("font Unbounded", "font auto").click(); val bar = reach("slider Text size").visibleBounds; Finger(bar.exactCenterX(), bar.exactCenterY()).to(bar.right - 30f, bar.exactCenterY(), 300).up(); Thread.sleep(500); shot("e-widget-text"); val t = s.trims.filterKeys { it != Trim.NAMES }.values.single(); assertEquals(4, t.font); assertTrue("large: ${t.text}", (t.text ?: 0) > 50); assertEquals("and nothing but that widget", global, s.look)
        val q = look(By.desc(Pattern.compile("(Battery|Storage|Screen time).*")).pkg(pkg), 3000)!!.visibleBounds; val n0 = s.stretch.size; corner(q, q.width() * .3f, q.height() * .3f); shot("e-widget-size"); assertEquals("its box has a size of its own", n0 + 1, s.stretch.size); reach("Take off home").click(); Thread.sleep(600); shot("e-widget-off"); assertTrue(s.trims.values.any { it.off }); row("Show what you took away", "Add a widget to home").click(); Thread.sleep(400); assertFalse(s.trims.values.any { it.off }); done()
        // an icon that isn't a tile
        fresh(ReadyLooks.ALL[0], 10); edit(); val i = s.home[1]; tap(spot(i)!!); val o = spot(i)!!; corner(o, o.width() * .5f, o.height() * .5f); shot("e-icon"); assertTrue("larger: ${s.own[i]?.size}", (s.own[i]?.size ?: 0) in 50..90); val big = spot(i)!!; assertTrue("and all of it can be pressed", big.width() > o.width() * 1.4f); tag("Auto").click(); Thread.sleep(400); assertNull(s.own[i]); done()
        // everything that can be tapped while editing has a page that opens, in every look
        for ((n, k) in ReadyLooks.ALL.withIndex()) { look(k); Thread.sleep(500); edit(); val all = ArrayList<Pair<String, Rect>>(); ui { val v = find(act().window.decorView)!!; val at = IntArray(2); v.getLocationOnScreen(at); val m = (v.parent as android.view.View).scaleX; for (x in v.hits()) { val c = Rect((x.box.left * m).toInt() + at[0], (x.box.top * m).toInt() + at[1], (x.box.right * m).toInt() + at[0], (x.box.bottom * m).toInt() + at[1]); all += v.idOf(x) to c } }
            for ((id, c) in all.distinctBy { it.first.substringBefore('/') }.take(8)) { tap(c); if (!has("Undo", 2500)) wrong += "$n: nothing opens for $id" }; shot("e-look-%02d".format(n)); done() }
    }
    private fun frames(): Int = sh("dumpsys gfxinfo $pkg").lines().first { "Total frames rendered" in it }.filter { it.isDigit() }.toInt()
    private fun drawn(ms: Long): Int { sh("dumpsys gfxinfo $pkg reset"); Thread.sleep(ms); return frames() }
    @Test fun f_seconds() {
        fresh(ReadyLooks.ALL[0]); edit("Clock"); reach("Seconds").click(); Thread.sleep(300); reach("Date in the clock").click(); Thread.sleep(500); shot("f-on"); assertEquals(1, s.look.pins["seconds"]); assertEquals(1, s.look.pins["date"]); done(); dev.waitForIdle(3000); Thread.sleep(2500)
        val on = drawn(6000); assertTrue("about one picture a second on home: $on in 6", on in 3..14); open("other"); Thread.sleep(1500); val off = drawn(5000); assertTrue("and none behind another app: $off", off <= 1); button(); Thread.sleep(1200); assertTrue("they go on when home is back", drawn(4000) in 2..10)
        // this look shows no network speed, so only the seconds could move
        look(ReadyLooks.ALL[4].pin("seconds", 1)); Thread.sleep(2500); assertTrue("they tick here, too", drawn(4000) in 2..10); list(); Thread.sleep(1500); val behind = drawn(4000); assertTrue("none under the list: $behind", behind <= 2); button(); sh("dumpsys battery unplug"); Thread.sleep(1500); sh("cmd power set-mode 1"); sh("settings put global low_power 1"); Thread.sleep(2500); val saver = drawn(6000); say("in battery saver: $saver pictures in 6 s"); assertTrue("they tick in battery saver, too: $saver", saver in 3..14); sh("cmd power set-mode 0"); sh("settings put global low_power 0"); sh("dumpsys battery reset"); Thread.sleep(1500)
        for (c in 0..6) for ((i, k) in listOf(ReadyLooks.ALL[0], ReadyLooks.ALL[6], ReadyLooks.ALL[4].pin("layout", Grid.LAYOUT)).withIndex()) { look(k.pin("clock", c).pin("seconds", 1).pin("date", 1)); Thread.sleep(700); shot("f-clock-$c-$i") }
        look(ReadyLooks.ALL[0]); Thread.sleep(2500); val calm = (1..2).map { drawn(5000) }; say("without seconds: $calm pictures in 5 s, twice"); assertTrue("a clock without them stands still: $calm", calm.min() <= 3)
    }
    @Test fun g_guide() {
        fresh(ReadyLooks.ALL[3]); list(); tag("Settings").click(); reach("Guide").click(); tag("guide"); Thread.sleep(900); shot("g-1"); for (i in 2..5) { tag("Next").click(); Thread.sleep(1100); shot("g-$i"); if (i == 3) { tag("marks steps"); for (n in 0..3) { Thread.sleep(2300); shot("g-marks-$n") } } }; tag("Tidy grid").click(); Thread.sleep(400); assertEquals(Grid.LAYOUT, s.look.pins["layout"]); shot("g-tidy"); tag("Keep it free").click(); Thread.sleep(400); assertNotEquals(Grid.LAYOUT, s.look.pins["layout"]); Finger(w * .8f, h * .4f).to(w * .2f, h * .4f, 250).up(); Thread.sleep(500); shot("g-5"); tag("Next").click(); Thread.sleep(900); shot("g-6"); assertFalse(has("Skip", 400)); dev.pressBack(); Thread.sleep(500); assertTrue("back goes one card back", has("Skip")); tag("Skip").click(); Thread.sleep(600); assertTrue("and leaves to where it was opened", has("Guide")); button(); clean("after the guide")
        // by itself for someone new, and only once
        ui { Meet.quiet = false; store.update { it.copy(prefs = Prefs(met = setOf("pay", "ring", Meet.NEWS))) } }; tag("guide", 9000); Thread.sleep(500); shot("g-new"); tag("Skip").click(); Thread.sleep(700); button(); Thread.sleep(1500); assertFalse("only once", has("guide", 1200)); shot("g-after")
        // someone who had the launcher before gets one line instead
        ui { store.update { it.copy(prefs = Prefs(met = setOf("pay", "ring", Meet.GUIDE))) } }; tag("hint"); shot("g-news"); tag("Show me").click(); tag("guide"); tag("marks steps"); Thread.sleep(700); shot("g-explore"); dev.pressBack(); Thread.sleep(700); assertFalse("back leaves the guide", has("guide", 700)); button(); Thread.sleep(800); assertFalse(has("hint", 1000)); ui { Meet.quiet = true }
    }
}
