package com.example.prod.Controllers


import android.media.PlaybackParams
import android.os.Build

object AudioEffectUtils {

    // Define constants here so they are easy to tweak in one place
    private const val PITCH_ROBOT = 0.7f
    private const val SPEED_ROBOT = 0.9f

    private const val PITCH_HIGH = 1.5f
    private const val SPEED_HIGH = 1.2f

    /**
     * Applies the standardized pitch and speed to PlaybackParams based on the effect name.
     */
    fun applyEffect(params: PlaybackParams, effectName: String?): PlaybackParams {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            when (effectName?.lowercase()) {
                "robot" -> {
                    params.pitch = PITCH_ROBOT
                    params.speed = SPEED_ROBOT
                }
                "high" -> {
                    params.pitch = PITCH_HIGH
                    params.speed = SPEED_HIGH
                }
                else -> {
                    params.pitch = 1.0f
                    params.speed = 1.0f
                }
            }
        }
        return params
    }
}