package com.lensiq.app.feature.scene

import android.content.Context
import android.util.Log
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector

class ObjectDetectorPipeline {

    private var detector: ObjectDetector? = null

    private val inferenceIntervalMs = 200L

    private var lastSubmissionMs: Long? = null

    fun initialize(context: Context) {

        if (detector != null) return

        try {
            val startTime = SystemClock.elapsedRealtime()

            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("efficientdet_lite0_int8.tflite")
                .setDelegate(Delegate.CPU)
                .build()

            val options = ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setScoreThreshold(0.5f)
                .setMaxResults(10)
                .setResultListener { result, _ ->

                    val latencyMs =
                        SystemClock.uptimeMillis() - result.timestampMs()

                    Log.d(
                        "LensIQObject",
                        "Result | " +
                                "Timestamp: ${result.timestampMs()} | " +
                                "Objects: ${result.detections().size} | " +
                                "Latency: $latencyMs ms"
                    )

                    result.detections().forEach { detection ->

                        val category = detection.categories().firstOrNull()

                        if (category != null) {

                            Log.d(
                                "LensIQObject",
                                "Label: ${category.categoryName()} | " +
                                        "Score: ${category.score()} | " +
                                        "Box: ${detection.boundingBox()}"
                            )
                        }
                    }
                }
                .setErrorListener { error ->
                    Log.e("LensIQObject", "Inference failed", error)
                }
                .build()

            detector = ObjectDetector.createFromOptions(
                context,
                options
            )

            val elapsed = SystemClock.elapsedRealtime() - startTime

            Log.i(
                "LensIQObject",
                "ObjectDetector initialized in $elapsed ms"
            )

        } catch (e: Exception) {
            Log.e("LensIQObject", "Initialization failed", e)
        }
    }

    fun process(imageProxy: ImageProxy) {

        val activeDetector = detector ?: return
        val nowMs = SystemClock.uptimeMillis()
        val previousMs = lastSubmissionMs

        if (
            previousMs != null &&
            nowMs - previousMs < inferenceIntervalMs
        ) {
            return
        }

        lastSubmissionMs = nowMs
        val mpImage = imageProxy.toMPImage()

        try {
            activeDetector.detectAsync(
                mpImage,
                nowMs
            )
            Log.d(
                "LensIQObject",
                "Submitted frame | Timestamp: $nowMs"
            )
        } finally {
            mpImage.close()
        }
    }

    fun close() {
        detector?.close()
        detector = null

        Log.d("LensIQObject", "ObjectDetector closed")
    }
}