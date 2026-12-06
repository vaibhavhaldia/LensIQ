package com.lensiq.app.feature.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.feature.scene.GeminiFramePipeline
import com.lensiq.app.feature.scene.SceneDescriptionState
import androidx.compose.material3.Button
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

@Composable
fun GeminiCloudControls(
    pipeline: GeminiFramePipeline?,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {

    val state = if (pipeline != null) {
        pipeline.sceneState
            .collectAsStateWithLifecycle()
            .value
    } else {
        SceneDescriptionState.Disabled
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = state != SceneDescriptionState.Disabled,
                    enabled = pipeline != null,
                    role = Role.Switch,
                    onValueChange = onEnabledChange
                )
                .padding(vertical = 8.dp),

            verticalAlignment = Alignment.CenterVertically,

            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = "Cloud scene analysis",
                modifier = Modifier.weight(1f)
            )

            Switch(
                checked = state != SceneDescriptionState.Disabled,
                enabled = pipeline != null,
                onCheckedChange = null
            )
        }

        Text(
            text =  "Pressing Analyse now sends a camera image to Google. " +
                    "Internet is required. Free-tier data may be used " +
                    "for service improvement.",
            style = MaterialTheme.typography.bodySmall
        )
        if (state != SceneDescriptionState.Disabled) {

            Button(
                onClick = {
                    pipeline?.requestAnalysis()
                },
                enabled = pipeline != null &&
                        state != SceneDescriptionState.Queued &&
                        state !is SceneDescriptionState.Analysing,

                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when (state) {
                        SceneDescriptionState.Queued ->
                            "Waiting for camera frame..."

                        is SceneDescriptionState.Analysing ->
                            "Analysing..."

                        is SceneDescriptionState.Ready,
                        is SceneDescriptionState.Stale ->
                            "Analyse again"

                        else ->
                            "Analyse now"
                    }
                )
            }
        }
        Text(
            text = when (state) {

                SceneDescriptionState.Disabled ->
                    "Offline object detection only"

                SceneDescriptionState.Waiting ->
                    "Press Analyse now to describe your surroundings"

                is SceneDescriptionState.Queued ->
                    "Waiting for an eligible camera frame"

                is SceneDescriptionState.Ready ->
                    "Last analysed scene:\n${state.description}"

                is SceneDescriptionState.Error ->
                    state.message

                is SceneDescriptionState.Stale ->
                    "Earlier snapshot — not current surroundings:\n" +
                            state.snapshot.description

                is SceneDescriptionState.Analysing ->
                    "Analysing..."
            }
        )

        if (state is SceneDescriptionState.Ready) {
            Text(
                "Latency: ${state.latencyMs} ms",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Text(
            "AI descriptions may be inaccurate or outdated. " +
                    "Do not rely on them for safe navigation.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}