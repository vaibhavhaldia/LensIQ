package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.lensiq.app.data.preferences.GeminiCredentialStore
import com.lensiq.app.feature.cloud.GeminiApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class GeminiFramePipeline(
    parentScope: CoroutineScope,
    private val credentials: GeminiCredentialStore
) {
    enum class Submission { ACCEPTED, DISABLED, BUSY, RATE_LIMITED, SNAPSHOT_FAILED, NOT_REQUESTED }
    private val client by lazy { GeminiSceneClient(credentials) }
    private val session = GeminiRequestSession(parentScope)
    private val lock = Any()
    private val intervalMs = 5_000L
    private val timeoutMs = 20_000L
    private val maxSceneAgeMs = 10_000L
    private var cloudEnabled = false
    private var activeRevision: String? = null
    private var lastSubmissionMs: Long? = null
    private var requestJob: Job? = null
    private var expiryJob: Job? = null
    private var captureRequested = false
    private val _sceneState = MutableStateFlow<SceneDescriptionState>(SceneDescriptionState.Disabled)
    val sceneState: StateFlow<SceneDescriptionState> = _sceneState.asStateFlow()

    init {
        session.launchRequest {
            credentials.access.collect {
                synchronized(lock) {
                    if (cloudEnabled && !authorizedLocked()) disableLocked()
                }
            }
        }
    }

    private fun authorizedLocked() = cloudEnabled && session.isActive &&
        activeRevision != null && activeRevision == credentials.access.value.credentialId

    private fun disableLocked() {
        cloudEnabled = false
        activeRevision = null
        captureRequested = false
        expiryJob?.cancel()
        requestJob?.cancel()
        _sceneState.value = SceneDescriptionState.Disabled
    }

    fun setCloudEnabled(enabled: Boolean) = synchronized(lock) {
        val revision = credentials.access.value.credentialId
        if (!enabled || !session.isActive || revision == null) {
            disableLocked()
            return@synchronized
        }
        if (authorizedLocked()) return@synchronized
        disableLocked()
        activeRevision = revision
        cloudEnabled = true
        _sceneState.value = SceneDescriptionState.Waiting
    }

    fun maybeProcess(imageProxy: ImageProxy): Submission =
        trySubmit(imageProxy.imageInfo.rotationDegrees) { imageProxy.toViewportBitmap() }

    fun requestAnalysis() = synchronized(lock) {
        if (!authorizedLocked()) { disableLocked(); return@synchronized }
        if (captureRequested || _sceneState.value is SceneDescriptionState.Analysing) return@synchronized
        captureRequested = true
        expiryJob?.cancel()
        _sceneState.value = SceneDescriptionState.Queued
    }

    internal fun trySubmit(rotationDegrees: Int = 0, snapshot: () -> Bitmap): Submission = synchronized(lock) {
        val revision = activeRevision
        if (!authorizedLocked() || revision == null) {
            if (cloudEnabled) disableLocked()
            return@synchronized Submission.DISABLED
        }
        if (!captureRequested) return@synchronized Submission.NOT_REQUESTED
        if (requestJob?.isCompleted == false) return@synchronized Submission.BUSY
        val now = SystemClock.elapsedRealtime()
        val previous = lastSubmissionMs
        if (previous != null && now - previous < intervalMs) return@synchronized Submission.RATE_LIMITED
        captureRequested = false
        expiryJob?.cancel()
        val bitmap = try { snapshot() } catch (e: Exception) {
            Log.e("LensIQGemini", "Snapshot failed type=${e.javaClass.simpleName}")
            _sceneState.value = SceneDescriptionState.Error("Unable to prepare image")
            return@synchronized Submission.SNAPSHOT_FAILED
        }
        if (!authorizedLocked()) {
            bitmap.recycle()
            disableLocked()
            return@synchronized Submission.DISABLED
        }
        lastSubmissionMs = now
        _sceneState.value = SceneDescriptionState.Analysing(now)
        requestJob = session.launchRequest { analyse(bitmap, rotationDegrees, now, revision) }
        Submission.ACCEPTED
    }

    private fun publishResult(sampledAtMs: Long, revision: String, result: SceneDescriptionState) {
        synchronized(lock) {
            val current = _sceneState.value
            if (!authorizedLocked() || activeRevision != revision ||
                current !is SceneDescriptionState.Analysing || current.sampledAtMs != sampledAtMs) return
            if (result is SceneDescriptionState.Ready) {
                val remaining = maxSceneAgeMs - (SystemClock.elapsedRealtime() - sampledAtMs)
                if (remaining <= 0L) {
                    _sceneState.value = SceneDescriptionState.Stale(snapshot = result)
                    return
                }
                _sceneState.value = result
                Log.i("LensIQGemini", "Fresh result: latencyMs=${result.latencyMs}, remainingValidityMs=$remaining")
                expiryJob = session.launchRequest {
                    delay(remaining)
                    synchronized(lock) {
                        if (authorizedLocked() && activeRevision == revision && _sceneState.value == result)
                            _sceneState.value = SceneDescriptionState.Stale(snapshot = result)
                    }
                }
            } else _sceneState.value = result
        }
    }

    private suspend fun analyse(bitmap: Bitmap, rotationDegrees: Int, submittedAtMs: Long, revision: String) {
        try {
            val description = withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.Default) {
                    val prepared = bitmap.prepareForGemini(rotationDegrees = rotationDegrees)
                    ensureActive()
                    client.describeScene(prepared, revision)
                }
            }
            val receivedAtMs = SystemClock.elapsedRealtime()
            if (description != null) Log.i("LensIQGemini", "Completed in ${receivedAtMs - submittedAtMs} ms")
            val result = if (description == null) SceneDescriptionState.Error("Scene analysis timed out")
                else SceneDescriptionState.Ready(description = description, sampledAtMs = submittedAtMs,
                    receivedAtMs = receivedAtMs)
            publishResult(submittedAtMs, revision, result)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val message = if (e is GeminiApiException) e.message ?: "Gemini request failed" else "Unable to analyse scene"
            publishResult(submittedAtMs, revision, SceneDescriptionState.Error(message))
            Log.w("LensIQGemini", "Request failed type=${e.javaClass.simpleName}")
        }
    }

    fun close() = synchronized(lock) {
        disableLocked()
        session.close()
    }
}
