package com.urujlabs.unplain.core

/**
 * The one place that decides what someone has to buy. In the open version, and as long as nothing is sold, everything is free.
 * It only ever stands between someone and an editor or a finished set. What is already set up keeps working, and a setup from someone else loads whole, whatever is in it.
 */
object Pro {
    enum class Part(val words: String) { SETS("All finished sets"), PIECES("Styling the ring's card, edge panel, shade and pages"), RING("The camera ring's editor"), LIGHTS("The edge lights' editor"), SCENES("Scenes that switch your home by themselves") }
    /** Whether this version sells it at all. Set once, when the app starts. */
    @Volatile var sold = false
    @Volatile var bought = false
    fun has() = !sold || bought
    /** The first few sets are free. */
    const val FREE_SETS = 4
    fun free(t: Theme) = Theme.ALL.indexOf(t) in 0 until FREE_SETS
    /** What a page of settings belongs to, or null when it is free. */
    fun of(page: String): Part? = when { page == "ring" -> Part.RING; page == "lights" -> Part.LIGHTS; page.startsWith("wear ") -> Part.PIECES; else -> null }
    /** Making scenes is Pro. Scenes that are there already, like the ones that came with a setup from someone else, can always be opened, changed, switched off and removed. */
    fun newScene(page: String, there: Int) = page == "new" || there == 0
    /** Whether someone has to buy it first. */
    fun shut(p: Part?) = p != null && !has()
}
