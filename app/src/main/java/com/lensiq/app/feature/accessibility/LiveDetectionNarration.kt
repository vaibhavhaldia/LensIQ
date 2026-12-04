package com.lensiq.app.feature.accessibility

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lensiq.app.feature.scene.DetectionState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect

private const val DETECTION_TTL_MS = 500L

@Composable
internal fun LiveDetectionNarration(
    source: StateFlow<DetectionState>,
    lifecycleOwner: LifecycleOwner,
    enabled: Boolean
) {

    if (!enabled) return

    val context = LocalContext.current

    var controller by remember(
        context,
        lifecycleOwner,
        source
    ) {
        mutableStateOf<TtsController?>(null)
    }

    DisposableEffect(context, lifecycleOwner, source) {

        val instance = TtsController(context)

        controller = instance

        val lifecycle = lifecycleOwner.lifecycle

        val observer = LifecycleEventObserver { _, _ ->

            instance.setForeground(
                lifecycle.currentState
                    .isAtLeast(Lifecycle.State.RESUMED)
            )
        }

        lifecycle.addObserver(observer)

        instance.setForeground(
            lifecycle.currentState
                .isAtLeast(Lifecycle.State.RESUMED)
        )

        onDispose {
            lifecycle.removeObserver(observer)
            instance.close()
        }
    }

    val activeController = controller

    LaunchedEffect(
        activeController,
        source,
        lifecycleOwner
    ) {

        val tts = activeController
            ?: return@LaunchedEffect

        lifecycleOwner.lifecycle.repeatOnLifecycle(
            Lifecycle.State.RESUMED
        ) {
            val narrator = AccessibilityNarrator(tts)
            val gate = StableDetectionGate()

            val resumedAtMs = SystemClock.uptimeMillis()

            source.collect { state ->

                if (state !is DetectionState.Ready) {
                    gate.invalidate()
                    return@collect
                }

                val frame = state.frame

                val age = SystemClock.uptimeMillis() -
                        frame.timestampMs

                if (
                    frame.timestampMs < resumedAtMs ||
                    age < 0L ||
                    age >= DETECTION_TTL_MS
                ) {
                    gate.invalidate()
                    return@collect
                }

                val stableObjects = gate.update(
                    detections = frame.objects,
                    timestampMs = frame.timestampMs
                ) ?: return@collect

                if (
                    lifecycleOwner.lifecycle.currentState
                        .isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    narrator.maybeNarrate(
                        sceneDescription = null,
                        detections = stableObjects,
                        accessibilityMode = true
                    )
                }
            }
        }
    }
}