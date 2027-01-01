package com.urujlabs.unplain.core

/** One setting, and the words people may look for it with. [page] is where it is. With [flip] it is a switch of its own, to press right in the list. */
class Find(val title: String, val sub: String, val page: String, val also: List<String> = emptyList(), val flip: Boolean = false)

/** Every setting by name, for the search on top of Settings and for the command bar. */
object Finds {
    private fun f(title: String, sub: String, page: String, vararg also: String) = Find(title, sub, page, also.toList())
    private fun flip(title: String, sub: String, id: String, vararg also: String) = Find(title, sub, id, also.toList(), true)
    val ALL = listOf(
        flip("Lock home", "Nothing on it moves by accident", "lock", "lock the arrangement", "grid lock", "layout lock", "lock layout", "freeze icons", "keep in place", "unlock home"),
        flip("Seconds in the clock", "In every look", "seconds", "show seconds", "ticking clock", "time seconds"),
        flip("24-hour clock", "Or AM and PM", "clock24", "12 hour", "am pm", "time format"),
        flip("Status bar", "Android's own clock and icons on top", "status", "hide status bar", "full screen", "notch"),
        flip("Apps and Style buttons", "At the bottom of home", "buttons", "navigation buttons", "hide buttons"),
        flip("Apps for this hour", "What you usually open around now", "soon", "suggestions", "suggested apps", "recent apps"),
        flip("Haptics", "A small tick when something is held or moved", "haptics", "vibration", "vibrate"),
        f("Layout and grid size", "Tidy grid, 4 × 6 to 10 × 10, or a free look", "layout", "grid", "columns", "rows", "dock", "auto arrange", "tidy grid", "icon spacing"),
        f("Move and resize", "Pull an edge, or drag a piece", "resize", "size of icons", "widget size", "arrange"),
        f("Clock", "Style, size, seconds and the date", "clock", "digital clock", "analog clock", "date"),
        f("Colours", "24 palettes", "palette", "colors", "theme", "accent", "dark mode", "light mode"),
        f("Font", "Of the whole look", "font", "typeface", "letters", "text size"),
        f("App names", "Their font and size, or none at all", "names", "labels", "hide names", "icon text", "dots font"),
        f("Icons", "How they are drawn, and how large", "icon", "icon shape", "icon size", "real icons"),
        f("Icon pack", "Packs made for Nova and similar", "packs", "nova", "third party icons"),
        f("Wallpaper", "Drawn, your photo, or the phone's own", "wall", "background", "photo", "picture"),
        f("Badges and Peek", "Numbers or dots, and reading without opening", "icons", "notification dots", "unread count", "badge", "moon", "arrow", "bar under icons", "line under icons", "circle around icons", "hollow ring", "empty circle", "missed notifications", "cleared notifications", "large apps", "news on large apps"),
        f("What the badges count", "Every app in the shade, and what isn't counted", "counts", "missing badge", "wrong number", "no badge", "notification count", "badge stays", "stuck badge", "clear badge", "chat bubble", "unread"),
        f("Gestures", "What swipes, taps and holds do", "gestures", "swipe", "double tap", "lock screen", "hold"),
        f("Camera ring", "Style, colour, size, and what it shows", "ring", "notch", "punch hole", "dynamic island", "calls"),
        f("Edge lights", "For notifications, calls and charging", "lights", "horizon lights", "edge lighting", "led"),
        f("Edge panel", "Apps and tools at the side, and how it opens", "edge", "sidebar", "side panel", "slide", "quick apps"),
        f("Notification shade", "Your own, on home and over other apps", "over", "notifications", "quick settings", "pull down"),
        f("Over other apps", "Ring, lights, panel and shade", "over", "overlay", "display over"),
        f("Scenes", "Homes that switch by themselves", "scenes", "night", "work mode", "schedule", "automation"),
        f("Finished sets", "Home, ring, panel and pages together", "gallery", "themes", "presets", "looks"),
        f("A home you already know", "Rows, a dock, your own icons and wallpaper", "familiar", "normal launcher", "stock", "classic", "simple"),
        f("Turn back the day", "What waited earlier today", "rewind", "notification history", "history"),
        f("Hidden apps", "Show them again", "hidden", "hide app"),
        f("Widgets", "From any app, or our own", "board", "add widget"),
        f("Style the pages", "Background, blur and shape of lists and settings", "wear pages", "app drawer", "blur", "transparency"),
        f("Share the whole setup", "As a file or a code", "give", "export", "qr", "send"),
        f("Bring a setup in", "From the old Unplain, or out of a backup", "move", "backup", "restore", "load a backup", "import", "move", "transfer", "old unplain", "new phone", "uninstall old"),
        f("Accessibility extras", "Lock by double tap, screenshots, split screen", "extras", "accessibility", "google pay"),
        f("Power tools", "Freeze apps, colour the phone. Needs Shizuku", "power", "shizuku", "freeze", "root"),
        f("The guide", "Six cards for the first day", "guide", "help", "tutorial", "how to"),
        f("Explore", "Everything it can do, in moving pictures", "explore", "features", "what's new"),
        f("Privacy", "What it reads, and that nothing leaves the phone", "privacy", "permissions", "data"),
    )
    /** The settings that fit [q], best first. A setting's own name counts for more than the other words for it. */
    fun search(q: String): List<Find> = if (q.isBlank()) emptyList() else ALL.map { x -> x to maxOf(Search.score(x.title, q), x.also.maxOfOrNull { Search.score(it, q) }?.minus(120) ?: 0) }.filter { it.second >= 180 }.sortedByDescending { it.second / 100 }.map { it.first }
}
