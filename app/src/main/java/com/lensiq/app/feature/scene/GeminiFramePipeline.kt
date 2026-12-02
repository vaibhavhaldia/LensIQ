package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GeminiFramePipeline(
    parentScope: CoroutineScope
) {

    enum class Submission {
        ACCEPTED,
        DISABLED,
        BUSY,
        RATE_LIMITED,
        SNAPSHOT_FAILED,
        NOT_REQUESTED
    }

    private val client by lazy {
        GeminiSceneClient()
    }
    private val session = GeminiRequestSession(parentScope)

    private val lock = Any()

    private val intervalMs = 5000L
    private val timeoutMs = 20_000L

    private var cloudEnabled = false
    private var lastSubmissionMs: Long? = null
    private var requestJob: Job? = null

    private val maxSceneAgeMs = 10_000L

    private var expiryJob: Job? = null

    private val _sceneState =
        MutableStateFlow<SceneDescriptionState>(
            SceneDescriptionState.Disabled
        )

    private var captureRequested = false

    val sceneState: StateFlow<SceneDescriptionState> =
        _sceneState.asStateFlow()

    fun setCloudEnabled(enabled: Boolean) {
        synchronized(lock) {

            val newValue = enabled && session.isActive

            if (cloudEnabled == newValue) {
                return
            }

            cloudEnabled = newValue

            if (cloudEnabled) {

                _sceneState.value =
                    SceneDescriptionState.Waiting

            } else {

                _sceneState.value =
                    SceneDescriptionState.Disabled

                expiryJob?.cancel()
                requestJob?.cancel()
            }
        }
    }

    fun maybeProcess(imageProxy: ImageProxy): Submission {

        return trySubmit(
            rotationDegrees = imageProxy.imageInfo.rotationDegrees
        ) {
            imageProxy.toViewportBitmap()
        }
    }

    fun requestAnalysis() {
        synchronized(lock) {

            if (!cloudEnabled || !session.isActive) {
                return
            }

            if (
                captureRequested ||
                _sceneState.value is SceneDescriptionState.Analysing
            ) {
                return
            }

            captureRequested = true

            expiryJob?.cancel()

            _sceneState.value = SceneDescriptionState.Queued
        }
    }

    internal fun trySubmit(
        rotationDegrees: Int = 0,
        snapshot: () -> Bitmap
    ): Submission = synchronized(lock) {

        if (!cloudEnabled || !session.isActive) {
            return@synchronized Submission.DISABLED
        }

        if (!captureRequested) {
            return@synchronized Submission.NOT_REQUESTED
        }

        if (requestJob?.isCompleted == false) {
            return@synchronized Submission.BUSY
        }

        val now = SystemClock.elapsedRealtime()
        val previous = lastSubmissionMs

        if (previous != null && now - previous < intervalMs) {
            return@synchronized Submission.RATE_LIMITED
        }

        captureRequested = false

        expiryJob?.cancel()

        val bitmap = try {
            snapshot()
        } catch (e: Exception) {

            Log.e("LensIQGemini", "Snapshot failed", e)

            _sceneState.value =
                SceneDescriptionState.Error(
                    "Unable to prepare image"
                )

            return@synchronized Submission.SNAPSHOT_FAILED
        }

        if (!session.isActive) {
            _sceneState.value = SceneDescriptionState.Disabled
            return@synchronized Submission.DISABLED
        }

        lastSubmissionMs = now

        Log.i(
            "LensIQGemini",
            "Accepted: sampledAt=$now, " +
                    "snapshotMs=${SystemClock.elapsedRealtime() - now}"
        )

        _sceneState.value =
            SceneDescriptionState.Analysing(now)

        requestJob = session.launchRequest {
            analyse(bitmap, rotationDegrees, now)
        }

        Submission.ACCEPTED
    }

    private fun publishResult(
        sampledAtMs: Long,
        result: SceneDescriptionState
    ) {
        synchronized(lock) {

            val current = _sceneState.value

            if (
                !cloudEnabled ||
                !session.isActive ||
                current !is SceneDescriptionState.Analysing ||
                current.sampledAtMs != sampledAtMs
            ) {
                return
            }

            if (result is SceneDescriptionState.Ready) {

                val ageMs =
                    SystemClock.elapsedRealtime() - sampledAtMs

                val remainingMs = maxSceneAgeMs - ageMs

                if (remainingMs <= 0L) {
                    Log.w(
                        "LensIQGemini",
                        "Result discarded: ageMs=$ageMs"
                    )
                    _sceneState.value =
                        SceneDescriptionState.Stale(snapshot = result)
                    return
                }

                _sceneState.value = result
                Log.i(
                    "LensIQGemini",
                    "Fresh result: latencyMs=${result.latencyMs}, " +
                            "remainingValidityMs=$remainingMs"
                )

                expiryJob = session.launchRequest {

                    delay(remainingMs)

                    synchronized(lock) {

                        if (
                            cloudEnabled &&
                            _sceneState.value == result
                        ) {
                            _sceneState.value =
                                SceneDescriptionState.Stale(snapshot = result)
                        }
                    }
                }

            } else {
                _sceneState.value = result
            }
        }
    }

    private suspend fun analyse(
        bitmap: Bitmap,
        rotationDegrees: Int,
        submittedAtMs: Long
    ) {
        try {

            val description = withTimeoutOrNull(timeoutMs) {

                withContext(Dispatchers.Default) {

                    val prepared = bitmap.prepareForGemini(
                        rotationDegrees = rotationDegrees
                    )

                    Log.d(
                        "LensIQGemini",
                        "Prepared image: " +
                                "${prepared.width}x${prepared.height}"
                    )

                    ensureActive()

                    client.describeScene(prepared)
                }
            }

            val receivedAtMs = SystemClock.elapsedRealtime()

            if (description == null) {

                publishResult(
                    submittedAtMs,
                    SceneDescriptionState.Error(
                        "Scene analysis timed out"
                    )
                )

                Log.w("LensIQGemini", "Request timed out")

            } else {

                publishResult(
                    submittedAtMs,
                    SceneDescriptionState.Ready(
                        description = description,
                        sampledAtMs = submittedAtMs,
                        receivedAtMs = receivedAtMs
                    )
                )

                Log.i(
                    "LensIQGemini",
                    "Completed in " +
                            "${receivedAtMs - submittedAtMs} ms"
                )
            }

        } catch (e: CancellationException) {

            Log.d("LensIQGemini", "Request cancelled")
            throw e

        } catch (e: Exception) {

            publishResult(
                submittedAtMs,
                SceneDescriptionState.Error(
                    "Unable to analyse scene"
                )
            )

            Log.e("LensIQGemini", "Request failed", e)
        }
    }

    fun close() {
        synchronized(lock) {

            cloudEnabled = false

            _sceneState.value =
                SceneDescriptionState.Disabled

            session.close()
        }
    }
}