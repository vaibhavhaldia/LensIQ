package com.lensiq.app.feature.ocr

data class OcrAccuracy(
    val characterEdits: Int,
    val referenceCharacters: Int,
    val wordEdits: Int,
    val referenceWords: Int
) {
    val cer: Double
        get() = characterEdits.toDouble() /
                referenceCharacters

    val wer: Double
        get() = wordEdits.toDouble() /
                referenceWords
}

object OcrAccuracyEvaluator {

    private val whitespace = Regex("\\s+")

    private fun normalize(text: String): String {
        return text.trim()
            .replace(whitespace, " ")
    }

    fun evaluate(
        groundTruth: String,
        prediction: String
    ): OcrAccuracy {

        val reference = normalize(groundTruth)
        val recognized = normalize(prediction)

        require(reference.isNotEmpty()) {
            "Ground truth must not be empty"
        }

        val referenceChars = reference.toList()
        val recognizedChars = recognized.toList()

        val referenceWords = reference.split(" ")

        val recognizedWords =
            if (recognized.isEmpty()) {
                emptyList()
            } else {
                recognized.split(" ")
            }

        return OcrAccuracy(
            characterEdits = editDistance(
                referenceChars,
                recognizedChars
            ),
            referenceCharacters = referenceChars.size,

            wordEdits = editDistance(
                referenceWords,
                recognizedWords
            ),
            referenceWords = referenceWords.size
        )
    }

    private fun <T> editDistance(
        source: List<T>,
        target: List<T>
    ): Int {

        var previous = IntArray(target.size + 1) { it }
        var current = IntArray(target.size + 1)

        for (i in 1..source.size) {

            current[0] = i

            for (j in 1..target.size) {

                val substitutionCost =
                    if (source[i - 1] == target[j - 1]) {
                        0
                    } else {
                        1
                    }

                current[j] = minOf(
                    previous[j] + 1,
                    current[j - 1] + 1,
                    previous[j - 1] + substitutionCost
                )
            }

            val temporary = previous
            previous = current
            current = temporary
        }

        return previous[target.size]
    }
}

internal fun verifyOcrAccuracyEvaluator() {

    val exact = OcrAccuracyEvaluator.evaluate(
        "Reception 204",
        "Reception 204"
    )

    check(exact.characterEdits == 0)
    check(exact.wordEdits == 0)

    val substitution = OcrAccuracyEvaluator.evaluate(
        "Reception 204",
        "Reception 2O4"
    )

    check(substitution.characterEdits == 1)
    check(substitution.wordEdits == 1)
    check(substitution.referenceCharacters == 13)

    val empty = OcrAccuracyEvaluator.evaluate(
        "Reception 204",
        ""
    )

    check(empty.cer == 1.0)
    check(empty.wer == 1.0)

    val whitespace = OcrAccuracyEvaluator.evaluate(
        "Reception\n204",
        "Reception 204"
    )

    check(whitespace.characterEdits == 0)

    println("OCR accuracy evaluator checks passed")
}