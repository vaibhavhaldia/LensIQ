package com.lensiq.app.tagging

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lensiq.app.feature.tagging.deep.DeepTagParser
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeepTagParserTest {

    private val validJson = """
        {
          "scene": "Park",
          "objects": ["Dog", "dog", "Grass"],
          "activities": ["Playing Fetch"],
          "colors": ["Green"],
          "mood": "Playful",
          "timeOfDay": "evening",
          "searchKeywords": ["Dog Outdoors"]
        }
    """.trimIndent()

    @Test
    fun validResponseIsNormalized() {

        val result = DeepTagParser.parse(validJson)

        assertEquals("park", result.scene)
        assertEquals(
            listOf("dog", "grass"),
            result.objects
        )
        assertEquals(
            listOf("playing fetch"),
            result.activities
        )
    }

    @Test
    fun invalidTimeOfDayIsRejected() {

        val invalid = validJson.replace(
            "\"evening\"",
            "\"yesterday\""
        )

        assertTrue(
            runCatching {
                DeepTagParser.parse(invalid)
            }.isFailure
        )
    }

    @Test
    fun invalidObjectTypeIsRejected() {

        val invalid = validJson.replace(
            "[\"Dog\", \"dog\", \"Grass\"]",
            "\"Dog\""
        )

        assertTrue(
            runCatching {
                DeepTagParser.parse(invalid)
            }.isFailure
        )
    }

    @Test
    fun unknownValueIsAccepted() {

        val result = DeepTagParser.parse(
            validJson.replace(
                "\"evening\"",
                "\"unknown\""
            )
        )

        assertEquals("unknown", result.timeOfDay)

        assertFalse(
            "unknown" in result.searchableLabels()
        )
    }
}