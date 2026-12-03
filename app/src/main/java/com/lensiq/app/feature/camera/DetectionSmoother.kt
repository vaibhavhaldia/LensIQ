package com.lensiq.app.feature.camera

import com.lensiq.app.feature.scene.BoundingBox
import com.lensiq.app.feature.scene.DetectedObject

internal class DetectionSmoother(
    private val alpha: Float = 0.65f,
    private val iouThreshold: Float = 0.30f
) {
    init {
        require(alpha in 0f..1f)
        require(iouThreshold in 0f..1f)
    }

    fun smooth(
        previous: List<DetectedObject>,
        current: List<DetectedObject>
    ): List<DetectedObject> {

        val available = previous.toMutableList()

        return current.map { detection ->

            val match = available
                .filter { it.label == detection.label }
                .maxByOrNull {
                    iou(
                        it.boundingBox,
                        detection.boundingBox
                    )
                }

            if (
                match != null &&
                iou(
                    match.boundingBox,
                    detection.boundingBox
                ) >= iouThreshold
            ) {
                available.remove(match)

                detection.copy(
                    boundingBox = smoothBox(
                        match.boundingBox,
                        detection.boundingBox
                    )
                )
            } else {
                detection
            }
        }
    }

    private fun smoothBox(
        previous: BoundingBox,
        current: BoundingBox
    ): BoundingBox {
        return BoundingBox(
            left = blend(previous.left, current.left),
            top = blend(previous.top, current.top),
            right = blend(previous.right, current.right),
            bottom = blend(previous.bottom, current.bottom)
        )
    }

    private fun blend(
        previous: Float,
        current: Float
    ): Float {
        return alpha * current +
                (1f - alpha) * previous
    }

    private fun iou(
        a: BoundingBox,
        b: BoundingBox
    ): Float {

        val width = (
                minOf(a.right, b.right) -
                        maxOf(a.left, b.left)
                ).coerceAtLeast(0f)

        val height = (
                minOf(a.bottom, b.bottom) -
                        maxOf(a.top, b.top)
                ).coerceAtLeast(0f)

        val intersection = width * height

        val union = area(a) + area(b) - intersection

        return if (union > 0f) {
            intersection / union
        } else {
            0f
        }
    }

    private fun area(box: BoundingBox): Float {
        return (box.right - box.left)
            .coerceAtLeast(0f) *
                (box.bottom - box.top)
                    .coerceAtLeast(0f)
    }
}