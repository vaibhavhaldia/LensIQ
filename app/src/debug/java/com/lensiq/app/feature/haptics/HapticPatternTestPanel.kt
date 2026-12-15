package com.lensiq.app.feature.haptics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

@Composable
internal fun HapticPatternTestPanel(
    controller: HapticFeedbackController,
    lifecycleOwner: LifecycleOwner,
    automaticEnabled: Boolean,
    onAutomaticEnabledChange: (Boolean) -> Unit
) {

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement =
            Arrangement.spacedBy(4.dp)
    ) {

        Text(
            text = "Haptic diagnostics",
            style = MaterialTheme.typography.titleMedium
        )

        Text(
            text = "Vibrator: ${controller.isSupported} | " +
                    "Amplitude: ${controller.hasAmplitudeControl}",
            style = MaterialTheme.typography.bodySmall
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = "Automatic AI haptics",
                modifier = Modifier.weight(1f)
            )

            Switch(
                checked = automaticEnabled,
                enabled = controller.isSupported,
                onCheckedChange =
                    onAutomaticEnabledChange
            )
        }

        Text(
            text = "Disable automatic feedback to test patterns.",
            style = MaterialTheme.typography.bodySmall
        )

        val patterns = listOf(
            "Person" to HapticEvent(
                HapticType.PERSON_DETECTED
            ),
            "Text" to HapticEvent(
                HapticType.TEXT_DETECTED
            ),
            "Object 90%" to HapticEvent(
                HapticType.OBJECT_DETECTED,
                confidence = 0.90f
            ),
            "Uncertainty" to HapticEvent(
                HapticType.LOW_CONFIDENCE
            ),
            "Capture" to HapticEvent(
                HapticType.PHOTO_CAPTURED
            )
        )

        patterns.forEach { (label, event) ->

            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),

                enabled = controller.isSupported &&
                        !automaticEnabled,

                onClick = {

                    if (
                        lifecycleOwner.lifecycle
                            .currentState.isAtLeast(
                                Lifecycle.State.RESUMED
                            )
                    ) {
                        controller.play(event)
                    }
                }
            ) {
                Text("Test $label")
            }
        }

        TextButton(
            onClick = { controller.cancel() }
        ) {
            Text("Stop vibration")
        }
    }
}