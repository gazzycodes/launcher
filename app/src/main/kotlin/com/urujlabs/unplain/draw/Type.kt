package com.urujlabs.unplain.draw

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/** The bundled fonts. [load] opens one file with variable-font settings, so tests can use the same drawing code off the phone. */
class Type(private val load: (file: String, settings: String?) -> Typeface?) {
    private val files = mapOf(
        "Hanken Grotesk" to "HankenGrotesk", "Instrument Serif" to "InstrumentSerif-Regular", "Instrument Sans" to "InstrumentSans", "Nunito" to "Nunito", "Fredoka" to "Fredoka", "Unbounded" to "Unbounded",
        "Anton" to "Anton-Regular", "Archivo" to "Archivo", "Syne" to "Syne", "Space Grotesk" to "SpaceGrotesk", "Oxanium" to "Oxanium", "JetBrains Mono" to "JetBrainsMono", "Doto" to "Doto",
        "Space Mono" to "SpaceMono-Regular", "Big Shoulders Display" to "BigShoulders", "Big Shoulders Text" to "BigShoulders", "Quicksand" to "Quicksand",
    )
    private val still = setOf("Instrument Serif", "Anton", "Space Mono")
    private val faces = HashMap<String, Typeface>()
    fun face(name: String, weight: Int): Typeface = faces.getOrPut("$name$weight") {
        val file = if (name == "Chakra Petch") (if (weight >= 600) "ChakraPetch-SemiBold" else "ChakraPetch-Medium") else files.getValue(name)
        val set = when { name in still || name == "Chakra Petch" -> null; name.startsWith("Big Shoulders") -> "'opsz' ${if (name.endsWith("Text")) 14 else 72}, 'wght' $weight"; else -> "'wght' $weight" }
        load("fonts/$file.ttf", set) ?: Typeface.DEFAULT
    }

    /** The real edges of a word at size 1, so big numerals can touch their box exactly. */
    class Edges(val l: Float, val r: Float, val up: Float, val advance: Float) { val w get() = r - l }
    private val edges = HashMap<String, Edges>(); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val path = Path(); private val box = RectF()
    fun edges(text: String, name: String, weight: Int): Edges = edges.getOrPut("$text|$name$weight") {
        p.typeface = face(name, weight); p.textSize = 100f; path.reset(); p.getTextPath(text, 0, text.length, 0f, 0f, path); path.computeBounds(box, true)
        Edges(box.left / 100, box.right / 100, (-box.top / 100).coerceAtLeast(.01f), p.measureText(text) / 100)
    }
    /** The widest pair of the same digits, so the clock keeps its size from minute to minute. */
    fun widest(name: String, weight: Int) = (0..9).map { edges("$it$it", name, weight) }.maxByOrNull { it.w }!!
}
