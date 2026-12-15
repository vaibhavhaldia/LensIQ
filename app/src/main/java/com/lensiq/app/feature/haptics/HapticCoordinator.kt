package com.lensiq.app.feature.haptics

import java.util.Locale

internal data class HapticDetection(
    val label: String,
    val confidence: Float
)

data class OcrHapticSample(
    val sampledAtMs: Long,
    val hasText: Boolean
)

internal class HapticCoordinator(
    sessionStartedAtMs: Long,
    ocrTtlMs: Long,
    objectTtlMs: Long = 500L,
    cooldownMs: Long = 2_000L
) {

    private val objectGate = HapticEventGate(
        requiredSamples = 3,
        ttlMs = objectTtlMs,
        sessionStartedAtMs = sessionStartedAtMs
    )

    private val textGate = HapticEventGate(
        requiredSamples = 2,
        ttlMs = ocrTtlMs,
        sessionStartedAtMs = sessionStartedAtMs
    )

    private val automaticCooldownMs = cooldownMs

    private var lastAdmittedMs: Long? = null

    fun observeObjects(
        detections: List<HapticDetection>,
        timestampMs: Long,
        nowMs: Long
    ) {

        val valid = detections.filter {
            it.confidence.isFinite() &&
                    it.confidence in 0f..1f &&
                    it.label.isNotBlank()
        }

        val candidates =
            mutableMapOf<String, HapticEvent>()

        for (detection in valid) {

            val label = detection.label
                .trim()
                .lowercase(Locale.ROOT)

            val confidence = detection.confidence

            val event = when {

                label == "person" &&
                        confidence >= 0.50f ->
                    HapticEvent(
                        HapticType.PERSON_DETECTED,
                        confidence
                    )

                label != "person" &&
                        confidence >= 0.80f ->
                    HapticEvent(
                        HapticType.OBJECT_DETECTED,
                        confidence
                    )

                else -> null
            }

            if (event != null) {

                val key = if (
                    event.type == HapticType.PERSON_DETECTED
                ) {
                    "person"
                } else {
                    "object:$label"
                }

                val previous = candidates[key]

                if (
                    previous == null ||
                    confidence > previous.confidence
                ) {
                    candidates[key] = event
                }
            }
        }

        val topConfidence =
            valid.maxOfOrNull { it.confidence }

        if (
            topConfidence != null &&
            topConfidence < 0.50f
        ) {
            candidates["uncertain"] = HapticEvent(
                HapticType.LOW_CONFIDENCE,
                topConfidence
            )
        }

        objectGate.observe(
            timestampMs = timestampMs,
            nowMs = nowMs,
            candidates = candidates
        )
    }

    fun observeText(
        sample: OcrHapticSample,
        nowMs: Long
    ) {

        val candidates = if (sample.hasText) {

            mapOf(
                "text" to HapticEvent(
                    HapticType.TEXT_DETECTED
                )
            )

        } else {
            emptyMap()
        }

        textGate.observe(
            timestampMs = sample.sampledAtMs,
            nowMs = nowMs,
            candidates = candidates
        )
    }

    fun invalidateObjects() =
        objectGate.invalidate()

    fun invalidateText() =
        textGate.invalidate()

    fun nextEvent(nowMs: Long): HapticEvent? {

        val objects = objectGate.ready(nowMs)
        val text = textGate.ready(nowMs)

        val previous = lastAdmittedMs

        if (
            previous != null &&
            nowMs - previous < automaticCooldownMs
        ) {
            return null
        }

        val selected = (objects.values + text.values)
            .maxWithOrNull(
                compareBy<HapticEvent> {
                    it.type.priority
                }.thenBy {
                    it.confidence
                }
            ) ?: return null

        // Consume simultaneous stable candidates as one event.
        // Do not replay lower-priority observations later.
        objectGate.acknowledge(objects.keys)
        textGate.acknowledge(text.keys)

        lastAdmittedMs = nowMs

        return selected
    }

    fun onPhotoCaptured(nowMs: Long): HapticEvent {

        // Explicit capture bypasses the automatic cooldown.
        // Subsequent automatic feedback must still wait.
        lastAdmittedMs = nowMs

        return HapticEvent(HapticType.PHOTO_CAPTURED)
    }
}