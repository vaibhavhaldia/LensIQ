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
import androidx.camera.core.ImageAnalysis
import java.util.concurrent.Executors
import com.lensiq.app.feature.scene.MultiAIFrameAnalyser
import com.lensiq.app.feature.scene.ObjectDetectorPipeline
import com.lensiq.app.feature.scene.DetectionState
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.HorizontalDivider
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
import androidx.lifecycle.LifecycleEventObserver
import com.lensiq.app.feature.ocr.OcrControls
import com.lensiq.app.feature.accessibility.OcrReadController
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
import android.os.SystemClock
import android.view.Surface
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.asExecutor
import com.lensiq.app.feature.tagging.PhotoTaggingPipeline
import com.lensiq.app.feature.tagging.worker.CloudConsentSwitch
import com.lensiq.app.data.preferences.CloudConsentStore
import android.content.Intent
import com.lensiq.app.feature.library.PhotoLibraryActivity
import com.lensiq.app.feature.haptics.HapticFeedbackController
import com.lensiq.app.feature.haptics.LiveAIHaptics
import com.lensiq.app.feature.haptics.OcrHapticSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.data.preferences.HapticPreferences
import com.lensiq.app.feature.haptics.CameraHapticSession
import com.lensiq.app.feature.haptics.HapticsSettingRow
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import com.lensiq.app.feature.cloud.GeminiKeySettings
import com.lensiq.app.data.preferences.GeminiCredentialStore

private val cameraSessionMutex = Mutex()

private var cameraCleanupUncertain = false

private data class CaptureSession(
    val imageCapture: ImageCapture,
    val storage: PhotoStorage,
    val taggingPipeline: PhotoTaggingPipeline
)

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

    var captureSession by remember(
        previewView,
        lifecycleOwner
    ) {
        mutableStateOf<CaptureSession?>(null)
    }

    var captureInProgress by remember(
        previewView,
        lifecycleOwner
    ) {
        mutableStateOf(false)
    }

    var captureStatus by remember(
        previewView,
        lifecycleOwner
    ) {
        mutableStateOf("Photo capture not ready")
    }

    var showCameraControls by rememberSaveable {
        mutableStateOf(false)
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

    val libraryContext = LocalContext.current

    val reportHandoff by rememberUpdatedState(
        onSpatialHandoff
    )

    val cloudConsent = remember(context) {
        CloudConsentStore(context.applicationContext)
    }

    val geminiCredentials = remember(context) {
        GeminiCredentialStore(context.applicationContext)
    }

    val geminiAccess by
    geminiCredentials.access.collectAsStateWithLifecycle()

    val currentCloudConsentSession by
    cloudConsent.uiSession.collectAsState(initial = null)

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

    val hapticController = remember(context) {

        HapticFeedbackController(
            context.applicationContext
        )
    }

    val hapticOcrSamples: Flow<OcrHapticSample?> =
        remember(ocrPipeline) {

            ocrPipeline?.hapticSamples
                ?: flowOf(null)
        }

    val hapticOcrTtlMs =
        ocrPipeline?.hapticTtlMs ?: 1_000L

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    val objectDetector = remember(
        previewView,
        lifecycleOwner
    ) {
        ObjectDetectorPipeline()
    }

    val hapticSession = remember(
        hapticController,
        lifecycleOwner,
        objectDetector
    ) {

        CameraHapticSession(
            controller = hapticController,
            lifecycleOwner = lifecycleOwner
        )
    }

    val hapticPreferences = remember(context) {

        HapticPreferences(
            context.applicationContext
        )
    }

    val hapticScope = rememberCoroutineScope()

    val persistedHaptics by
    hapticPreferences.enabled.collectAsStateWithLifecycle(
        initialValue = null
    )

    var pendingHapticSetting by remember {
        mutableStateOf<Boolean?>(null)
    }

    var hapticWriteFailed by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(
        persistedHaptics,
        pendingHapticSetting
    ) {

        if (
            pendingHapticSetting != null &&
            persistedHaptics == pendingHapticSetting
        ) {
            pendingHapticSetting = null
        }
    }

    val hapticsEnabled =
        persistedHaptics == true &&
                pendingHapticSetting == null &&
                !hapticWriteFailed &&
                hapticController.isSupported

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

    LiveAIHaptics(
        source = objectDetector.detectionState,
        ocrSamples = hapticOcrSamples,
        ocrTtlMs = hapticOcrTtlMs,
        ocrEnabled = ocrEnabled,
        lifecycleOwner = lifecycleOwner,
        session = hapticSession,
        enabled = hapticsEnabled && !switchingMode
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

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    )
                    .setTargetRotation(
                        view.display?.rotation ?: Surface.ROTATION_0
                    )
                    .build()

                val photoStorage = withContext(Dispatchers.IO) {
                    PhotoStorage(context.applicationContext)
                }

                val taggingPipeline = withContext(Dispatchers.IO) {
                    PhotoTaggingPipeline.getInstance(
                        context.applicationContext
                    )
                }

                try {
                    taggingPipeline.prepare()

                } catch (e: CancellationException) {

                    throw e

                } catch (e: Exception) {

                    Log.e(
                        "LensIQAutoTagging",
                        "Initial photo recovery failed",
                        e
                    )
                }

                val viewPort = withTimeoutOrNull(5_000L) {
                    var current = view.viewPort

                    while (current == null) {
                        delay(16L)
                        current = view.viewPort
                    }

                    current
                } ?: error("Camera viewport is not ready")
                val cameraExecutor = Executors.newSingleThreadExecutor()

                val gemini = GeminiFramePipeline(
                    parentScope = this,
                    credentials = geminiCredentials
                )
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
                        .addUseCase(imageCapture)
                        .build()

                    boundCamera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        useCaseGroup
                    )
                    geminiPipeline = gemini
                    ocrPipeline = ocr

                    captureSession = CaptureSession(
                        imageCapture = imageCapture,
                        storage = photoStorage,
                        taggingPipeline = taggingPipeline
                    )

                    captureStatus = "Ready to capture"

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
                                        imageAnalysis,
                                        imageCapture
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
                "${frame.objects.size} ${if (frame.objects.size == 1) "object" else "objects"} | " +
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Reserve status space; never cover the camera with text.
        Text(
            text = summary,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clearAndSetSemantics {
                    contentDescription = accessibleSummary
                }
        )

        // The preview and bounding boxes share exactly the same bounds.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(androidx.compose.ui.graphics.Color.Black)
        ) {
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
            DetectionOverlay(
                frame = (detectionState as? DetectionState.Ready)
                    ?.frame,
                previewView = previewView,
                modifier = Modifier.matchParentSize()
            )

            errorMessage?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(12.dp)
                )
            }
        }

        // Keep the capture state visible even when the controls sheet is closed.
        Text(
            text = if (switchingMode) {
                "Switching camera mode..."
            } else {
                captureStatus
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )

        CameraActionBar(
            onCapture = capture@{
                val session = captureSession ?: return@capture

                if (captureInProgress || switchingMode) {
                    return@capture
                }

                if (!lifecycleOwner.lifecycle.currentState
                        .isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    return@capture
                }

                captureInProgress = true
                captureStatus = "Capturing photo..."

                val photo = session.storage.createPhoto()
                val pending = session.storage.pendingFile(photo)

                val mainExecutor =
                    ContextCompat.getMainExecutor(context)

                val ioExecutor = Dispatchers.IO.asExecutor()

                val startedAt = SystemClock.elapsedRealtime()

                fun finishCapture(message: String) {
                    mainExecutor.execute {
                        if (captureSession === session) {
                            captureInProgress = false
                            captureStatus = message
                        }
                    }
                }

                fun discardPending() {
                    runCatching {
                        session.storage.discardPending(photo)
                    }.onSuccess { deleted ->
                        if (!deleted) {
                            Log.w("LensIQCapture", "Pending cleanup failed")
                        }
                    }.onFailure {
                        Log.w("LensIQCapture", "Pending cleanup failed", it)
                    }
                }

                try {
                    session.imageCapture.targetRotation =
                        previewView?.display?.rotation
                            ?: Surface.ROTATION_0

                    val options = ImageCapture.OutputFileOptions
                        .Builder(pending)
                        .build()

                    val captureConsentSession =
                        currentCloudConsentSession

                    val confirmCaptureHaptically =
                        hapticSession.confirmationForCapture()

                    session.imageCapture.takePicture(
                        options,
                        ioExecutor,

                        object : ImageCapture.OnImageSavedCallback {

                            override fun onImageSaved(
                                outputFileResults:
                                ImageCapture.OutputFileResults
                            ) {
                                val savedAt =
                                    SystemClock.elapsedRealtime()

                                try {
                                    val file = session.storage.publish(photo)

                                    val publishedAt =
                                        SystemClock.elapsedRealtime()

                                    Log.i(
                                        "LensIQCapture",
                                        "SUCCESS id=${photo.id}, " +
                                                "captureMs=${savedAt - startedAt}, " +
                                                "publishMs=${publishedAt - savedAt}, " +
                                                "totalMs=${publishedAt - startedAt}, " +
                                                "bytes=${file.length()}"
                                    )

                                    val publishedAtNs =
                                        SystemClock.elapsedRealtimeNanos()

                                    hapticScope.launch {

                                        confirmCaptureHaptically(publishedAtNs)
                                    }

                                    session.taggingPipeline.onPhotoPublished(
                                        photo = photo,
                                        shutterElapsedMs = startedAt,
                                        cloudConsentSession = captureConsentSession,

                                        onRegistered = { registered ->

                                            finishCapture(
                                                if (registered) {
                                                    "Photo saved"
                                                } else {
                                                    "Photo saved; indexing failed"
                                                }
                                            )
                                        }
                                    )

                                } catch (e: Exception) {
                                    discardPending()

                                    Log.e(
                                        "LensIQCapture",
                                        "Photo publication failed",
                                        e
                                    )

                                    finishCapture("Unable to save photo")
                                }
                            }

                            override fun onError(
                                exception: ImageCaptureException
                            ) {
                                discardPending()

                                Log.e(
                                    "LensIQCapture",
                                    "Capture failed",
                                    exception
                                )

                                finishCapture("Photo capture failed")
                            }
                        }
                    )

                } catch (e: Exception) {

                    ioExecutor.execute {
                        discardPending()
                    }

                    Log.e("LensIQCapture", "Submission failed", e)

                    finishCapture("Photo capture failed")
                }
            },
            onGallery = {
                if (!switchingMode) {
                    libraryContext.startActivity(
                        Intent(libraryContext, PhotoLibraryActivity::class.java)
                    )
                }
            },
            onControls = {
                if (!switchingMode) {
                    showCameraControls = true
                }
            },
            captureEnabled = captureSession != null &&
                    !captureInProgress && !switchingMode
        )
    }

    // Presentation only: pipeline owners and effects remain above this block.
    if (showCameraControls && !switchingMode) {
        CameraControlsSheet(
            onDismiss = { showCameraControls = false }
        ) {
            HorizontalDivider()
            GeminiKeySettings(
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalDivider()
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = geminiPipeline != null &&
                        ocrPipeline != null && !captureInProgress && !switchingMode,
                onClick = spatial@{
                    if (captureInProgress || switchingMode) return@spatial

                    showCameraControls = false
                    switchingMode = true
                    accessibilityMode = false
                    ocrEnabled = false
                    hapticSession.stop()
                    ocrReads.clear()
                    geminiPipeline?.setCloudEnabled(false)
                    ocrPipeline?.setEnabled(false)
                    spatialRequest.complete(Unit)
                }
            ) {
                Text("Open spatial mode")
            }

            HorizontalDivider()

            HapticsSettingRow(
                isEnabled = pendingHapticSetting
                    ?: (persistedHaptics == true),

                available = hapticController.isSupported &&
                        persistedHaptics != null,

                busy = pendingHapticSetting != null,

                modifier = Modifier.fillMaxWidth(),

                onToggle = { enabled ->

                    if (
                        pendingHapticSetting == null &&
                        persistedHaptics != null
                    ) {

                        pendingHapticSetting = enabled
                        hapticWriteFailed = false

                        // Immediately invalidate the current session.
                        hapticSession.stop()

                        hapticScope.launch {

                            try {

                                hapticPreferences.setEnabled(enabled)

                            } catch (e: CancellationException) {

                                throw e

                            } catch (e: Exception) {

                                hapticWriteFailed = true
                                pendingHapticSetting = null

                                Log.e(
                                    "LensIQHapticPrefs",
                                    "WRITE_FAILED",
                                    e
                                )
                            }
                        }
                    }
                }
            )

            if (hapticWriteFailed) {

                Text(
                    text = "Could not save haptic preference. " +
                            "Feedback paused. Retry the setting.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            HorizontalDivider()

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

                credentialAvailable =
                    geminiAccess.credentialId != null,

                onEnabledChange = { enabled ->

                    val isForeground =
                        lifecycleOwner.lifecycle
                            .currentState
                            .isAtLeast(Lifecycle.State.RESUMED)

                    geminiPipeline?.setCloudEnabled(
                        enabled && isForeground
                    )
                },

                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            CloudConsentSwitch(
                modifier = Modifier.fillMaxWidth()
            )

        }
    }
}
