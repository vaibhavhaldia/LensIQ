package com.lensiq.app.feature.scene

import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

class MultiAIFrameAnalyser(
    private val objectDetector: ObjectDetectorPipeline,
    private val geminiSceneAnalyser: GeminiSceneAnalyser
) : ImageAnalysis.Analyzer {

    override fun analyze(imageProxy: ImageProxy) {

        try {

            try {
                objectDetector.process(imageProxy)
            } catch (e: Exception) {
                Log.e("LensIQObject", "Object pipeline failed", e)
            }

            try {
                geminiSceneAnalyser.maybeProcess(imageProxy)
            } catch (e: Exception) {
                Log.e("LensIQGemini", "Gemini pipeline failed", e)
            }

        } finally {
            imageProxy.close()
        }
    }
}