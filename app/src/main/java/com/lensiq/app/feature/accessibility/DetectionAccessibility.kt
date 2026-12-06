package com.lensiq.app.feature.accessibility

import com.lensiq.app.feature.scene.DetectionState
import kotlin.math.roundToInt

internal fun detectionAccessibilityDescription(
    state: DetectionState
): String {

    return when (state) {

        DetectionState.Waiting ->
            "Waiting for object detection."

        is DetectionState.Ready -> {

            val objects = state.frame.objects

            if (objects.isEmpty()) {
                "No objects detected."
            } else {

                val details = objects
                    .sortedBy { it.label }
                    .joinToString(". ") { detection ->

                        val confidence =
                            (detection.confidence * 100)
                                .roundToInt()

                        "${detection.label}, " +
                                "model confidence $confidence percent"
                    }

                val count = objects.size

                val countDescription =
                    if (count == 1) {
                        "1 object detected"
                    } else {
                        "$count objects detected"
                    }

                "$countDescription. $details."
            }
        }

        is DetectionState.Error ->
            "Object detection unavailable. ${state.message}"

        DetectionState.Closed ->
            "Object detector stopped."
    }
}