package com.lensiq.app.feature.ocr

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class OcrClient {

    private val recognizer = TextRecognition.getClient(
        TextRecognizerOptions.DEFAULT_OPTIONS
    )

    private var closed = false
    private var busy = false

    fun recognize(
        bitmap: Bitmap,
        onSuccess: (Text, Long) -> Unit,
        onFailure: (Exception) -> Unit
    ) {

        if (closed || busy) return

        busy = true

        try {
            val image = InputImage.fromBitmap(bitmap, 0)

            val startedAtMs = SystemClock.elapsedRealtime()

            recognizer.process(image)
                .addOnCompleteListener { task ->

                    val latencyMs =
                        SystemClock.elapsedRealtime() -
                                startedAtMs

                    busy = false

                    if (closed) {
                        recognizer.close()
                        return@addOnCompleteListener
                    }

                    if (task.isSuccessful) {

                        val result = task.result

                        Log.i(
                            "LensIQOCR",
                            "Recognition completed in $latencyMs ms"
                        )

                        onSuccess(result, latencyMs)

                    } else {

                        val error = task.exception
                            ?: IllegalStateException(
                                "OCR task did not complete"
                            )

                        Log.e("LensIQOCR", "Recognition failed", error)

                        onFailure(error)
                    }
                }

        } catch (e: Exception) {

            busy = false

            Log.e("LensIQOCR", "Submission failed", e)

            onFailure(e)
        }
    }

    fun close() {

        if (closed) return

        closed = true

        if (!busy) {
            recognizer.close()
        }
    }
}