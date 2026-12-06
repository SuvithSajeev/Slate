/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import java.util.concurrent.atomic.AtomicBoolean

enum class SlateHapticType {
    TICK,
    CLICK,
    CONFIRM,
    HEAVY
}

/**
 * Physical Tactile Feedback Engine for Samsung One UI & Android 8–16+.
 * Drives hardware Vibrator / VibratorManager directly (not silenced when system keyboard/touch
 * sound-vibration is toggled off), gated strictly by Slate's in-app Haptic Feedback setting.
 */
object SlateHaptics {

    private val enabledState = AtomicBoolean(true)

    @Volatile
    var lastTriggeredType: SlateHapticType? = null
        private set

    fun setEnabled(enabled: Boolean) {
        enabledState.set(enabled)
    }

    fun isEnabled(): Boolean = enabledState.get()

    fun tick(view: View? = null, context: Context? = view?.context) {
        trigger(SlateHapticType.TICK, view, context)
    }

    fun click(view: View? = null, context: Context? = view?.context) {
        trigger(SlateHapticType.CLICK, view, context)
    }

    fun confirm(view: View? = null, context: Context? = view?.context) {
        trigger(SlateHapticType.CONFIRM, view, context)
    }

    fun heavy(view: View? = null, context: Context? = view?.context) {
        trigger(SlateHapticType.HEAVY, view, context)
    }

    fun trigger(type: SlateHapticType, view: View? = null, context: Context? = view?.context) {
        if (!enabledState.get()) return
        lastTriggeredType = type

        val ctx = context ?: view?.context ?: return
        vibrateHardware(ctx, type)
    }

    private fun vibrateHardware(context: Context, type: SlateHapticType) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return

            val effect = buildEffectForDevice(vibrator, type)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                vibrator.vibrate(effect)
            }
        }
    }

    private fun buildEffectForDevice(vibrator: Vibrator, type: SlateHapticType): VibrationEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val predefined = when (type) {
                SlateHapticType.TICK -> VibrationEffect.EFFECT_TICK
                SlateHapticType.CLICK -> VibrationEffect.EFFECT_CLICK
                SlateHapticType.CONFIRM -> VibrationEffect.EFFECT_DOUBLE_CLICK
                SlateHapticType.HEAVY -> VibrationEffect.EFFECT_HEAVY_CLICK
            }
            val supported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                vibrator.areAllEffectsSupported(predefined) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
            } else {
                true
            }
            if (supported) {
                return VibrationEffect.createPredefined(predefined)
            }
        }

        // Crisp amplitude-controlled waveform fallback (works reliably on every One UI / OEM motor)
        return when (type) {
            SlateHapticType.TICK -> VibrationEffect.createOneShot(12L, 85)
            SlateHapticType.CLICK -> VibrationEffect.createOneShot(18L, 145)
            SlateHapticType.CONFIRM -> VibrationEffect.createWaveform(
                longArrayOf(0L, 14L, 36L, 20L),
                intArrayOf(0, 140, 0, 200),
                -1
            )
            SlateHapticType.HEAVY -> VibrationEffect.createOneShot(38L, 235)
        }
    }
}
