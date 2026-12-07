package com.lensiq.app.feature.scene

import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.lensiq.app.feature.ocr.OcrFramePipeline

class MultiAIFrameAnalyser(
    private val objectDetectorPipeline: ObjectDetectorPipeline,
    private val geminiFramePipeline: GeminiFramePipeline,
    private val ocrPipeline: OcrFramePipeline
) : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {

        try {

            try {
                objectDetectorPipeline.process(image)
            } catch (e: Exception) {
                Log.e(
                    "LensIQAnalyzer",
                    "MediaPipe processing failed",
                    e
                )
            }

            try {
                geminiFramePipeline.maybeProcess(image)
            } catch (e: Exception) {
                Log.e(
                    "LensIQAnalyzer",
                    "Gemini processing failed",
                    e
                )
            }
            try {
                ocrPipeline.trySubmit(image)
            } catch (e: Exception) {
                Log.e(
                    "LensIQAnalyser",
                    "OCR submission failed",
                    e
                )
            }

        } finally {
            image.close()
        }
    }
}