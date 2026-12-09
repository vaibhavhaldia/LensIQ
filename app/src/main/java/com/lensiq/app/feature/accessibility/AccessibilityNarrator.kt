package com.lensiq.app.feature.accessibility

import android.os.SystemClock
import com.lensiq.app.feature.scene.DetectedObject

class AccessibilityNarrator(
    private val tts: TtsController
) {

    private companion object {
        const val MIN_SPEECH_INTERVAL_MS = 3000L
        const val MAX_OBJECTS = 3
    }

    private var lastSpokenLabels = emptyList<String>()
    private var lastSpokenDescription: String? = null
    private var lastSpokenTime: Long? = null

    fun maybeNarrate(
        sceneDescription: String?,
        detections: List<DetectedObject>?,
        accessibilityMode: Boolean,
        repeatSceneDescription: Boolean = false,
        geminiContext: GeminiSpeechContext? = null
    ): Boolean {

        if (!accessibilityMode) return false

        val labels = detections
            ?.sortedByDescending { it.confidence }
            ?.take(MAX_OBJECTS)
            ?.map { it.label.trim() }
            ?.sorted()

        val description = sceneDescription
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        // A valid empty detection result resets object history.
        if (labels != null && labels.isEmpty()) {
            lastSpokenLabels = emptyList()
        }

        val objectsChanged =
            !labels.isNullOrEmpty() &&
                    labels != lastSpokenLabels

        val sceneChanged =
            description != null &&
                    (
                            repeatSceneDescription || description != lastSpokenDescription
                            )

        if (!objectsChanged && !sceneChanged) {
            return false
        }

        val engineState = tts.state.value

        if (
            engineState !is TtsState.Ready ||
            engineState.requiresNetwork != false ||
            tts.speechState.value.isBusy
        ) {
            return false
        }

        val now = SystemClock.elapsedRealtime()

        val previousTime = lastSpokenTime

        if (
            previousTime != null &&
            now - previousTime < MIN_SPEECH_INTERVAL_MS
        ) {
            return false
        }

        val spokenText = buildString {

            if (objectsChanged && labels != null) {
                append("I can see: ")
                append(labels.joinToString(", "))
                append(". ")
            }

            if (sceneChanged && description != null) {
                append(description)
            }
        }.trim()

        val accepted = submitSpeech(
            text = spokenText,
            geminiContext = geminiContext
        )

        if (accepted) {

            if (objectsChanged && labels != null) {
                lastSpokenLabels = labels
            }

            if (sceneChanged) {
                lastSpokenDescription = description
            }
        }

        return accepted
    }

    fun cooldownElapsed(): Boolean {

        val previous = lastSpokenTime
            ?: return true

        return SystemClock.elapsedRealtime() -
                previous >= MIN_SPEECH_INTERVAL_MS
    }

    fun readText(spokenText: String): Boolean {

        return submitSpeech(
            text = spokenText,
            enforceCooldown = false
        )
    }

    private fun submitSpeech(
        text: String,
        geminiContext: GeminiSpeechContext? = null,
        enforceCooldown: Boolean = true
    ): Boolean {

        val engineState = tts.state.value

        if (
            engineState !is TtsState.Ready ||
            engineState.requiresNetwork != false ||
            tts.speechState.value.isBusy
        ) {
            return false
        }

        if (enforceCooldown && !cooldownElapsed()) {
            return false
        }

        if (!tts.setPitch(1.0f)) return false

        if (!tts.setSpeechRate(0.9f)) return false

        val accepted = tts.speak(
            text = text,
            replaceCurrent = false,
            geminiContext = geminiContext
        )

        if (accepted) {
            lastSpokenTime =
                SystemClock.elapsedRealtime()
        }

        return accepted
    }
}