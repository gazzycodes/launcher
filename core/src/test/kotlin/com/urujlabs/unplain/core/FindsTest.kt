package com.urujlabs.unplain.core

import org.junit.Assert.*
import org.junit.Test

class FindsTest {
    @Test fun whatPeopleTypeFindsTheSetting() { for ((q, t) in listOf("lock" to "Lock home", "grid lock" to "Lock home", "grid" to "Layout and grid size", "seconds" to "Seconds in the clock", "Second" to "Seconds in the clock", "sidebar" to "Edge panel", "edge panel" to "Edge panel", "ring" to "Camera ring", "dots" to "App names", "theme" to "Colours", "vibration" to "Haptics", "columns" to "Layout and grid size", "tutorial" to "The guide", "12 hour" to "24-hour clock", "badges" to "Badges and Peek")) assertEquals(q, t, Finds.search(q).firstOrNull()?.title) }
    @Test fun nothingIsFoundForNonsense() { assertEquals(emptyList<Find>(), Finds.search("zzqx")); assertEquals(emptyList<Find>(), Finds.search(" ")) }
    @Test fun namesAreUnique() { assertEquals(Finds.ALL.size, Finds.ALL.map { it.title }.toSet().size) }
}
