package com.lensiq.app.feature.camera

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import androidx.camera.core.ImageAnalysis
import java.util.concurrent.Executors
import com.lensiq.app.feature.scene.MultiAIFrameAnalyser
import com.lensiq.app.feature.scene.ObjectDetectorPipeline
import com.lensiq.app.feature.scene.GeminiSceneAnalyser
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.io.DataInputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.feature.scene.DetectionState
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp

@Composable
fun CameraPreview(modifier: Modifier = Modifier) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(context) {

        withContext(Dispatchers.IO) {

            try {
                val modelName = "efficientdet_lite0_int8.tflite"

                val header = ByteArray(8)

                context.assets.open(modelName).use { stream ->
                    DataInputStream(stream).readFully(header)
                }

                val identifier = String(
                    header,
                    4,
                    4,
                    Charsets.US_ASCII
                )

                Log.d(
                    "LensIQModel",
                    "MediaPipe API: ${ObjectDetector::class.java.name}"
                )

                if (identifier == "TFL3") {
                    Log.d("LensIQModel", "Model asset found")
                    Log.d("LensIQModel", "TFLite header verified: $identifier")
                } else {
                    Log.e("LensIQModel", "Unexpected model header: $identifier")
                }

            } catch (e: IOException) {
                Log.e("LensIQModel", "Unable to read model asset", e)
            }
        }
    }

    var previewView by remember {
        mutableStateOf<PreviewView?>(null)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    val objectDetector = remember(
        previewView,
        lifecycleOwner
    ) {
        ObjectDetectorPipeline()
    }

    val detectionState by
    objectDetector.detectionState.collectAsStateWithLifecycle()

    LaunchedEffect(previewView, lifecycleOwner) {

        val view = previewView ?: return@LaunchedEffect

        try {
            val cameraProvider = ProcessCameraProvider.awaitInstance(context)

            val preview = Preview.Builder().build()

            preview.setSurfaceProvider(view.surfaceProvider)

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                )
                .build()

            val cameraExecutor = Executors.newSingleThreadExecutor()

            val geminiSceneAnalyser = GeminiSceneAnalyser()

            val multiAIFrameAnalyser = MultiAIFrameAnalyser(
                objectDetector = objectDetector,
                geminiSceneAnalyser = geminiSceneAnalyser
            )

            try {
                cameraExecutor.execute {
                    objectDetector.initialize(context.applicationContext)
                }

                imageAnalysis.setAnalyzer(
                    cameraExecutor,
                    multiAIFrameAnalyser
                )

                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )
                awaitCancellation()

            } finally {
                try {
                    imageAnalysis.clearAnalyzer()
                    cameraProvider.unbind(preview, imageAnalysis)

                } finally {
                    cameraExecutor.execute {
                        objectDetector.close()
                    }
                    cameraExecutor.shutdown()
                }
            }

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("LensIQCamera", "Camera initialization failed", e)
            errorMessage = "Unable to start camera"
        }
    }

    Box(modifier = modifier.fillMaxSize()) {

        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode =
                        PreviewView.ImplementationMode.COMPATIBLE

                    scaleType = PreviewView.ScaleType.FIT_CENTER

                    contentDescription = "Live camera preview"

                    previewView = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        val summary = when (val state = detectionState) {

            DetectionState.Waiting ->
                "Waiting for detection..."

            is DetectionState.Ready -> {

                val frame = state.frame

                val labels = frame.objects
                    .map { it.label }
                    .distinct()
                    .joinToString(", ")

                if (frame.objects.isEmpty()) {
                    "No objects detected"
                } else {
                    "${frame.objects.size} objects | " +
                            "${frame.latencyMs} ms\n" +
                            labels
                }
            }

            is DetectionState.Error ->
                state.message

            DetectionState.Closed ->
                "Detector stopped"
        }

        Text(
            text = summary,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp)
        )
        errorMessage?.let { message ->
            Text(
                text = message,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}