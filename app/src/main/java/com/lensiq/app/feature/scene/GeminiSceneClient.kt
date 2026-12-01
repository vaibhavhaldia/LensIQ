package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content

class GeminiSceneClient {

    private val model = Firebase
        .ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = "gemini-3.5-flash-lite"
        )

    suspend fun describeScene(bitmap: Bitmap): String {

        val prompt = content {
            image(bitmap)

            text(
                """
                Describe this scene in one concise sentence
                for a visually impaired person.
                Prioritize visible objects, spatial relationships
                and relevant activity.
                Be factual and express uncertainty when necessary.
                Do not invent details or claim the area is safe.
                """.trimIndent()
            )
        }

        val response = model.generateContent(prompt)

        return response.text
            ?.takeIf { it.isNotBlank() }
            ?: error("Gemini returned no text")
    }
}