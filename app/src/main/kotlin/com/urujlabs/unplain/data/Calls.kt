package com.urujlabs.unplain.data

import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Whether the phone is ringing or in a call, from the sound mode that phone, WhatsApp, Meet and most other calls put Android in.
 * It needs no permission, and says nothing about who is calling or which app it is. An app that calls without that mode isn't noticed.
 */
class Calls(c: Context, private val changed: (Int) -> Unit) {
    private val sound = c.getSystemService(AudioManager::class.java)!!; private val hand = Handler(Looper.getMainLooper()); private var on = false; private var modes: Any? = null
    var now = NONE; private set
    /** When the call began, on the clock that runs since the phone started. */
    var since = 0L; private set
    private fun look() { val n = of(runCatching { sound.mode }.getOrDefault(AudioManager.MODE_NORMAL)); if (n != now) { if (n == CALL) since = SystemClock.elapsedRealtime(); now = n; changed(n) } }
    private val again = object : Runnable { override fun run() { look(); if (on && now != NONE) hand.postDelayed(this, 4000) } }
    // before Android 12 nothing tells when the mode changes, but a call always starts or stops some sound
    private val plays = object : AudioManager.AudioPlaybackCallback() { override fun onPlaybackConfigChanged(l: MutableList<AudioPlaybackConfiguration>?) { hand.removeCallbacks(again); hand.postDelayed(again, 250) } }
    private val records = object : AudioManager.AudioRecordingCallback() { override fun onRecordingConfigChanged(l: MutableList<android.media.AudioRecordingConfiguration>?) { hand.removeCallbacks(again); hand.postDelayed(again, 250) } }
    fun watch(want: Boolean) { if (want == on) return; on = want
        if (want) { if (Build.VERSION.SDK_INT >= 31) { val l = AudioManager.OnModeChangedListener { hand.post { look() } }; modes = l; sound.addOnModeChangedListener({ hand.post(it) }, l) } else { sound.registerAudioPlaybackCallback(plays, hand); sound.registerAudioRecordingCallback(records, hand) }; look() }
        else { hand.removeCallbacks(again); if (Build.VERSION.SDK_INT >= 31) (modes as? AudioManager.OnModeChangedListener)?.let { sound.removeOnModeChangedListener(it) } else { sound.unregisterAudioPlaybackCallback(plays); sound.unregisterAudioRecordingCallback(records) }; now = NONE } }
    companion object { const val NONE = 0; const val RINGS = 1; const val CALL = 2
        fun of(mode: Int) = when (mode) { AudioManager.MODE_RINGTONE -> RINGS; AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> CALL; else -> NONE } }
}
