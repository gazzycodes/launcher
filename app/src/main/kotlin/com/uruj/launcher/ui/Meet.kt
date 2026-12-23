package com.uruj.launcher.ui

/** What a page says the first time someone is there. Once, right where it is, and gone as soon as they move on. */
object Meet { class Word(val title: String, val text: String)
    /** Off only while tests walk through. */
    @Volatile var quiet = false
    val ALL = mapOf(
        "apps" to Word("More than apps", "Type a name, a sum, \"timer 10\" or \"more minimal\". Hold an app to style, hide or limit it. Swipe any way to go home."),
        "board" to Word("Your widgets page", "Add widgets from any app, or ours that wear your look. Hold one to move or resize it, or to put it on home."),
        "dials" to Word("Three dials change everything", "Turn them, or press Shuffle. Then tap any piece of home to change only that. Undo is always there."),
        "shade" to Word("This is your own shade", "Swipe a card aside to clear it. Hold a switch to open its page. Android's own shade is one press away at the bottom."),
        "edge" to Word("There is a panel at the edge", "Pull the thin line inwards, slide to an app and let go. Hold the panel to choose what is in it."),
    ) }
