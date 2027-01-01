package com.urujlabs.unplain.core

import java.text.Normalizer

/** What someone typed in the bar, once understood. [app] is still words: the launcher finds the app they mean. */
sealed class Command {
    data class Freeze(val app: String, val on: Boolean) : Command()
    data class ClearCache(val app: String) : Command()
    data class Info(val app: String) : Command()
    data class Uninstall(val app: String) : Command()
    data class Hide(val app: String, val on: Boolean) : Command()
    data class Dial(val key: Char, val by: Int) : Command()
    data class SceneNamed(val name: String) : Command()
    data class Timer(val seconds: Int) : Command()
    data class Settings(val page: String) : Command()
    data class Answer(val text: String) : Command()
    data class LoadCode(val look: Look) : Command()
    object Shuffle : Command(); object Undo : Command(); object Grew : Command(); object Unused : Command(); object MostUsed : Command()
    object Torch : Command(); object Lock : Command(); object Share : Command()
}

object Commands {
    /** Shown as buttons above the results, so nobody has to guess what can be typed. */
    val EXAMPLES = listOf("what grew", "unused", "most used", "shuffle", "more geek", "timer 5")
    private val DIALS = mapOf("geek" to ('d' to 40), "minimal" to ('d' to -40), "loud" to ('e' to 40), "calm" to ('e' to -40), "sharp" to ('s' to 40), "soft" to ('s' to -40))
    val SETTINGS = mapOf("wifi" to "wifi", "wi-fi" to "wifi", "bluetooth" to "bluetooth", "display" to "display", "sound" to "sound", "battery" to "battery", "location" to "location", "storage" to "storage", "developer" to "developer", "accessibility" to "accessibility", "apps" to "apps", "nfc" to "nfc", "data" to "data", "language" to "language", "date" to "date", "security" to "security")

    fun parse(raw: String): Command? {
        val t = raw.trim().replace(Regex("\\s+"), " "); val q = t.lowercase(); if (q.isEmpty()) return null
        fun after(vararg v: String) = v.firstNotNullOfOrNull { if (q.startsWith("$it ") && q.length > it.length + 1) q.substring(it.length + 1).trim() else null }
        after("clear cache of", "clear cache for", "clear cache")?.let { return Command.ClearCache(it) }
        after("unfreeze", "thaw")?.let { return Command.Freeze(it, false) }; after("freeze")?.let { return Command.Freeze(it, true) }
        after("uninstall")?.let { return Command.Uninstall(it) }; after("info", "app info")?.let { return Command.Info(it) }
        after("unhide", "show")?.let { return Command.Hide(it, false) }; after("hide")?.let { return Command.Hide(it, true) }
        if (q == "scene" || q == "scenes") return Command.SceneNamed(""); after("scene")?.let { return Command.SceneNamed(it) }
        after("more")?.let { DIALS[it] }?.let { return Command.Dial(it.first, it.second) }; after("less")?.let { DIALS[it] }?.let { return Command.Dial(it.first, -it.second) }
        after("timer")?.let { seconds(it) }?.let { return Command.Timer(it) }
        (after("settings") ?: q.removeSuffix(" settings").takeIf { it != q })?.let { SETTINGS[it] }?.let { return Command.Settings(it) }
        when (q) {
            "shuffle", "surprise me" -> return Command.Shuffle; "undo" -> return Command.Undo
            "what grew", "what grew?", "grew" -> return Command.Grew; "unused", "unused apps" -> return Command.Unused; "most used" -> return Command.MostUsed
            "torch", "flashlight" -> return Command.Torch; "lock", "lock phone" -> return Command.Lock; "share", "share look" -> return Command.Share
        }
        if ('-' in t) ShareCode.decode(t)?.let { return Command.LoadCode(it) }
        return calc(q)?.let { Command.Answer(it) }
    }

    fun say(s: Int) = listOf(s / 3600 to "hour", s / 60 % 60 to "minute", s % 60 to "second").filter { it.first > 0 }.joinToString(" ") { "${it.first} ${it.second}" }

    /** "5", "5m", "90 s", "1h 30m", "1:30" */
    fun seconds(s: String): Int? {
        Regex("(\\d{1,3}):(\\d{2})").matchEntire(s)?.let { return (it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()).takeIf { v -> v in 1..86400 } }
        s.toIntOrNull()?.let { return (it * 60).takeIf { v -> it < 1441 && v > 0 } }
        val m = Regex("(\\d{1,4}) ?(h(?:ours?|r)?|m(?:in(?:ute)?s?)?|s(?:ec(?:ond)?s?)?)").findAll(s).toList(); if (m.isEmpty() || m.joinToString(" ") { it.value } != s.replace(Regex("(?<=[a-z])(?=\\d)"), " ")) return null
        return m.sumOf { it.groupValues[1].toInt() * when (it.groupValues[2][0]) { 'h' -> 3600; 'm' -> 60; else -> 1 } }.takeIf { it in 1..86400 }
    }

    /** Plain sums: + - * / % ( ) and x for times. Null when it isn't one. */
    fun calc(s: String): String? {
        if (s.none { it in "+-*/x×÷%" } || s.none { it.isDigit() } || s.any { it !in "0123456789.+-*/x×÷%() ," }) return null
        val t = s.replace(",", "").replace(" ", "").replace('x', '*').replace('×', '*').replace('÷', '/'); var i = 0
        fun num(): Double? { val a = i; while (i < t.length && (t[i].isDigit() || t[i] == '.')) i++; return t.substring(a, i).toDoubleOrNull() }
        lateinit var sum: () -> Double?
        var deep = 0
        fun atom(): Double? { if (++deep > 200) return null; val v = when { i >= t.length -> null; t[i] == '-' -> { i++; atom()?.let { -it } }; t[i] == '(' -> { i++; val v = sum(); if (v != null && i < t.length && t[i] == ')') { i++; v } else null }; else -> num() }; deep--; return if (v != null && i < t.length && t[i] == '%' && (i + 1 == t.length || t[i + 1] in "+-*/)")) { i++; v / 100 } else v }
        fun prod(): Double? { var v = atom() ?: return null; while (i < t.length && t[i] in "*/%") { val o = t[i++]; val w = atom() ?: return null; v = when (o) { '*' -> v * w; '/' -> v / w; else -> v % w } }; return v }
        sum = { var v = prod(); while (v != null && i < t.length && t[i] in "+-") { val o = t[i++]; val w = prod(); v = if (w == null) null else if (o == '+') v + w else v - w }; v }
        val v = sum() ?: return null; if (i != t.length || v.isNaN() || v.isInfinite() || t.toDoubleOrNull() != null) return null
        return if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else java.math.BigDecimal(v).round(java.math.MathContext(10)).stripTrailingZeros().toPlainString()
    }
}

object Search {
    fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
    /** How well [q] finds [name]: higher is better, 0 is no match. Finds starts, word starts, initials, then letters in order. */
    fun score(name: String, q: String): Int {
        val n = fold(name); val f = fold(q.trim()); if (f.isEmpty()) return 1
        if (n == f) return 1000; if (n.startsWith(f)) return 900 - n.length.coerceAtMost(99)
        val words = n.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.any { it.startsWith(f) }) return 700 - n.length.coerceAtMost(99)
        if (f.length > 1 && words.joinToString("") { it.take(1) }.startsWith(f)) return 600
        if (n.contains(f)) return 500 - n.length.coerceAtMost(99)
        if (f.length < 3) return 0
        var i = 0; var gaps = 0; var last = -1; for ((k, c) in n.withIndex()) if (i < f.length && c == f[i]) { if (last >= 0) gaps += k - last - 1; last = k; i++ }
        return if (i == f.length && n[0] == f[0] && gaps <= f.length) 300 - gaps * 10 else 0
    }
    fun <T> rank(all: List<T>, q: String, name: (T) -> String, use: (T) -> Double = { 0.0 }): List<T> =
        all.map { it to score(name(it), q) }.filter { it.second > 0 }.sortedWith(compareByDescending<Pair<T, Int>> { it.second / 100 }.thenByDescending { use(it.first) }.thenByDescending { it.second }.thenBy { fold(name(it.first)) }).map { it.first }
}
