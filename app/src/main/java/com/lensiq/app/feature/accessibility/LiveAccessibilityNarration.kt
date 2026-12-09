package com.lensiq.app.feature.accessibility

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lensiq.app.feature.scene.DetectionState
import kotlinx.coroutines.flow.StateFlow
import com.lensiq.app.feature.scene.DetectedObject
import com.lensiq.app.feature.scene.SceneDescriptionState
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private const val DETECTION_TTL_MS = 500L

private const val SCENE_TTL_MS = 10_000L
private const val RECHECK_INTERVAL_MS = 250L

private fun narrationTicks(): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(RECHECK_INTERVAL_MS)
    }
}

private enum class SpeechOwner {
    MEDIA_PIPE,
    GEMINI,
    OCR
}

@Composable
internal fun LiveAccessibilityNarration(
    source: StateFlow<DetectionState>,
    sceneSource: StateFlow<SceneDescriptionState>?,
    ocrReads: OcrReadController,
    lifecycleOwner: LifecycleOwner,
    enabled: Boolean,
    onStatusChange: (String) -> Unit
) {

    if (!enabled) {
        SideEffect {
            onStatusChange("Audio descriptions off")
        }
        return
    }

    val context = LocalContext.current

    var controller by remember(
        context,
        lifecycleOwner,
        source,
        sceneSource,
        ocrReads
    ) {
        mutableStateOf<TtsController?>(null)
    }

    DisposableEffect(
        context,
        lifecycleOwner,
        source,
        sceneSource,
        ocrReads
    ) {

        val instance = TtsController(context)

        controller = instance

        val lifecycle = lifecycleOwner.lifecycle

        val observer = LifecycleEventObserver { _, _ ->

            instance.setForeground(
                lifecycle.currentState
                    .isAtLeast(Lifecycle.State.RESUMED)
            )
        }

        lifecycle.addObserver(observer)

        instance.setForeground(
            lifecycle.currentState
                .isAtLeast(Lifecycle.State.RESUMED)
        )

        onDispose {
            lifecycle.removeObserver(observer)
            instance.close()
        }
    }

    val activeController = controller

    val engineState = if (activeController != null) {
        activeController.state
            .collectAsStateWithLifecycle()
            .value
    } else {
        TtsState.Initializing
    }

    val speechState = if (activeController != null) {
        activeController.speechState
            .collectAsStateWithLifecycle()
            .value
    } else {
        SpeechState.Idle
    }

    val status = narrationStatusText(
        engineState,
        speechState
    )

    SideEffect {
        onStatusChange(status)
    }

    LaunchedEffect(
        activeController,
        source,
        sceneSource,
        ocrReads,
        lifecycleOwner
    ) {

        val tts = activeController
            ?: return@LaunchedEffect

        lifecycleOwner.lifecycle.repeatOnLifecycle(
            Lifecycle.State.RESUMED
        ) {

            val narrator = AccessibilityNarrator(tts)
            val gate = StableDetectionGate()

            val resumedAtUptime = SystemClock.uptimeMillis()
            val resumedAtElapsed = SystemClock.elapsedRealtime()

            var lastProcessedFrameMs: Long? = null

            var stableObjects: List<DetectedObject>? = null

            var lastNarratedSceneMs: Long? = null
            var lastReportedStaleSceneMs: Long? = null

            var speechOwner: SpeechOwner? = null

            val scenes: Flow<SceneDescriptionState> =
                sceneSource ?: flowOf(
                    SceneDescriptionState.Disabled
                )
            val sceneOrReadChanges = combine(
                scenes,
                ocrReads.state
            ) { _, _ ->
                Unit
            }

            combine(
                source,
                sceneOrReadChanges,
                tts.state,
                tts.speechState,
                narrationTicks()
            ) { _, _, _, _, _ ->
                Unit
            }.collect {
                val detection = source.value

                // 1. Maintain fresh, stable local detections.

                if (detection is DetectionState.Ready) {

                    val frame = detection.frame

                    val age = SystemClock.uptimeMillis() -
                            frame.timestampMs

                    if (
                        frame.timestampMs < resumedAtUptime ||
                        age !in 0L until DETECTION_TTL_MS
                    ) {
                        gate.invalidate()
                        stableObjects = null
                        lastProcessedFrameMs = null

                    } else if (
                        frame.timestampMs != lastProcessedFrameMs
                    ) {
                        lastProcessedFrameMs = frame.timestampMs

                        stableObjects = gate.update(
                            detections = frame.objects,
                            timestampMs = frame.timestampMs
                        )
                    }

                } else {
                    gate.invalidate()
                    stableObjects = null
                    lastProcessedFrameMs = null
                }

                // 2. Reconcile playback ownership.

                val pendingRead =
                    ocrReads.state.value as? OcrReadState.Pending

                if (
                    pendingRead != null &&
                    !isFreshOcrSample(pendingRead.sampledAtMs)
                ) {

                    ocrReads.finish(
                        request = pendingRead,
                        message = "Text expired. Tap Read text again."
                    )
                }

                if (!tts.speechState.value.isBusy) {
                    speechOwner = null
                }

                // 3. Determine whether Gemini has priority.

                val scene = sceneSource?.value
                    ?: SceneDescriptionState.Disabled

                val readyScene =
                    scene as? SceneDescriptionState.Ready

                val sceneAge = readyScene?.let {
                    SystemClock.elapsedRealtime() -
                            it.sampledAtMs
                }

                val observedScene = when (scene) {

                    is SceneDescriptionState.Ready ->
                        scene

                    is SceneDescriptionState.Stale ->
                        scene.snapshot

                    else -> null
                }

                if (observedScene != null) {

                    val age = SystemClock.elapsedRealtime() -
                            observedScene.sampledAtMs

                    val expired =
                        scene is SceneDescriptionState.Stale ||
                                age >= SCENE_TTL_MS

                    if (
                        expired &&
                        observedScene.sampledAtMs >= resumedAtElapsed &&
                        observedScene.sampledAtMs != lastNarratedSceneMs &&
                        observedScene.sampledAtMs != lastReportedStaleSceneMs
                    ) {

                        Log.i(
                            "LensIQGeminiMetrics",
                            "outcome=EXPIRED_BEFORE_ADMISSION, " +
                                    "sampledAtMs=${observedScene.sampledAtMs}, " +
                                    "cloudMs=${
                                        observedScene.receivedAtMs -
                                                observedScene.sampledAtMs
                                    }, " +
                                    "ageMs=$age, " +
                                    "chars=${observedScene.description.length}"
                        )

                        lastReportedStaleSceneMs =
                            observedScene.sampledAtMs
                    }
                }

                val freshScene = readyScene?.takeIf {

                    sceneAge != null &&
                            sceneAge in 0L until SCENE_TTL_MS &&
                            it.sampledAtMs >= resumedAtElapsed &&
                            it.description.isNotBlank() &&
                            it.sampledAtMs != lastNarratedSceneMs
                }

                val cloudPending =
                    scene == SceneDescriptionState.Queued ||
                            scene is SceneDescriptionState.Analysing

                // 4. Reserve narration for a Gemini request.

                if (cloudPending || freshScene != null) {

                    if (
                        speechOwner == SpeechOwner.MEDIA_PIPE &&
                        tts.stop()
                    ) {
                        speechOwner = null
                    }

                    if (freshScene != null) {

                        val geminiContext = GeminiSpeechContext(
                            sampledAtMs = freshScene.sampledAtMs,
                            receivedAtMs = freshScene.receivedAtMs,
                            descriptionChars = freshScene.description.length
                        )

                        val accepted = narrator.maybeNarrate(
                            sceneDescription =
                                "Recent scene. ${freshScene.description}",
                            detections = null,
                            accessibilityMode = true,
                            repeatSceneDescription = true,
                            geminiContext = geminiContext
                        )

                        if (accepted) {

                            speechOwner = SpeechOwner.GEMINI

                            lastNarratedSceneMs =
                                freshScene.sampledAtMs
                        }
                    }

                    return@collect
                }

                // 5. Evaluate explicit OCR reading.

                val readRequest =
                    ocrReads.state.value as? OcrReadState.Pending

                if (readRequest != null) {

                    // Verify engine eligibility before interrupting speech.
                    val engine = tts.state.value as? TtsState.Ready
                        ?: return@collect

                    if (engine.requiresNetwork != false) {
                        return@collect
                    }

                    // Reject expired observations.
                    if (!isFreshOcrSample(readRequest.sampledAtMs)) {

                        ocrReads.finish(
                            request = readRequest,
                            message = "Text expired. Tap Read text again."
                        )

                        return@collect
                    }

                    // Explicit OCR may interrupt automatic local narration.
                    if (speechOwner == SpeechOwner.MEDIA_PIPE) {

                        if (tts.stop()) {
                            speechOwner = null
                        } else {
                            return@collect
                        }
                    }

                    // Never interrupt Gemini or another active OCR reading.
                    if (tts.speechState.value.isBusy) {
                        return@collect
                    }

                    // Revalidate immediately before speech admission.
                    if (!isFreshOcrSample(readRequest.sampledAtMs)) {

                        ocrReads.finish(
                            request = readRequest,
                            message = "Text expired. Tap Read text again."
                        )

                        return@collect
                    }

                    val accepted = narrator.readText(
                        spokenText = readRequest.spokenText
                    )

                    if (accepted) {

                        speechOwner = SpeechOwner.OCR

                        ocrReads.finish(
                            request = readRequest,
                            message = "Text submitted for reading."
                        )
                    }

                    return@collect
                }


                // 6. Otherwise, evaluate local narration.

                val objects = stableObjects
                    ?: return@collect

                val accepted = narrator.maybeNarrate(
                    sceneDescription = null,
                    detections = objects,
                    accessibilityMode = true
                )

                if (accepted) {
                    speechOwner = SpeechOwner.MEDIA_PIPE
                }
            }
        }
    }
}

private fun narrationStatusText(
    engineState: TtsState,
    speechState: SpeechState
): String {

    return when (engineState) {

        TtsState.Initializing ->
            "Initializing speech engine"

        is TtsState.Unavailable ->
            "Speech unavailable: ${engineState.message}"

        TtsState.Closed ->
            "Speech engine closed"

        is TtsState.Ready -> {

            when {

                engineState.requiresNetwork == true ->
                    "An offline speech voice is required"

                engineState.requiresNetwork == null ->
                    "Speech voice capability is unknown"

                else -> when (speechState) {

                    SpeechState.Idle ->
                        "Audio narration ready"

                    is SpeechState.Queued ->
                        "Preparing narration"

                    is SpeechState.Speaking ->
                        "Speaking"

                    is SpeechState.Completed ->
                        "Narration completed"

                    is SpeechState.Stopped ->
                        "Narration stopped"

                    is SpeechState.Failed ->
                        "Unable to play narration"
                }
            }
        }
    }
}