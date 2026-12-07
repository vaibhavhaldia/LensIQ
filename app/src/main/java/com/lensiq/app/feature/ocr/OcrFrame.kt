package com.lensiq.app.feature.ocr

data class OcrBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class OcrLine(
    val text: String,
    val bounds: OcrBounds?
)

data class OcrFrame(
    val text: String,
    val lines: List<OcrLine>,
    val imageWidth: Int,
    val imageHeight: Int,
    val sampledAtMs: Long,
    val receivedAtMs: Long,
    val preparationMs: Long,
    val inferenceLatencyMs: Long
) {
    val latencyMs: Long
        get() = receivedAtMs - sampledAtMs
}