package com.lensiq.app.feature.tagging.deep

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

object DeepTagParser {

    fun parse(raw: String): DeepPhotoTags {

        require(raw.length <= 16_384) {
            "Response exceeds allowed size"
        }

        val tokener = JSONTokener(raw)

        val json = tokener.nextValue() as? JSONObject
            ?: error("Expected a JSON object")

        require(tokener.nextClean() == '\u0000') {
            "Unexpected trailing content"
        }

        val expectedKeys = setOf(
            "scene",
            "objects",
            "activities",
            "colors",
            "mood",
            "timeOfDay",
            "searchKeywords"
        )

        require(json.keys().asSequence().toSet() == expectedKeys) {
            "Unexpected response fields"
        }

        val scene = readString(json.get("scene"))
        val mood = readString(json.get("mood"))
        val timeOfDay = readString(json.get("timeOfDay"))

        require(scene.none { it.isWhitespace() })
        require(mood.none { it.isWhitespace() })

        require(timeOfDay in DeepPhotoTags.allowedTimeOfDay) {
            "Unsupported timeOfDay"
        }

        return DeepPhotoTags(
            scene = scene,
            objects = readArray(json, "objects", 8),
            activities = readArray(json, "activities", 6),
            colors = readArray(json, "colors", 6),
            mood = mood,
            timeOfDay = timeOfDay,
            searchKeywords = readArray(
                json, "searchKeywords", 10
            )
        )
    }

    private fun readString(value: Any?): String {

        require(value is String) {
            "Expected a string"
        }

        val normalized = value
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")

        require(normalized.isNotBlank())
        require(normalized.length <= 80)
        require(normalized.none { it.isISOControl() })

        return normalized
    }

    private fun readArray(
        json: JSONObject,
        key: String,
        maxItems: Int
    ): List<String> {

        val array = json.get(key) as? JSONArray
            ?: error("$key must be an array")

        require(array.length() <= maxItems) {
            "$key contains too many items"
        }

        return (0 until array.length())
            .map { readString(array.get(it)) }
            .distinct()
    }
}