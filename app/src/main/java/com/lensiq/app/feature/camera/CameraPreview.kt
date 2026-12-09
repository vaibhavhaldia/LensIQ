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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.feature.scene.DetectionState
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lensiq.app.feature.scene.GeminiFramePipeline
import androidx.camera.core.UseCaseGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import com.lensiq.app.feature.accessibility.LiveAccessibilityNarration
import androidx.compose.material3.Button
import com.lensiq.app.feature.accessibility.AccessibilityToggle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.lensiq.app.feature.accessibility.detectionAccessibilityDescription
import com.lensiq.app.feature.ocr.OcrFramePipeline
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.LifecycleEventObserver
import com.lensiq.app.feature.ocr.OcrControls
import com.lensiq.app.feature.accessibility.OcrReadController
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.camera.core.Camera
import androidx.camera.core.CameraState
import androidx.lifecycle.asFlow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


private val cameraSessionMutex = Mutex()

private var cameraCleanupUncertain = false

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    onSpatialHandoff: (Boolean) -> Unit
) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewView by remember {
        mutableStateOf<PreviewView?>(null)
    }

    val spatialRequest = remember(
        previewView,
        lifecycleOwner
    ) {
        CompletableDeferred<Unit>()
    }

    var switchingMode by remember {
        mutableStateOf(false)
    }

    val reportHandoff by rememberUpdatedState(
        onSpatialHandoff
    )

    var geminiPipeline by remember(
        previewView,
        lifecycleOwner
    ) {
        mutableStateOf<GeminiFramePipeline?>(null)
    }

    var ocrPipeline by remember(
        previewView,
        lifecycleOwner
    ) {
        mutableStateOf<OcrFramePipeline?>(null)
    }

    val ocrReads = remember(ocrPipeline) {
        OcrReadController()
    }

    var ocrEnabled by remember {
        mutableStateOf(false)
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

    var accessibilityMode by remember {
        mutableStateOf(false)
    }

    var narrationStatus by remember {
        mutableStateOf("Audio descriptions off")
    }

    val detectionState by rememberStableDetectionState(
        source = objectDetector.detectionState,
        lifecycleOwner = lifecycleOwner
    )

    LiveAccessibilityNarration(
        source = objectDetector.detectionState,
        sceneSource = geminiPipeline?.sceneState,
        ocrReads = ocrReads,
        lifecycleOwner = lifecycleOwner,
        enabled = accessibilityMode,

        onStatusChange = { status ->
            narrationStatus = status
        }
    )

    LaunchedEffect(previewView, lifecycleOwner) {

        val view = previewView ?: return@LaunchedEffect

        cameraSessionMutex.withLock {

            if (cameraCleanupUncertain) {
                errorMessage =
                    "Previous camera cleanup failed. Restart LensIQ."

                return@withLock
            }

            var detectorCleanupFailed = false

        try {
            val cameraProvider = ProcessCameraProvider.awaitInstance(context)

            val preview = Preview.Builder().build()

            preview.setSurfaceProvider(view.surfaceProvider)

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                )
                .build()

            val viewPort = withTimeoutOrNull(5_000L) {
                var current = view.viewPort

                while (current == null) {
                    delay(16L)
                    current = view.viewPort
                }

                current
            } ?: error("Camera viewport is not ready")
            val cameraExecutor = Executors.newSingleThreadExecutor()

            val gemini = GeminiFramePipeline(parentScope = this)
            var sessionOcr: OcrFramePipeline? = null

            var boundCamera: Camera? = null

            try {
                cameraExecutor.execute {
                    objectDetector.initialize(context.applicationContext)
                }

                val ocr = OcrFramePipeline()
                sessionOcr = ocr

                imageAnalysis.setAnalyzer(
                    cameraExecutor,
                    MultiAIFrameAnalyser(
                        objectDetector,
                        gemini,
                        ocr
                    )
                )

                val useCaseGroup = UseCaseGroup.Builder()
                    .setViewPort(viewPort)
                    .addUseCase(preview)
                    .addUseCase(imageAnalysis)
                    .build()

                boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    useCaseGroup
                )
                geminiPipeline = gemini
                ocrPipeline = ocr

                spatialRequest.await()

            } finally {

                try {
                    gemini.close()

                } finally {

                    if (geminiPipeline === gemini) {
                        geminiPipeline = null
                    }

                    try {
                        sessionOcr?.close()

                    } finally {

                        if (ocrPipeline === sessionOcr) {
                            ocrPipeline = null
                        }

                        try {
                            imageAnalysis.clearAnalyzer()

                        } finally {

                            try {
                                cameraProvider.unbind(
                                    preview,
                                    imageAnalysis
                                )

                            } finally {

                                try {

                                    val closeTask = try {

                                        cameraExecutor.submit {
                                            objectDetector.close()
                                        }

                                    } finally {

                                        cameraExecutor.shutdown()
                                    }

                                    withContext(NonCancellable) {

                                        withContext(Dispatchers.IO) {

                                            closeTask.get(10, TimeUnit.SECONDS)

                                            check(
                                                cameraExecutor.awaitTermination(
                                                    5,
                                                    TimeUnit.SECONDS
                                                )
                                            ) {
                                                "Camera executor did not terminate"
                                            }
                                        }

                                        Log.i(
                                            "LensIQCameraMode",
                                            "Detector cleanup and executor termination complete"
                                        )
                                    }

                                } catch (e: CancellationException) {
                                    throw e

                                } catch (e: Exception) {

                                    detectorCleanupFailed = true

                                    Log.e(
                                        "LensIQCameraMode",
                                        "Detector cleanup failed",
                                        e
                                    )

                                    throw e
                                }

                            }
                        }
                    }
                    val camera = checkNotNull(boundCamera)

                    val released = withTimeoutOrNull(5_000L) {

                        camera.cameraInfo.cameraState
                            .asFlow()
                            .first {
                                it.type == CameraState.Type.CLOSED
                            }

                        true

                    } ?: false

                    Log.i(
                        "LensIQCameraMode",
                        "CameraX released=$released"
                    )

                    val foreground = lifecycleOwner.lifecycle
                        .currentState
                        .isAtLeast(Lifecycle.State.RESUMED)

                    reportHandoff(released && foreground)
                }
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(
                "LensIQCamera",
                "Camera session failed",
                e
            )

            when {

                detectorCleanupFailed -> {
                    switchingMode = true
//                    detectorCleanupFailed = true
//                    cameraCleanupUncertain = true
                    errorMessage =
                        "Camera cleanup failed. Restart LensIQ."
                }

                switchingMode -> {
                    reportHandoff(false)
                }

                else -> {
                    errorMessage = "Unable to start camera"
                }
            }
        }
    }
}
    DisposableEffect(
        ocrPipeline,
        lifecycleOwner,
        ocrEnabled
    ) {

        val pipeline = ocrPipeline
        val lifecycle = lifecycleOwner.lifecycle

        fun updateOcrAvailability() {

            val isForeground = lifecycle.currentState
                .isAtLeast(Lifecycle.State.RESUMED)

            pipeline?.setEnabled(
                ocrEnabled && isForeground
            )
        }

        val observer = LifecycleEventObserver { _, _ ->
            updateOcrAvailability()
        }

        lifecycle.addObserver(observer)

        updateOcrAvailability()

        onDispose {

            lifecycle.removeObserver(observer)

            pipeline?.setEnabled(false)
        }
    }
    LifecycleEventEffect(
        Lifecycle.Event.ON_PAUSE,
        lifecycleOwner = lifecycleOwner
    ) {
        geminiPipeline?.setCloudEnabled(false)

        ocrReads.clear()
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val controlsMaxHeight = maxHeight * 0.45f

        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode =
                        PreviewView.ImplementationMode.COMPATIBLE

                    scaleType = PreviewView.ScaleType.FIT_CENTER
//                    scaleType = PreviewView.ScaleType.FILL_CENTER  - somewhat fullscreen camera

                    contentDescription = "Live camera preview"

                    previewView = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        DetectionOverlay(
            frame = (detectionState as? DetectionState.Ready)
                ?.frame,
            previewView = previewView,
            modifier = Modifier.matchParentSize()
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = controlsMaxHeight)
                .background(MaterialTheme.colorScheme.surface)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),

            horizontalAlignment = Alignment.CenterHorizontally,

            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (switchingMode) {
                Text("Switching camera mode...")
                return@Column
            }

            Button(
                modifier = Modifier.fillMaxWidth(),

                enabled = geminiPipeline != null &&
                        ocrPipeline != null,

                onClick = {

                    switchingMode = true

                    accessibilityMode = false
                    ocrEnabled = false

                    ocrReads.clear()

                    geminiPipeline?.setCloudEnabled(false)
                    ocrPipeline?.setEnabled(false)

                    spatialRequest.complete(Unit)
                }
            ) {
                Text("Open spatial mode")
            }

            AccessibilityToggle(
                isEnabled = accessibilityMode,

                onToggle = { enabled ->

                    accessibilityMode = enabled

                    if (!enabled) {
                        ocrReads.clear()
                    }
                },

                modifier = Modifier.fillMaxWidth()
            )
            if (accessibilityMode) {

                Text(
                    text = narrationStatus,

                    color = MaterialTheme.colorScheme.onSurface,

                    style = MaterialTheme.typography.bodySmall,

                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surface
                        )
                        .padding(12.dp)
                )
            }

            OcrControls(
                pipeline = ocrPipeline,
                lifecycleOwner = lifecycleOwner,
                enabled = ocrEnabled,
                audioEnabled = accessibilityMode,
                readController = ocrReads,

                onEnabledChange = { enabled ->

                    ocrEnabled = enabled

                    if (!enabled) {
                        ocrReads.clear()
                    }
                },

                modifier = Modifier.fillMaxWidth()
            )

            GeminiCloudControls(
                pipeline = geminiPipeline,

                onEnabledChange = { enabled ->

                    val isForeground = lifecycleOwner.lifecycle
                        .currentState
                        .isAtLeast(Lifecycle.State.RESUMED)

                    geminiPipeline?.setCloudEnabled(
                        enabled && isForeground
                    )
                },

                modifier = Modifier.fillMaxWidth()
            )
        }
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
        val accessibleSummary =
            detectionAccessibilityDescription(detectionState)

        Text(
            text = summary,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp)
                .clearAndSetSemantics {
                    contentDescription = accessibleSummary
                }
        )
        errorMessage?.let { message ->
            Text(
                text = message,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}