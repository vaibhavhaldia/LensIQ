package com.lensiq.app.feature.accessibility

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Slider
import java.util.Locale
import com.lensiq.app.feature.scene.BoundingBox
import com.lensiq.app.feature.scene.DetectedObject

@Composable
fun TtsTestScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var controller by remember {
        mutableStateOf<TtsController?>(null)
    }

    var status by remember {
        mutableStateOf("")
    }

    DisposableEffect(context, lifecycleOwner) {

        val instance = TtsController(context)

        controller = instance
        status = ""

        val lifecycle = lifecycleOwner.lifecycle

        val observer = LifecycleEventObserver { _, _ ->

            val active = lifecycle.currentState
                .isAtLeast(Lifecycle.State.RESUMED)

            instance.setForeground(active)

            if (!active) {
                status = ""
            }
        }

        lifecycle.addObserver(observer)

        instance.setForeground(
            lifecycle.currentState
                .isAtLeast(Lifecycle.State.RESUMED)
        )

        onDispose {
            lifecycle.removeObserver(observer)

            instance.close()

            if (controller === instance) {
                controller = null
            }
        }
    }

    val activeController = controller

    val narrator = remember(activeController) {
        activeController?.let {
            AccessibilityNarrator(it)
        }
    }

    var speechRate by remember(activeController) {
        mutableFloatStateOf(1.0f)
    }

    var appliedRate by remember(activeController) {
        mutableStateOf<Float?>(null)
    }

    val speechState = if (activeController != null) {

        activeController.speechState
            .collectAsStateWithLifecycle()
            .value

    } else {
        SpeechState.Idle
    }

    val state = if (activeController != null) {
        activeController.state
            .collectAsStateWithLifecycle()
            .value
    } else {
        TtsState.Initializing
    }

    val isReady = state is TtsState.Ready

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("LensIQ — TTS controller test")

        Text(
            when (state) {
                TtsState.Initializing ->
                    "Initializing speech engine..."

                is TtsState.Ready ->
                    "Speech engine ready"

                is TtsState.Unavailable ->
                    state.message

                TtsState.Closed ->
                    "Speech engine closed"
            }
        )
        Text(
            text = when (val speech = speechState) {

                SpeechState.Idle ->
                    "Speech idle"

                is SpeechState.Queued ->
                    "Speech queued"

                is SpeechState.Speaking ->
                    "Speaking..."

                is SpeechState.Completed ->
                    "Speech completed"

                is SpeechState.Stopped ->
                    "Speech stopped"

                is SpeechState.Failed ->
                    "Speech failed: ${speech.errorCode}"
            }
        )

        if (state is TtsState.Ready) {
            Text("Voice: ${state.voiceName ?: "Unknown"}")

            Text(
                when (state.requiresNetwork) {
                    true -> "Network-dependent voice"
                    false -> "Offline-capable voice"
                    null -> "Voice capability unknown"
                }
            )
        }

        Text(
            text = "Speech rate: " +
                    String.format(Locale.US, "%.2fx", speechRate)
        )

        Slider(
            value = speechRate,

            onValueChange = { rate ->
                speechRate = rate
            },

            onValueChangeFinished = {

                val accepted =
                    activeController?.setSpeechRate(speechRate) == true

                if (accepted) {
                    appliedRate = speechRate
                    status = "Speech rate updated"
                } else {
                    speechRate = appliedRate ?: 1.0f
                    status = "Unable to update speech rate"
                }
            },

            valueRange = 0.5f..2.0f,

            enabled = isReady,

            modifier = Modifier.fillMaxWidth()
        )

        Text(
            appliedRate?.let {
                "Applied rate: " +
                        String.format(Locale.US, "%.2fx", it)
            } ?: "Using engine default"
        )

        Button(
            enabled = isReady,
            onClick = {
                val accepted = activeController?.speak(
                    text = "Lens IQ combines local object detection " +
                            "with cloud based scene understanding to " +
                            "provide accessible descriptions of the environment.",
                    replaceCurrent = true
                ) == true

                status = if (accepted) {
                    "Speech request accepted"
                } else {
                    "Speech request rejected"
                }
            }
        ) {
            Text("Speak test sentence")
        }

        Button(
            enabled = isReady,

            onClick = {

                val accepted = activeController?.speak(
                    text = "A new object has been detected.",
                    replaceCurrent = false
                ) == true

                status = if (accepted) {
                    "Automatic speech accepted"
                } else {
                    "Automatic speech rejected"
                }
            }
        ) {
            Text("Test automatic narration")
        }

        Button(
            enabled = isReady && speechState.isBusy,
            onClick = {
                val stopped = controller?.stop() == true

                status = if (stopped) {
                    "Stop requested"
                } else {
                    "Unable to stop speech"
                }
            }
        ) {
            Text("Stop speech")
        }

        Text(status)

        Button(
            enabled = isReady,
            onClick = {
                val accepted = narrator?.maybeNarrate(
                    sceneDescription = null,
                    detections = listOf(
                        testDetection("bottle")
                    ),
                    accessibilityMode = true
                ) == true

                status = if (accepted) {
                    "Narration accepted"
                } else {
                    "Narration suppressed"
                }
            }
        ) {
            Text("Test bottle detection")
        }

        Button(
            enabled = isReady,
            onClick = {
                val accepted = narrator?.maybeNarrate(
                    sceneDescription = null,
                    detections = listOf(
                        testDetection("bottle"),
                        testDetection("person")
                    ),
                    accessibilityMode = true
                ) == true

                status = if (accepted) {
                    "Narration accepted"
                } else {
                    "Narration suppressed"
                }
            }
        ) {
            Text("Test bottle and person")
        }
    }
}
private fun testDetection(
    label: String
): DetectedObject {

    return DetectedObject(
        label = label,
        confidence = 0.9f,
        boundingBox = BoundingBox(
            left = 0f,
            top = 0f,
            right = 100f,
            bottom = 100f
        )
    )
}