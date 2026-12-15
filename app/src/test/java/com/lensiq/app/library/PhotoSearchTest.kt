package com.lensiq.app.library

import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity
import com.lensiq.app.data.local.entity.TagSource
import com.lensiq.app.data.local.model.PhotoLibraryEntry
import com.lensiq.app.feature.library.PhotoSearch
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoSearchTest {

    private fun entry(
        id: String,
        vararg labels: String
    ): PhotoLibraryEntry {

        return PhotoLibraryEntry(

            photo = PhotoEntity(
                id = id,
                capturedAtEpochMs = 1000L
            ),

            tags = labels.map { label ->

                PhotoTagEntity(
                    photoId = id,
                    label = label,
                    source = TagSource.GEMINI,
                    confidence = null
                )
            },

            deepMetadata = null
        )
    }

    @Test
    fun normalizesNaturalLanguage() {

        val photos = listOf(
            entry("A", "dog"),
            entry("B", "cat")
        )

        val results = PhotoSearch.search(
            photos,
            "Show me photos of dogs"
        )

        assertEquals(
            listOf("A"),
            results.map { it.photo.id }
        )
    }

    @Test
    fun requiresAllQueryTerms() {

        val photos = listOf(
            entry("A", "dog", "outdoor", "playing"),
            entry("B", "dog", "indoor")
        )

        val results = PhotoSearch.search(
            photos,
            "dogs playing outdoors"
        )

        assertEquals(
            listOf("A"),
            results.map { it.photo.id }
        )
    }

    @Test
    fun avoidsSubstringMatches() {

        val photos = listOf(
            entry("A", "cat"),
            entry("B", "category")
        )

        val results = PhotoSearch.search(
            photos,
            "cat"
        )

        assertEquals(
            listOf("A"),
            results.map { it.photo.id }
        )
    }

    @Test
    fun ranksDirectLabelsHigher() {

        val photos = listOf(
            entry("A", "small dog"),
            entry("B", "dog")
        )

        val results = PhotoSearch.search(
            photos,
            "dog"
        )

        assertEquals(
            listOf("B", "A"),
            results.map { it.photo.id }
        )
    }

    @Test
    fun emptyQueryReturnsLibrary() {

        val photos = listOf(
            entry("A", "dog"),
            entry("B", "cat")
        )

        assertEquals(
            photos,
            PhotoSearch.search(photos, "")
        )
    }

    @Test
    fun unknownIsNotSearchable() {

        val photos = listOf(
            entry("A", "unknown")
        )

        assertEquals(
            0,
            PhotoSearch.search(
                photos,
                "unknown"
            ).size
        )
    }
}