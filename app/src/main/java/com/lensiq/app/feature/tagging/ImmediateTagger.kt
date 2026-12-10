package com.lensiq.app.feature.tagging

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.Closeable
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class ImmediateTagger(
    confidenceThreshold: Float = 0.75f
) : Closeable {

    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder()
            .setConfidenceThreshold(confidenceThreshold)
            .build()
    )

    suspend fun tagPhoto(bitmap: Bitmap): List<PhotoTag> =
        suspendCoroutine { continuation ->

            val startedAt = SystemClock.elapsedRealtime()

            val image = InputImage.fromBitmap(bitmap, 0)

            labeler.process(image)
                .addOnCompleteListener { task ->

                    if (task.isSuccessful) {

                        val tags = task.result
                            .map { label ->
                                PhotoTag(
                                    label = label.text
                                        .trim()
                                        .lowercase(Locale.ROOT),
                                    confidence = label.confidence
                                )
                            }
                            .filter { it.label.isNotBlank() }
                            .sortedByDescending { it.confidence }
                            .distinctBy { it.label }

                        val elapsed =
                            SystemClock.elapsedRealtime() -
                                    startedAt

                        Log.i(
                            "LensIQTagging",
                            "Tags=${tags.size}, latencyMs=$elapsed"
                        )

                        continuation.resume(tags)

                    } else {

                        val error = task.exception
                            ?: IllegalStateException(
                                "Image labeling did not complete"
                            )

                        continuation.resumeWithException(error)
                    }
                }
        }

    override fun close() {
        labeler.close()
    }
}