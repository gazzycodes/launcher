package com.urujlabs.unplain.data

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.urujlabs.unplain.power.Shell
import com.urujlabs.unplain.ui.Glyphs
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The switches in the launcher's own shade. Android lets a normal app flip only a few of them. With Shizuku all of them work;
 * without it, the others open Android's own page for the same thing.
 */
class Quick(private val ctx: Context, private val shell: () -> Shell?) {
    /** [on] is null for something that is pressed rather than switched. [direct] says whether a press does it here or opens Android's page. */
    class Tile(val id: String, val label: String, val glyph: String, val on: Boolean?, val direct: Boolean)
    private val torch = MutableStateFlow(false); private val cams = ctx.getSystemService(CameraManager::class.java)!!; private val sound = ctx.getSystemService(AudioManager::class.java)!!
    @Suppress("DEPRECATION") private val hums by lazy { (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator)?.hasVibrator() == true }
    private val lamp by lazy { runCatching { cams.cameraIdList.firstOrNull { cams.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull() }
    private val back = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { if (id == lamp) torch.value = on } }
    fun watch(on: Boolean) { runCatching { if (on) cams.registerTorchCallback(back, null) else cams.unregisterTorchCallback(back) } }
    /** Turns the torch on or off from anywhere. */
    fun flip() { val id = lamp ?: return; watch(true); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { cams.setTorchMode(id, !torch.value) }; watch(false) }, 120) }
    private fun global(k: String) = Settings.Global.getInt(ctx.contentResolver, k, 0); private fun system(k: String, d: Int = 0) = Settings.System.getInt(ctx.contentResolver, k, d)
    fun tiles(): List<Tile> { val s = shell() != null; val dark = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return listOfNotNull(Tile("wifi", "Wi-Fi", Glyphs.WIFI, global("wifi_on") > 0, s), Tile("data", "Mobile data", Glyphs.SIGNAL, global("mobile_data") > 0, s), Tile("bluetooth", "Bluetooth", Glyphs.BLUE, global("bluetooth_on") > 0, s), if (lamp != null) Tile("torch", "Torch", Glyphs.TORCH, torch.value, true) else null,
            Tile("sound", when (sound.ringerMode) { AudioManager.RINGER_MODE_SILENT -> "Silent"; AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"; else -> "Ring" }, Glyphs.BELL, sound.ringerMode == AudioManager.RINGER_MODE_NORMAL, hums), Tile("turn", "Auto-rotate", Glyphs.TURN, system("accelerometer_rotation") > 0, s), Tile("dark", "Dark mode", Glyphs.MOON, dark, s), Tile("plane", "Flight mode", Glyphs.PLANE, global("airplane_mode_on") > 0, s)) }
    /** Does it, or gives the page to open instead. Call off the main thread. */
    fun press(t: Tile): Intent? { val go = t.on != true; val sh = shell(); val w = if (go) "enable" else "disable"
        when (t.id) { "torch" -> { lamp?.let { runCatching { cams.setTorchMode(it, go) } }; return null }; "sound" -> { if (!hums) return page("sound"); val to = if (sound.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
            // Android guards the way out of silent, so that one may need its own page
            return if (runCatching { sound.ringerMode = to }.isSuccess) null else page("sound") } }
        val line = when (t.id) { "wifi" -> "svc wifi $w"; "data" -> "svc data $w"; "bluetooth" -> "svc bluetooth $w"; "turn" -> "settings put system accelerometer_rotation ${if (go) 1 else 0}"; "dark" -> "cmd uimode night ${if (go) "yes" else "no"}"; else -> "cmd connectivity airplane-mode $w" }
        if (sh != null && sh.run(line).ok) return null
        return page(t.id) }
    fun page(id: String): Intent = Intent(when (id) { "wifi" -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS; "data" -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_DATA_ROAMING_SETTINGS; "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS; "sound" -> Settings.ACTION_SOUND_SETTINGS; "plane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS; "torch" -> Settings.ACTION_SETTINGS; else -> Settings.ACTION_DISPLAY_SETTINGS })
    val volume get() = runCatching { sound.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }.getOrDefault(0)
    fun volume(v: Int) { runCatching { sound.setStreamVolume(AudioManager.STREAM_MUSIC, (v * sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + 50) / 100, 0) } }
    /** Screen brightness can be set with Shizuku, or once the person lets the app change system settings. */
    val canLight get() = shell() != null || Settings.System.canWrite(ctx)
    val light get() = system("screen_brightness", 128) * 100 / 255
    fun light(v: Int) { val b = (v * 255 / 100).coerceIn(2, 255); if (Settings.System.canWrite(ctx)) runCatching { Settings.System.putInt(ctx.contentResolver, "screen_brightness_mode", 0); Settings.System.putInt(ctx.contentResolver, "screen_brightness", b) } else shell()?.run("settings put system screen_brightness_mode 0; settings put system screen_brightness $b") }
}
