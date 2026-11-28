package com.lensiq.app.feature.scene

import android.util.Log
import androidx.camera.core.ImageProxy

class GeminiSceneAnalyser {

    private var frameCount = 0L

    fun maybeProcess(imageProxy: ImageProxy) {

        frameCount++

        if (frameCount % 30L == 0L) {
            Log.d(
                "LensIQGemini",
                "Gemini pipeline received frame $frameCount | " +
                        "${imageProxy.width}x${imageProxy.height}"
            )
        }
    }
}