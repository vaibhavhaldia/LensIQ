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

    private var frameCount = 0L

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
                    Log.d(
                        "LensIQObject",
                        "Detections: ${result.detections().size}"
                    )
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

        if (detector == null) return
        frameCount++

        if (frameCount != 1L && frameCount % 30L != 0L) {
            return
        }

        val startTime = SystemClock.elapsedRealtimeNanos()
        val mpImage = imageProxy.toMPImage()
        val conversionMs =
            (SystemClock.elapsedRealtimeNanos() - startTime) /
                    1_000_000.0

        try {
            Log.d(
                "LensIQObject",
                "Frame: $frameCount | " +
                        "Source: ${imageProxy.width}x${imageProxy.height} | " +
                        "Rotation: ${imageProxy.imageInfo.rotationDegrees} | " +
                        "MPImage: ${mpImage.width}x${mpImage.height} | " +
                        "Conversion: $conversionMs ms"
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