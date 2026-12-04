package com.lensiq.app.feature.accessibility

import com.lensiq.app.feature.scene.DetectedObject

internal class StableDetectionGate {

    private companion object {
        const val MIN_OBSERVATIONS = 3
        const val MIN_STABLE_MS = 400L
        const val MAX_FRAME_GAP_MS = 500L
        const val MAX_OBJECTS = 3
    }

    private var candidateLabels: List<String>? = null
    private var candidateSinceMs = 0L
    private var observations = 0

    private var lastTimestampMs: Long? = null

    private var stableLabels: List<String>? = null
    private var selectedLabels = emptyList<String>()

    fun update(
        detections: List<DetectedObject>,
        timestampMs: Long
    ): List<DetectedObject>? {

        val previousTime = lastTimestampMs

        if (previousTime != null) {

            if (timestampMs <= previousTime) {
                return null
            }

            if (timestampMs - previousTime > MAX_FRAME_GAP_MS) {
                invalidate()
            }
        }

        lastTimestampMs = timestampMs

        val labels = detections
            .map { it.label.trim() }
            .sorted()

        if (labels != candidateLabels) {

            candidateLabels = labels
            candidateSinceMs = timestampMs
            observations = 1

        } else {
            observations = (observations + 1)
                .coerceAtMost(MIN_OBSERVATIONS)
        }

        val stableDuration =
            timestampMs - candidateSinceMs

        if (
            observations < MIN_OBSERVATIONS ||
            stableDuration < MIN_STABLE_MS
        ) {
            return null
        }

        if (labels != stableLabels) {

            stableLabels = labels

            selectedLabels = detections
                .sortedWith(
                    compareByDescending<DetectedObject> {
                        it.confidence
                    }.thenBy {
                        it.label
                    }
                )
                .take(MAX_OBJECTS)
                .map { it.label.trim() }
                .sorted()
        }

        return selectCurrentObjects(detections)
    }

    private fun selectCurrentObjects(
        detections: List<DetectedObject>
    ): List<DetectedObject> {

        val remaining = selectedLabels
            .groupingBy { it }
            .eachCount()
            .toMutableMap()

        return detections
            .sortedByDescending { it.confidence }
            .filter { detection ->

                val label = detection.label.trim()
                val count = remaining[label] ?: 0

                if (count > 0) {
                    remaining[label] = count - 1
                    true
                } else {
                    false
                }
            }
    }

    fun invalidate() {
        candidateLabels = null
        candidateSinceMs = 0L
        observations = 0
        lastTimestampMs = null
    }
}