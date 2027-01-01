package com.urujlabs.unplain.core

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ProTest {
    @After fun back() { Pro.sold = false; Pro.bought = false }
    @Test fun nothingIsShutWhereNothingIsSold() { Pro.sold = false; assertTrue(Pro.has()); Pro.Part.entries.forEach { assertFalse(Pro.shut(it)) } }
    @Test fun editorsAreShutUntilItIsBought() { Pro.sold = true; for (p in listOf("ring", "lights", "wear card", "wear edge", "wear shade", "wear pages")) assertTrue(p, Pro.shut(Pro.of(p))); for (p in listOf("", "over", "edge", "gestures", "give", "gallery", "privacy", "explore", "icons")) assertFalse(p, Pro.shut(Pro.of(p))); assertTrue(Pro.shut(Pro.Part.SCENES)); Pro.bought = true; assertFalse(Pro.shut(Pro.of("ring"))); assertFalse(Pro.shut(Pro.Part.SCENES)) }
    @Test fun aFewSetsAreFree() { assertEquals(Pro.FREE_SETS, Theme.ALL.count(Pro::free)); assertTrue(Pro.free(Theme.ALL[0])); assertFalse(Pro.free(Theme.ALL.last())) }
    @Test fun scenesThatAreThereStayYours() { assertTrue(Pro.newScene("", 0)); assertTrue(Pro.newScene("new", 3)); assertFalse(Pro.newScene("", 1)); assertFalse(Pro.newScene("scene:9", 1)) }
    /** Sharing is how it spreads, so nobody has to buy anything to load what someone else made. */
    @Test fun someoneElsesSetupLoadsWhole() { Pro.sold = true; val theirs = Setup(ReadyLooks.ALL[8], Prefs(ringKind = 4, ringColor = 0xff8800, lightKind = 3), mapOf(Piece.EDGE to Piece(back = 0x000000)), listOf(Scene("9", "Night", ReadyLooks.ALL[4], from = 1320, to = 360)))
        val s = Setup.wear(HomeState(), Setup.find(Setup.encode(theirs))!!); assertEquals(theirs.look, s.look); assertEquals(4, s.prefs.ringKind); assertEquals(0xff8800, s.prefs.ringColor); assertEquals(3, s.prefs.lightKind); assertEquals(theirs.pieces, s.pieces); assertEquals(1, s.scenes.size) }
}
