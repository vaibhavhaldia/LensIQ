package com.lensiq.app.feature.haptics

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log

class HapticFeedbackController(context: Context) {

    private val appContext = context.applicationContext

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            appContext
                .getSystemService(VibratorManager::class.java)
                ?.defaultVibrator

        } else {

            appContext.getSystemService(Vibrator::class.java)
        }

    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 26 &&
                vibrator?.hasVibrator() == true

    val hasAmplitudeControl: Boolean
        get() = Build.VERSION.SDK_INT >= 26 &&
                vibrator?.hasAmplitudeControl() == true

    private var submitted = false

    init {
        Log.i(
            TAG,
            "CAPABILITIES sdk=${Build.VERSION.SDK_INT}, " +
                    "supported=$isSupported, " +
                    "amplitudeControl=$hasAmplitudeControl"
        )
    }

    @Suppress("DEPRECATION")
    fun play(event: HapticEvent): Boolean {

        val device = vibrator ?: return false

        if (Build.VERSION.SDK_INT < 26 ||
            !device.hasVibrator()
        ) return false

        val systemEnabled = Settings.System.getInt(
            appContext.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1
        ) != 0

        if (!systemEnabled) return false

        val amplitudeSupported = device.hasAmplitudeControl()

        fun amplitude(requested: Int): Int =
            if (amplitudeSupported) {
                requested.coerceIn(1, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }

        fun waveform(
            timings: LongArray,
            amplitudes: IntArray
        ): VibrationEffect =
            if (amplitudeSupported) {

                VibrationEffect.createWaveform(
                    timings,
                    amplitudes,
                    -1
                )

            } else {

                VibrationEffect.createWaveform(timings, -1)
            }

        val effect = when (event.type) {

            HapticType.PERSON_DETECTED ->
                VibrationEffect.createOneShot(
                    40L,
                    amplitude(60)
                )

            HapticType.TEXT_DETECTED ->
                waveform(
                    longArrayOf(0, 30, 60, 30),
                    intArrayOf(0, 80, 0, 80)
                )

            HapticType.OBJECT_DETECTED -> {

                val confidence = event.confidence
                    .takeIf { it.isFinite() }
                    ?.coerceIn(0f, 1f)
                    ?: 0f

                val strength = (confidence * 100)
                    .toInt()
                    .coerceIn(30, 100)

                VibrationEffect.createOneShot(
                    25L,
                    amplitude(strength)
                )
            }

            HapticType.LOW_CONFIDENCE ->
                waveform(
                    longArrayOf(0, 100, 200, 100),
                    intArrayOf(0, 30, 0, 30)
                )

            HapticType.PHOTO_CAPTURED ->
                VibrationEffect.createOneShot(
                    80L,
                    amplitude(150)
                )
        }

        return try {

            if (Build.VERSION.SDK_INT >= 33) {

                val attributes =
                    VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_TOUCH)
                        .build()

                device.vibrate(effect, attributes)

            } else {

                val attributes =
                    AudioAttributes.Builder()
                        .setUsage(
                            AudioAttributes
                                .USAGE_ASSISTANCE_SONIFICATION
                        )
                        .setContentType(
                            AudioAttributes
                                .CONTENT_TYPE_SONIFICATION
                        )
                        .build()

                device.vibrate(effect, attributes)
            }

            submitted = true

            Log.i(TAG, "SUBMITTED type=${event.type}")

            true

        } catch (e: SecurityException) {

            Log.e(TAG, "VIBRATION_PERMISSION_FAILED", e)

            false
        }
    }

    fun cancel() {

        if (!submitted) return

        vibrator?.cancel()

        submitted = false

        Log.d(TAG, "CANCELLED")
    }

    companion object {

        private const val TAG = "LensIQHaptics"
    }
}