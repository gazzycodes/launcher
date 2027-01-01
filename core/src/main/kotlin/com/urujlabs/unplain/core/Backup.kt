package com.urujlabs.unplain.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Base64

/** The backup file: everything the launcher remembers, and with it the picture behind home, when someone chose one of their own. Older files have no picture, and older builds read these too. */
object Backup {
    private const val PHOTO = "photo"
    class Read(val state: HomeState, val photo: ByteArray?)
    fun write(s: HomeState, photo: ByteArray?): String { val t = HomeState.write(s); return if (photo == null) t else "{\"$PHOTO\":\"" + Base64.getEncoder().encodeToString(photo) + "\"," + t.substring(1) }
    /** What is in [text], or null when it isn't a backup of this launcher. Any other file of this kind would read as an empty home, so it has to hold at least one thing that only ours has. */
    fun read(text: String): Read? { val o = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null; if (OURS.none { it in o }) return null
        return HomeState.read(text)?.let { s -> Read(s, (o[PHOTO] as? JsonPrimitive)?.takeIf { it.isString }?.let { runCatching { Base64.getDecoder().decode(it.content) }.getOrNull() }) } }
    private val OURS = listOf("look", "home", "setupDone", "prefs")
}
