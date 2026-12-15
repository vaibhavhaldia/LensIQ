package com.lensiq.app.feature.ocr

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.lensiq.app.feature.scene.toViewportBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.lensiq.app.feature.haptics.OcrHapticSample

class OcrFramePipeline {

    companion object {
        private const val MIN_INTERVAL_MS = 500L
        const val RESULT_TTL_MS = 1_500L

        private const val TAG = "LensIQOCRPipeline"
    }

    private val recognizer = TextRecognition.getClient(
        TextRecognizerOptions.DEFAULT_OPTIONS
    )

    private val lock = Any()

    private var enabled = false
    private var busy = false
    private var closed = false

    private var generation = 0L

    private var lastSubmittedAtMs: Long? = null

    private val _ocrState =
        MutableStateFlow<OcrState>(OcrState.Disabled)

    private val _hapticSamples =
        MutableStateFlow<OcrHapticSample?>(null)

    val hapticSamples =
        _hapticSamples.asStateFlow()

    val hapticTtlMs: Long
        get() = RESULT_TTL_MS

    val ocrState: StateFlow<OcrState> =
        _ocrState.asStateFlow()

    fun setEnabled(value: Boolean) {

        synchronized(lock) {

            if (closed || enabled == value) return

            enabled = value
            generation++
            lastSubmittedAtMs = null

            _hapticSamples.value = null

            _ocrState.value =
                if (value) OcrState.Waiting
                else OcrState.Disabled
        }
    }

    fun trySubmit(image: ImageProxy) {

        val sampledAtMs = SystemClock.elapsedRealtime()

        val hapticSampledAtMs =
            SystemClock.uptimeMillis()

        val requestGeneration = synchronized(lock) {

            if (closed || !enabled || busy) return

            val previous = lastSubmittedAtMs

            if (
                previous != null &&
                sampledAtMs - previous < MIN_INTERVAL_MS
            ) {
                return
            }

            busy = true
            lastSubmittedAtMs = sampledAtMs

            generation
        }

        try {

            val cropped = image.toViewportBitmap()

            val bitmap = rotateBitmap(
                bitmap = cropped,
                degrees = image.imageInfo.rotationDegrees
            )

            val input = InputImage.fromBitmap(bitmap, 0)

            val submittedAtMs =
                SystemClock.elapsedRealtime()

            recognizer.process(input)
                .addOnCompleteListener { task ->

                    val receivedAtMs =
                        SystemClock.elapsedRealtime()

                    val resultState: OcrState = try {

                        if (task.isSuccessful) {

                            val result = task.result

                            val lines = result.textBlocks
                                .flatMap { it.lines }
                                .map { line ->

                                    val bounds =
                                        line.boundingBox?.let {

                                            OcrBounds(
                                                left = it.left,
                                                top = it.top,
                                                right = it.right,
                                                bottom = it.bottom
                                            )
                                        }

                                    OcrLine(
                                        text = line.text,
                                        bounds = bounds
                                    )
                                }

                            val frame = OcrFrame(
                                text = result.text,
                                lines = lines,
                                imageWidth = bitmap.width,
                                imageHeight = bitmap.height,

                                sampledAtMs = sampledAtMs,
                                receivedAtMs = receivedAtMs,

                                preparationMs =
                                    submittedAtMs - sampledAtMs,

                                inferenceLatencyMs =
                                    receivedAtMs - submittedAtMs
                            )

                            Log.i(
                                TAG,
                                "sampledAtMs=$sampledAtMs, " +
                                        "preparationMs=${frame.preparationMs}, " +
                                        "inferenceMs=${frame.inferenceLatencyMs}, " +
                                        "latencyMs=${frame.latencyMs}, " +
                                        "width=${frame.imageWidth}, " +
                                        "height=${frame.imageHeight}, " +
                                        "lines=${lines.size}, " +
                                        "chars=${frame.text.length}"
                            )

                            OcrState.Ready(frame)

                        } else {

                            Log.e(
                                TAG,
                                "OCR failed: " +
                                        task.exception?.javaClass?.simpleName
                            )

                            OcrState.Error("Text recognition failed")
                        }

                    } catch (e: Exception) {

                        Log.e(TAG, "OCR result conversion failed", e)

                        OcrState.Error("Unable to process recognized text")
                    }

                    finishRequest(
                        requestGeneration = requestGeneration,
                        result = resultState,
                        hapticSampledAtMs = hapticSampledAtMs
                    )
                }

        } catch (e: Exception) {

            Log.e(TAG, "OCR submission failed", e)

            finishRequest(
                requestGeneration = requestGeneration,
                result = OcrState.Error(
                    "Unable to prepare OCR image"
                ),
                hapticSampledAtMs = hapticSampledAtMs
            )
        }
    }

    private fun finishRequest(
        requestGeneration: Long,
        result: OcrState,
        hapticSampledAtMs: Long
    ) {

        val releaseRecognizer = synchronized(lock) {

            busy = false

            if (
                !closed &&
                enabled &&
                requestGeneration == generation
            ) {

                val expired = result is OcrState.Ready &&
                        SystemClock.elapsedRealtime() -
                        result.frame.sampledAtMs >= RESULT_TTL_MS

                _ocrState.value =
                    if (expired) OcrState.Waiting
                    else result

                // Publish only validated OCR observations.
                _hapticSamples.value =
                    if (!expired && result is OcrState.Ready) {

                        OcrHapticSample(
                            sampledAtMs = hapticSampledAtMs,
                            hasText = result.frame.text.isNotBlank()
                        )

                    } else {
                        null
                    }

                if (expired) {
                    Log.d(
                        TAG,
                        "Expired OCR result discarded"
                    )
                }
            }

            closed
        }

        if (releaseRecognizer) {
            recognizer.close()
        }
    }

    fun close() {

        val releaseNow = synchronized(lock) {

            if (closed) return

            closed = true
            enabled = false
            generation++

            _hapticSamples.value = null

            _ocrState.value = OcrState.Closed

            !busy
        }

        if (releaseNow) {
            recognizer.close()
        }
    }

    private fun rotateBitmap(
        bitmap: Bitmap,
        degrees: Int
    ): Bitmap {

        if (degrees == 0) return bitmap

        val matrix = Matrix().apply {
            postRotate(degrees.toFloat())
        }

        return Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
    }
}