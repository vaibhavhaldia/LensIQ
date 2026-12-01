package com.lensiq.app.feature.scene

import android.os.SystemClock
import android.util.Log
import kotlin.math.ceil

class PipelineMetrics {

    private var windowStartMs: Long? = null

    private var cameraFrames = 0
    private var submittedFrames = 0

    private val conversionTimes = mutableListOf<Double>()
    private val resultLatencies = mutableListOf<Long>()

    @Synchronized
    fun recordCameraFrame() {

        val now = SystemClock.uptimeMillis()

        val start = windowStartMs ?: now.also {
            windowStartMs = it
        }

        val elapsed = now - start

        if (elapsed >= 10_000L) {
            report(elapsed)
            reset(now)
        }

        cameraFrames++
    }

    @Synchronized
    fun recordSubmission(conversionMs: Double) {
        submittedFrames++
        conversionTimes.add(conversionMs)
    }

    @Synchronized
    fun recordResult(latencyMs: Long) {
        resultLatencies.add(latencyMs)
    }

    private fun report(elapsedMs: Long) {

        val seconds = elapsedMs / 1000.0

        val sorted = resultLatencies.sorted()

        val p95 = if (sorted.isEmpty()) {
            null
        } else {
            sorted[ceil(sorted.size * 0.95).toInt() - 1]
        }

        Log.i(
            "LensIQMetrics",
            "Window: ${seconds}s | " +
                    "Camera FPS: ${cameraFrames / seconds} | " +
                    "Submission FPS: ${submittedFrames / seconds} | " +
                    "Result FPS: ${sorted.size / seconds} | " +
                    "Avg conversion: ${conversionTimes.average()} ms | " +
                    "Avg latency: ${sorted.average()} ms | " +
                    "P95: $p95 ms | " +
                    "Max: ${sorted.lastOrNull()} ms"
        )
    }

    private fun reset(now: Long) {
        windowStartMs = now
        cameraFrames = 0
        submittedFrames = 0
        conversionTimes.clear()
        resultLatencies.clear()
    }
}