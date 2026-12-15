package com.lensiq.app.feature.haptics

enum class HapticType(val priority: Int) {

    LOW_CONFIDENCE(1),
    OBJECT_DETECTED(2),
    PERSON_DETECTED(3),
    TEXT_DETECTED(4),
    PHOTO_CAPTURED(5)
}

data class HapticEvent(
    val type: HapticType,
    val confidence: Float = 0f
)