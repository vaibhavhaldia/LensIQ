package com.lensiq.app.feature.scene

import android.util.Log
import androidx.camera.core.ImageProxy

class ObjectDetectorPipeline {

    private var frameCount = 0L

    fun process(imageProxy: ImageProxy) {

        frameCount++

        if (frameCount % 30L == 0L) {
            Log.d(
                "LensIQObject",
                "Object pipeline received frame $frameCount | " +
                        "${imageProxy.width}x${imageProxy.height}"
            )
        }
    }
}