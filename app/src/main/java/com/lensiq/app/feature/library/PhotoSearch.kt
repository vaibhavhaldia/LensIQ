package com.lensiq.app.feature.library

import com.lensiq.app.data.local.model.PhotoLibraryEntry
import java.util.Locale

object PhotoSearch {

    private val wordPattern =
        Regex("""[\p{L}\p{N}]+""")

    private val stopWords = setOf(
        "a", "an", "the", "of", "with",
        "in", "on", "at", "to", "me",
        "show", "find", "get", "my",
        "photo", "photos", "picture", "pictures",
        "image", "images", "and", "all", "for"
    )

    private val aliases = mapOf(
        "dogs" to "dog",
        "cats" to "cat",
        "cars" to "car",
        "trees" to "tree",
        "flowers" to "flower",
        "birds" to "bird",
        "people" to "person",
        "persons" to "person",
        "outdoors" to "outdoor",
        "outside" to "outdoor",
        "indoors" to "indoor",
        "inside" to "indoor",
        "playing" to "play",
        "played" to "play",
        "plays" to "play",
        "cooking" to "cook",
        "cooked" to "cook",
        "cooks" to "cook",
        "running" to "run",
        "walking" to "walk",
        "swimming" to "swim"
    )

    private fun tokenize(text: String): List<String> {

        return wordPattern
            .findAll(text.lowercase(Locale.ROOT))
            .map { it.value }
            .filterNot { it in stopWords }
            .map { aliases[it] ?: it }
            .toList()
    }

    fun search(
        entries: List<PhotoLibraryEntry>,
        query: String
    ): List<PhotoLibraryEntry> {

        val terms = tokenize(query).distinct()

        if (terms.isEmpty()) return entries

        val scored = entries.mapNotNull { entry ->

            val labels = entry.tags
                .map { tokenize(it.label) }
                .filter {
                    it.isNotEmpty() &&
                            it != listOf("unknown")
                }
                .distinct()

            var score = 0

            for (term in terms) {

                val strength = labels.maxOfOrNull { words ->

                    when {
                        words == listOf(term) -> 3
                        term in words -> 1
                        else -> 0
                    }

                } ?: 0

                // Require every meaningful query term.
                if (strength == 0) {
                    return@mapNotNull null
                }

                score += strength
            }

            // Reward an exact multiword label.
            if (
                terms.size > 1 &&
                labels.any { it == terms }
            ) {
                score += 3
            }

            entry to score
        }

        return scored.sortedWith(
            compareByDescending<
                    Pair<PhotoLibraryEntry, Int>
                    > { it.second }
                .thenByDescending {
                    it.first.photo.capturedAtEpochMs
                }
                .thenByDescending {
                    it.first.photo.id
                }
        ).map { it.first }
    }
}