package com.lensiq.app.feature.camera

import android.os.SystemClock
import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.CoordinateTransform
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lensiq.app.feature.scene.DetectionFrame
import com.lensiq.app.feature.scene.DetectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

private const val DETECTION_TTL_MS = 500L

@Composable
internal fun rememberStableDetectionState(
    source: StateFlow<DetectionState>,
    lifecycleOwner: LifecycleOwner
): State<DetectionState> {

    val presentationState = remember(
        source,
        lifecycleOwner
    ) {
        mutableStateOf<DetectionState>(
            DetectionState.Waiting
        )
    }

    LaunchedEffect(source, lifecycleOwner) {

        lifecycleOwner.lifecycle.repeatOnLifecycle(
            Lifecycle.State.RESUMED
        ) {
            val smoother = DetectionSmoother()
            var previous: DetectionFrame? = null

            val resumedAtMs = SystemClock.uptimeMillis()

            try {
                source.collectLatest { state ->

                    if (state !is DetectionState.Ready) {
                        previous = null
                        presentationState.value = state
                        return@collectLatest
                    }

                    val frame = state.frame
                    val now = SystemClock.uptimeMillis()
                    val age = now - frame.timestampMs

                    if (
                        frame.timestampMs < resumedAtMs ||
                        age >= DETECTION_TTL_MS ||
                        age < 0L
                    ) {
                        previous = null
                        presentationState.value =
                            DetectionState.Waiting
                        return@collectLatest
                    }

                    val old = previous

                    val stableFrame = if (
                        old != null &&
                        frame.timestampMs > old.timestampMs &&
                        now - old.timestampMs < DETECTION_TTL_MS &&
                        sameCoordinates(old, frame)
                    ) {
                        frame.copy(
                            objects = smoother.smooth(
                                previous = old.objects,
                                current = frame.objects
                            )
                        )
                    } else {
                        frame
                    }

                    previous = stableFrame

                    presentationState.value =
                        DetectionState.Ready(stableFrame)

                    val remaining = DETECTION_TTL_MS -
                            (SystemClock.uptimeMillis() -
                                    frame.timestampMs)

                    delay(remaining.coerceAtLeast(0L))

                    previous = null

                    presentationState.value =
                        DetectionState.Waiting
                }

            } finally {
                presentationState.value =
                    DetectionState.Waiting
            }
        }
    }

    return presentationState
}

@androidx.annotation.OptIn(
    markerClass = [TransformExperimental::class]
)
private fun sameCoordinates(
    previous: DetectionFrame,
    current: DetectionFrame
): Boolean {

    if (
        previous.imageWidth != current.imageWidth ||
        previous.imageHeight != current.imageHeight
    ) {
        return false
    }

    val old = previous.sourceTransform ?: return false
    val new = current.sourceTransform ?: return false

    val original = floatArrayOf(
        0f, 0f,
        current.imageWidth.toFloat(), 0f,
        0f, current.imageHeight.toFloat()
    )

    val mapped = original.copyOf()

    CoordinateTransform(old, new).mapPoints(mapped)

    return original.indices.all { index ->
        abs(original[index] - mapped[index]) < 0.5f
    }
}