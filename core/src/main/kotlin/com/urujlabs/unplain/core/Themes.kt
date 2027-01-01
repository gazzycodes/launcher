package com.urujlabs.unplain.core

/** A finished set: home, how each piece around it looks, and the ring that belongs to it. */
class Theme(val name: String, val look: Look, val piece: Piece, val ring: Int, val tint: Int = 0) {
    /** Puts it on [s]. Whether the ring, the panel or the shade are switched on stays as it was. */
    fun wear(s: HomeState): HomeState = s.dress(look).copy(pieces = if (piece.isPlain) emptyMap() else Piece.ALL.associateWith { piece }, prefs = s.prefs.copy(ringKind = ring, ringTint = tint, ringColor = null, lightKind = 0, lightTint = tint, lightColor = null))
    companion object {
        private fun t(name: String, d: Int, e: Int, s: Int, palette: Int, layout: Int, font: Int, wall: Int, icon: Int, clock: Int, piece: Piece, ring: Int, tint: Int = 0) = Theme(name, Look(d, e, s, 100 + layout * 7 + palette, mapOf("palette" to palette, "layout" to layout, "font" to font, "wall" to wall, "icon" to icon, "clock" to clock)), piece, ring, tint)
        private val glass = Piece(clear = 40, blur = 70, line = 1); private val paper = Piece(line = 0, shape = 18); private val bubble = Piece(shape = 0, line = 0); private val sharp = Piece(shape = 120, line = 2); private val clear = Piece(clear = 65, blur = 100, line = 0)
        val ALL = listOf(
            t("Neon noir", 112, 96, 60, 17, 9, 9, 10, 6, 4, glass, 6), t("Carbon", 98, 60, 84, 16, 7, 8, 6, 1, 6, Piece(back = 0x0c0d0f, line = 1), 3), t("Rice paper", 14, 30, 20, 1, 1, 1, 2, 0, 0, paper, 1),
            t("Deep sea", 62, 70, 6, 10, 6, 2, 3, 6, 0, bubble, 2), t("Drafting table", 100, 34, 118, 12, 4, 8, 6, 1, 4, Piece(line = 2, shape = 110), 5), t("Candy shop", 44, 118, 2, 14, 6, 3, 9, 5, 1, bubble, 4, 3),
            t("Acid rave", 60, 124, 100, 8, 2, 5, 8, 3, 1, sharp, 3), t("Forest walk", 40, 36, 12, 2, 5, 13, 2, 2, 3, glass, 1), t("Oxblood", 20, 44, 60, 19, 0, 1, 1, 0, 2, clear, 1),
            t("Arctic", 70, 58, 80, 20, 8, 4, 7, 4, 1, glass, 2), t("Monolith", 118, 10, 90, 0, 10, 11, 0, 0, 5, Piece(back = 0x000000, line = 0), 4, 2), t("Gold leaf", 36, 40, 70, 21, 1, 1, 3, 1, 3, Piece(line = 1, shape = 64), 2),
            t("Poppy print", 30, 110, 118, 18, 3, 12, 5, 3, 6, sharp, 5), t("Mint soda", 64, 84, 10, 15, 7, 2, 9, 2, 1, bubble, 6), t("Terracotta", 34, 72, 44, 3, 4, 6, 1, 0, 0, paper, 1), t("Quiet slate", 8, 12, 60, 23, 0, 0, 0, 0, 0, clear, 1, 2), t("Cobalt arcade", 84, 112, 96, 4, 8, 8, 5, 5, 5, sharp, 3, 3))
    }
}
