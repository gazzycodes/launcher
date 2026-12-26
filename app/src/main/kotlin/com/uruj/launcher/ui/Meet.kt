package com.uruj.launcher.ui

/** What a page says the first time someone is there. Once, right where it is, and gone as soon as they move on. */
object Meet { class Word(val title: String, val text: String)
    /** Off only while tests walk through. */
    @Volatile var quiet = false
    val ALL = mapOf(
        "apps" to Word("More than apps", "Slide a thumb along the search bar to jump to a letter, or type a name, a sum or \"timer 10\". Hold an app for more. Swipe any way to go home."),
        "board" to Word("Your widgets page", "Add widgets from any app, or ours that wear your look. Hold one to move or resize it, or to put it on home."),
        "dials" to Word("Three dials change everything", "Turn them, or press Shuffle. Then tap any piece of home to change only that. Undo is always there."),
        "shade" to Word("This is your own shade", "Swipe a card aside to clear it. Hold a switch to open its page. Android's own shade is one press away at the bottom."),
        "edge" to Word("There is a panel at the edge", "Pull the thin line inwards and tap what you want. Hold the panel to choose what is in it."),
    )
    /** Once, on home, for someone whose launcher was updated to this. */
    const val NEWS = "news12"; val news = Word("The marks on icons are clearer", "A coloured number counts what waits in the shade. The rings are gone: a small grey bar under an icon shows how much you used it today. Settings, Icons and badges has a switch for each.")
    const val GUIDE = "guide" }
