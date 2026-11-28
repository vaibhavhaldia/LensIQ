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

@Composable
fun CameraPreview(modifier: Modifier = Modifier) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewView by remember {
        mutableStateOf<PreviewView?>(null)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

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

            var frameCount = 0L

            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                try {
                    frameCount++
                    if (frameCount == 1L || frameCount % 30L == 0L) {
                        Log.d(
                            "LensIQFrame",
                            "Frame: $frameCount | " +
                                    "Size: ${imageProxy.width}x${imageProxy.height} | " +
                                    "Rotation: ${imageProxy.imageInfo.rotationDegrees} | " +
                                    "Timestamp: ${imageProxy.imageInfo.timestamp} | " +
                                    "Format: ${imageProxy.format}"
                        )
                    }
                } finally {
                    imageProxy.close()
                }
            }

            try {
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )

                awaitCancellation()

            } finally {
                imageAnalysis.clearAnalyzer()
                cameraProvider.unbind(preview, imageAnalysis)
                cameraExecutor.shutdown()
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

        errorMessage?.let { message ->
            Text(
                text = message,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}