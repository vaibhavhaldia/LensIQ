package com.lensiq.app.feature.scene

import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.OutputTransform

data class BoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class DetectedObject(
    val label: String,
    val confidence: Float,
    val boundingBox: BoundingBox
)

@androidx.annotation.OptIn(
    markerClass = [TransformExperimental::class]
)
data class DetectionFrame(
    val objects: List<DetectedObject>,
    val imageWidth: Int,
    val imageHeight: Int,
    val timestampMs: Long,
    val latencyMs: Long,
    val sourceTransform: OutputTransform? = null
)

sealed interface DetectionState {

    data object Waiting : DetectionState

    data class Ready(
        val frame: DetectionFrame
    ) : DetectionState

    data class Error(
        val message: String
    ) : DetectionState

    data object Closed : DetectionState
}