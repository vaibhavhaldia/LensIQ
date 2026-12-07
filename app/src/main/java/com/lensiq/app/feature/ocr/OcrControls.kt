package com.lensiq.app.feature.ocr

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun OcrControls(
    pipeline: OcrFramePipeline?,
    lifecycleOwner: LifecycleOwner,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {

    val state by produceState<OcrState>(
        initialValue = OcrState.Disabled,
        pipeline,
        lifecycleOwner
    ) {

        value = OcrState.Disabled

        val activePipeline = pipeline
            ?: return@produceState

        lifecycleOwner.lifecycle.repeatOnLifecycle(
            Lifecycle.State.RESUMED
        ) {

            try {

                activePipeline.ocrState.collectLatest { state ->

                    if (state is OcrState.Ready) {

                        val age = SystemClock.elapsedRealtime() -
                                state.frame.sampledAtMs

                        val remaining =
                            OcrFramePipeline.RESULT_TTL_MS - age

                        if (
                            age < 0L ||
                            remaining <= 0L
                        ) {
                            value = OcrState.Waiting

                        } else {

                            value = state

                            delay(remaining)

                            value = OcrState.Waiting
                        }

                    } else {
                        value = state
                    }
                }

            } finally {
                value = OcrState.Disabled
            }
        }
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
                    value = enabled,
                    enabled = pipeline != null,
                    role = Role.Switch,
                    onValueChange = onEnabledChange
                ),

            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = "Text recognition",
                modifier = Modifier.weight(1f)
            )

            Switch(
                checked = enabled,
                enabled = pipeline != null,
                onCheckedChange = null
            )
        }

        if (enabled) {

            Text(
                text = when (val current = state) {

                    OcrState.Disabled ->
                        "Text recognition inactive"

                    OcrState.Waiting ->
                        "Waiting for fresh text recognition"

                    OcrState.Closed ->
                        "Text recognizer stopped"

                    is OcrState.Error ->
                        current.message

                    is OcrState.Ready -> {

                        val frame = current.frame

                        "OCR: ${frame.latencyMs} ms | " +
                                "${frame.lines.size} lines\n\n" +
                                frame.text.ifBlank {
                                    "No text detected"
                                }
                    }
                },

                style = MaterialTheme.typography.bodyMedium,

                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 120.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}