package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun GeminiTestScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pipeline by remember {
        mutableStateOf<GeminiFramePipeline?>(null)
    }

    var bitmap by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var status by remember {
        mutableStateOf("Loading test image")
    }

    DisposableEffect(scope) {
        val instance = GeminiFramePipeline(scope)

        pipeline = instance

        onDispose {
            instance.close()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        pipeline?.setCloudEnabled(false)
    }

    LaunchedEffect(context) {
        try {
            bitmap = withContext(Dispatchers.IO) {
                context.assets.open("gemini_test.jpg").use {
                    requireNotNull(BitmapFactory.decodeStream(it))
                }
            }

            status = "Ready"

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "Image loading failed: ${e.message}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text("Gemini sampling test")

        Text("Submit sends the test image to Google.")

        Button(
            enabled = bitmap != null && pipeline != null,
            onClick = {
                val image = bitmap
                val activePipeline = pipeline

                if (image != null && activePipeline != null) {

                    activePipeline.setCloudEnabled(true)

                    status = activePipeline.trySubmit {
                        image
                    }.name
                }
            }
        ) {
            Text("Submit test image")
        }

        Button(
            onClick = {
                pipeline?.setCloudEnabled(false)
                status = "Cloud analysis disabled"
            }
        ) {
            Text("Stop cloud analysis")
        }

        Text("Submission: $status")

        pipeline?.let { activePipeline ->

            val sceneState by activePipeline.sceneState
                .collectAsStateWithLifecycle()

            val message = when (val state = sceneState) {

                SceneDescriptionState.Disabled ->
                    "Cloud analysis disabled"

                SceneDescriptionState.Waiting ->
                    "Waiting for an image"

                is SceneDescriptionState.Analysing ->
                    "Analysing scene..."

                is SceneDescriptionState.Ready ->
                    state.description

                is SceneDescriptionState.Error ->
                    state.message

                is SceneDescriptionState.Stale ->
                    "Earlier snapshot — not current surroundings:\n" +
                            state.snapshot.description

                SceneDescriptionState.Queued ->
                    "Waiting for an eligible camera frame"
            }

            Text("Scene description")

            Text(message)

            val ready = sceneState as? SceneDescriptionState.Ready

            if (ready != null) {
                Text("Latency: ${ready.latencyMs} ms")
            }
        }
    }
}