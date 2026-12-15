package com.lensiq.app.feature.haptics

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lensiq.app.feature.scene.DetectionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

@Composable
internal fun LiveAIHaptics(
    source: StateFlow<DetectionState>,
    ocrSamples: Flow<OcrHapticSample?>,
    ocrTtlMs: Long,
    ocrEnabled: Boolean,
    lifecycleOwner: LifecycleOwner,
    controller: HapticFeedbackController,
    enabled: Boolean
) {

    val currentOcrEnabled by rememberUpdatedState(
        ocrEnabled
    )

    DisposableEffect(controller, lifecycleOwner) {

        val lifecycle = lifecycleOwner.lifecycle

        val observer = LifecycleEventObserver { _, _ ->

            if (
                !lifecycle.currentState.isAtLeast(
                    Lifecycle.State.RESUMED
                )
            ) {
                controller.cancel()
            }
        }

        lifecycle.addObserver(observer)

        onDispose {

            lifecycle.removeObserver(observer)

            controller.cancel()
        }
    }

    LaunchedEffect(
        source,
        ocrSamples,
        ocrTtlMs,
        lifecycleOwner,
        controller,
        enabled
    ) {

        if (!enabled || !controller.isSupported) {
            return@LaunchedEffect
        }

        lifecycleOwner.lifecycle.repeatOnLifecycle(
            Lifecycle.State.RESUMED
        ) {

            val coordinator = HapticCoordinator(
                sessionStartedAtMs =
                    SystemClock.uptimeMillis(),
                ocrTtlMs = ocrTtlMs
            )

            try {

                combine(
                    source,
                    ocrSamples,
                    snapshotFlow { currentOcrEnabled }
                ) { detection, ocr, textEnabled ->

                    Triple(detection, ocr, textEnabled)

                }.collect { (detection, ocr, textEnabled) ->

                    val startedAtNs =
                        SystemClock.elapsedRealtimeNanos()

                    val nowMs =
                        SystemClock.uptimeMillis()

                    if (detection is DetectionState.Ready) {

                        val frame = detection.frame

                        coordinator.observeObjects(
                            detections = frame.objects.map {
                                HapticDetection(
                                    label = it.label,
                                    confidence = it.confidence
                                )
                            },
                            timestampMs = frame.timestampMs,
                            nowMs = nowMs
                        )

                    } else {

                        coordinator.invalidateObjects()
                    }

                    if (textEnabled && ocr != null) {

                        coordinator.observeText(
                            sample = ocr,
                            nowMs = nowMs
                        )

                    } else {

                        coordinator.invalidateText()
                    }

                    val event =
                        coordinator.nextEvent(nowMs)

                    if (event != null) {

                        val decisionMs =
                            (SystemClock.elapsedRealtimeNanos() -
                                    startedAtNs) / 1_000_000.0

                        val submitted =
                            controller.play(event)

                        Log.i(
                            "LensIQHapticAI",
                            "event=${event.type}, " +
                                    "decisionMs=$decisionMs, " +
                                    "submitted=$submitted"
                        )
                    }
                }

            } finally {

                controller.cancel()
            }
        }
    }
}