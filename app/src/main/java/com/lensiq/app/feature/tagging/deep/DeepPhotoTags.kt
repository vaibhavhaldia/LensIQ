package com.lensiq.app.feature.tagging.deep

data class DeepPhotoTags(
    val scene: String,
    val objects: List<String>,
    val activities: List<String>,
    val colors: List<String>,
    val mood: String,
    val timeOfDay: String,
    val searchKeywords: List<String>
) {

    fun searchableLabels(): List<String> {

        return (
                listOf(scene, mood, timeOfDay) +
                        objects +
                        activities +
                        colors +
                        searchKeywords
                )
            .filter { it != "unknown" }
            .distinct()
    }

    companion object {

        val allowedTimeOfDay = listOf(
            "morning",
            "afternoon",
            "evening",
            "night",
            "indoor",
            "unknown"
        )
    }
}