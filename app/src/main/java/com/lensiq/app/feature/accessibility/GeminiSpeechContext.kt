package com.lensiq.app.feature.accessibility

data class GeminiSpeechContext(
    val sampledAtMs: Long,
    val receivedAtMs: Long,
    val descriptionChars: Int
)