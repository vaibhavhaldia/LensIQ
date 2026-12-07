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
import androidx.compose.material3.Button
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.feature.accessibility.OcrReadController
import com.lensiq.app.feature.accessibility.OcrReadState

@Composable
internal fun OcrControls(
    pipeline: OcrFramePipeline?,
    lifecycleOwner: LifecycleOwner,
    enabled: Boolean,
    audioEnabled: Boolean,
    readController: OcrReadController,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {

    val readState by readController.state
        .collectAsStateWithLifecycle()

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

        // 1. Text recognition toggle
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

            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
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

            // 2. Display recognized text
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

            // 3. Explicit reading request
            val readyFrame = (state as? OcrState.Ready)?.frame

            Button(
                enabled = audioEnabled &&
                        readyFrame?.text?.isNotBlank() == true &&
                        readState !is OcrReadState.Pending,

                modifier = Modifier.fillMaxWidth(),

                onClick = {

                    if (
                        lifecycleOwner.lifecycle.currentState
                            .isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        val latestFrame =
                            (pipeline?.ocrState?.value
                                    as? OcrState.Ready)?.frame

                        readController.request(latestFrame)
                    }
                }
            ) {
                Text("Read text")
            }

            // 4. Audio requirement
            if (!audioEnabled) {

                Text(
                    text = "Enable audio descriptions to read text aloud.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 5. Reading request status
            when (val current = readState) {

                OcrReadState.Idle -> Unit

                is OcrReadState.Pending -> {
                    Text("Waiting to read text...")
                }

                is OcrReadState.Message -> {
                    Text(current.text)
                }
            }
        }
    }
}