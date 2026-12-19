package com.lensiq.app.feature.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.feature.scene.GeminiFramePipeline
import com.lensiq.app.feature.scene.SceneDescriptionState

@Composable
fun GeminiCloudControls(
    pipeline: GeminiFramePipeline?,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    credentialAvailable: Boolean
) {
    val state = if (pipeline != null && credentialAvailable)
        pipeline.sceneState.collectAsStateWithLifecycle().value else SceneDescriptionState.Disabled
    val available = pipeline != null && credentialAvailable
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
            value = state != SceneDescriptionState.Disabled,
            enabled = available, role = Role.Switch, onValueChange = onEnabledChange
        ).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Cloud scene analysis", modifier = Modifier.weight(1f))
            Switch(checked = state != SceneDescriptionState.Disabled,
                enabled = available, onCheckedChange = null)
        }
        if (!credentialAvailable) Text("Configure a personal Gemini key first.",
            style = MaterialTheme.typography.bodySmall)
        Text("Pressing Analyse now sends a camera image to Google using your own API key and quota. " +
            "Only upload images you have permission to share. Do not upload personal, sensitive or confidential information to unpaid services.",
            style = MaterialTheme.typography.bodySmall)
        if (state != SceneDescriptionState.Disabled) {
            Button(onClick = { pipeline?.requestAnalysis() },
                enabled = available && state != SceneDescriptionState.Queued && state !is SceneDescriptionState.Analysing,
                modifier = Modifier.fillMaxWidth()) {
                Text(when (state) {
                    SceneDescriptionState.Queued -> "Waiting for camera frame..."
                    is SceneDescriptionState.Analysing -> "Analysing..."
                    is SceneDescriptionState.Ready, is SceneDescriptionState.Stale -> "Analyse again"
                    else -> "Analyse now"
                })
            }
        }
        Text(when (state) {
            SceneDescriptionState.Disabled -> "Offline object detection only"
            SceneDescriptionState.Waiting -> "Press Analyse now to describe your surroundings"
            SceneDescriptionState.Queued -> "Waiting for an eligible camera frame"
            is SceneDescriptionState.Ready -> "Last analysed scene:\n${state.description}"
            is SceneDescriptionState.Error -> state.message
            is SceneDescriptionState.Stale -> "Earlier snapshot — not current surroundings:\n${state.snapshot.description}"
            is SceneDescriptionState.Analysing -> "Analysing..."
        })
        if (state is SceneDescriptionState.Ready) Text("Latency: ${state.latencyMs} ms",
            style = MaterialTheme.typography.bodySmall)
        Text("AI descriptions may be inaccurate or outdated. Do not rely on them for safe navigation.",
            style = MaterialTheme.typography.bodySmall)
    }
}
