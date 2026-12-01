package com.lensiq.app.feature.scene

import android.content.Context
import android.util.Log
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ObjectDetectorPipeline {

    private var detector: ObjectDetector? = null

    private val metrics = PipelineMetrics()

    val _detectionState =
        MutableStateFlow<DetectionState>(
            DetectionState.Waiting
        )

    val detectionState: StateFlow<DetectionState> =
        _detectionState.asStateFlow()

    private fun publishState(state: DetectionState) {

        _detectionState.update { current ->

            if (current == DetectionState.Closed) {
                current
            } else {
                state
            }
        }
    }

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
                .setResultListener { result, inputImage ->

                    val latencyMs =
                        SystemClock.uptimeMillis() - result.timestampMs()

                    metrics.recordResult(latencyMs)

                    val objects = result.detections().mapNotNull { detection ->

                        val category = detection.categories().firstOrNull()
                            ?: return@mapNotNull null

                        val box = detection.boundingBox()

                        DetectedObject(
                            label = category.categoryName(),
                            confidence = category.score(),
                            boundingBox = BoundingBox(
                                left = box.left,
                                top = box.top,
                                right = box.right,
                                bottom = box.bottom
                            )
                        )
                    }

                    val frame = DetectionFrame(
                        objects = objects,
                        imageWidth = inputImage.width,
                        imageHeight = inputImage.height,
                        timestampMs = result.timestampMs(),
                        latencyMs = latencyMs
                    )

                    publishState(
                        DetectionState.Ready(frame)
                    )

                    Log.d(
                        "LensIQObject",
                        "Published ${objects.size} objects | " +
                                "Latency: $latencyMs ms"
                    )
                }
                .setErrorListener { error ->

                    Log.e(
                        "LensIQObject",
                        "Inference failed",
                        error
                    )

                    publishState(
                        DetectionState.Error(
                            "Object detection unavailable"
                        )
                    )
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

            Log.e(
                "LensIQObject",
                "Initialization failed",
                e
            )

            publishState(
                DetectionState.Error(
                    "Unable to initialize object detector"
                )
            )
        }
    }

    fun process(imageProxy: ImageProxy) {

        metrics.recordCameraFrame()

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

        val conversionStart =
            SystemClock.elapsedRealtimeNanos()

        val mpImage = imageProxy.toMPImage()

        val conversionMs =
            (SystemClock.elapsedRealtimeNanos() -
                    conversionStart) / 1_000_000.0

        try {
            activeDetector.detectAsync(
                mpImage,
                nowMs
            )
            metrics.recordSubmission(conversionMs)
        } finally {
            mpImage.close()
        }
    }

    fun close() {

        _detectionState.value = DetectionState.Closed

        val activeDetector = detector

        detector = null
        lastSubmissionMs = null

        activeDetector?.close()

        Log.d("LensIQObject", "ObjectDetector closed")
    }
}