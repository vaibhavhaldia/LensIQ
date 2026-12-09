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
import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.OutputTransform

@androidx.annotation.OptIn(
    markerClass = [TransformExperimental::class]
)
class ObjectDetectorPipeline {

    private val transformFactory =
        ImageProxyTransformFactory().apply {
            setUsingCropRect(true)
            setUsingRotationDegrees(true)
        }

    private val transformLock = Any()

    private val pendingTransforms =
        LinkedHashMap<Long, OutputTransform>()

    private val maxPendingTransforms = 16

    private var detector: ObjectDetector? = null

    private val metrics = PipelineMetrics()

    private val _detectionState =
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

    private fun rememberTransform(
        timestampMs: Long,
        transform: OutputTransform
    ) {
        synchronized(transformLock) {

            pendingTransforms[timestampMs] = transform

            while (
                pendingTransforms.size > maxPendingTransforms
            ) {
                val oldest = pendingTransforms.keys.first()

                pendingTransforms.remove(oldest)
            }
        }
    }

    private fun takeTransform(
        timestampMs: Long
    ): OutputTransform? {
        return synchronized(transformLock) {
            pendingTransforms.remove(timestampMs)
        }
    }

    private val inferenceIntervalMs = 200L

    private var lastSubmissionMs: Long? = null

    private val pipelineId =
        System.identityHashCode(this)


    fun initialize(context: Context) {
        Log.i(
            "LensIQDetectorLifecycle",
            "INIT_START id=$pipelineId"
        )

        if (detector != null) return

        try {
            val startTime = SystemClock.elapsedRealtime()

            val baseOptions = BaseOptions.builder()
                .setModelAssetBuffer(
                    ObjectDetectionModel.getBuffer(context)
                )
                .setDelegate(Delegate.CPU)
                .build()

            val options = ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setScoreThreshold(0.4f)
                .setMaxResults(10)
                .setResultListener { result, inputImage ->

                    val latencyMs =
                        SystemClock.uptimeMillis() - result.timestampMs()

                    val sourceTransform =
                        takeTransform(result.timestampMs())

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
                        latencyMs = latencyMs,
                        sourceTransform = sourceTransform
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

            Log.i(
                "LensIQDetectorLifecycle",
                "INIT_COMPLETE id=$pipelineId"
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

//        val conversionMs =
//            (SystemClock.elapsedRealtimeNanos() -
//                    conversionStart) / 1_000_000.0

        try {

            val sourceTransform =
                transformFactory.getOutputTransform(imageProxy)

            rememberTransform(
                timestampMs = nowMs,
                transform = sourceTransform
            )
            Log.d(
                "LensIQTransform",
                "Buffer=${imageProxy.width}x${imageProxy.height}, " +
                        "crop=${imageProxy.cropRect}, " +
                        "rotation=${imageProxy.imageInfo.rotationDegrees}, " +
                        "input=${mpImage.width}x${mpImage.height}"
            )
            activeDetector.detectAsync(mpImage, nowMs)

            // Keep your existing submission metrics here.
        } catch (e: Exception) {

            takeTransform(nowMs)

            // Keep your existing error handling.
            throw e

        } finally {
            mpImage.close()
        }
    }

    fun close() {

        val startedAt = SystemClock.elapsedRealtime()

        Log.i(
            "LensIQDetectorLifecycle",
            "CLOSE_START id=$pipelineId"
        )

        _detectionState.value = DetectionState.Closed

        val activeDetector = detector

        detector = null
        lastSubmissionMs = null

        try {

            activeDetector?.close()

            Log.i(
                "LensIQDetectorLifecycle",
                "CLOSE_COMPLETE id=$pipelineId, " +
                        "durationMs=${
                            SystemClock.elapsedRealtime() - startedAt
                        }"
            )

        } finally {

            synchronized(transformLock) {
                pendingTransforms.clear()
            }
        }
    }
}