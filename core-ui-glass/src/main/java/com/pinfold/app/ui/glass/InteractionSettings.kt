package com.pinfold.app.ui.glass

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** A short beat between a glass tap and its action, so the press is seen first. */
object InteractionSettings {
    enum class Preset(val label: String, val micros: Int) {
        INSTANT("Instant", 0),
        SNAPPY("Snappy", 120_000),
        CINEMATIC("Cinematic", 260_000),
    }

    private const val PREFS = "interaction"
    private const val KEY_ENABLED = "actionDelayEnabled"
    private const val KEY_PRESET = "actionDelayPreset"

    var enabled by mutableStateOf(true)
        private set

    var preset by mutableStateOf(Preset.SNAPPY)
        private set

    val delayMillis: Long get() = if (enabled) preset.micros / 1_000L else 0L

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean(KEY_ENABLED, true)
        preset = runCatching { Preset.valueOf(p.getString(KEY_PRESET, Preset.SNAPPY.name)!!) }
            .getOrDefault(Preset.SNAPPY)
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun setPreset(context: Context, value: Preset) {
        preset = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PRESET, value.name).apply()
    }
}

/**
 * The touch-and-hold behaviour shared by the live preview and every glass control. It is supplied
 * from the persisted app settings at the root so changing the hold switch, delay or effect updates
 * all controls and the preview immediately, not only after a restart.
 */
data class TouchHoldStyle(
    val enabled: Boolean = true,
    val delayMs: Int = 350,
    val effect: String = "MAGNIFY",
) {
    companion object {
        val EffectOptions = listOf("MAGNIFY", "GLOW")
    }
}

val LocalTouchHold = staticCompositionLocalOf { TouchHoldStyle() }
