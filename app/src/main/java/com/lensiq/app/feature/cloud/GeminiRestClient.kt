package com.lensiq.app.feature.cloud

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class GeminiRestClient(
    val modelName: String = "gemini-3.5-flash-lite"
) {

    init {
        require(
            modelName.matches(
                Regex("[a-zA-Z0-9._-]+")
            )
        )
    }

    suspend fun generate(
        apiKey: String,
        prompt: String,
        bitmap: Bitmap? = null,
        generationConfig: JSONObject? = null
    ): String = withContext(Dispatchers.IO) {

        require(apiKey.isNotBlank())

        val parts = JSONArray()
            .put(
                JSONObject().put("text", prompt)
            )

        if (bitmap != null) {

            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", encodeBitmap(bitmap))
                )
            )
        }

        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", parts)
                )
            )

        generationConfig?.let {
            body.put("generationConfig", it)
        }

        val endpoint =
            "https://generativelanguage.googleapis.com/" +
                    "v1beta/models/$modelName:generateContent"

        val payload = body.toString()
            .toByteArray(Charsets.UTF_8)

        ensureActive()

        val connection = URL(endpoint)
            .openConnection() as HttpsURLConnection

        try {

            connection.apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                doOutput = true

                setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                setRequestProperty(
                    "x-goog-api-key",
                    apiKey
                )

                setFixedLengthStreamingMode(payload.size)
            }

            connection.outputStream.use {
                it.write(payload)
            }

            val status = connection.responseCode

            if (status !in 200..299) {
                throw GeminiApiException(status)
            }

            val response = connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }

            ensureActive()

            extractText(JSONObject(response))

        } finally {
            connection.disconnect()
        }
    }

    private fun encodeBitmap(bitmap: Bitmap): String {

        val output = ByteArrayOutputStream()

        check(
            bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                85,
                output
            )
        ) {
            "Unable to encode image"
        }

        return Base64.encodeToString(
            output.toByteArray(),
            Base64.NO_WRAP
        )
    }

    private fun extractText(response: JSONObject): String {

        val candidate = response
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?: error("Gemini returned no candidate")

        check(candidate.optString("finishReason") == "STOP") {
            "Gemini response incomplete or blocked"
        }

        val parts = candidate
            .getJSONObject("content")
            .getJSONArray("parts")

        return buildString {

            for (index in 0 until parts.length()) {

                val part = parts.getJSONObject(index)

                if (!part.optBoolean("thought", false)) {
                    append(part.optString("text"))
                }
            }

        }.trim().also {
            check(it.isNotBlank()) {
                "Gemini returned no usable text"
            }
        }
    }

    suspend fun testConnection(apiKey: String): Boolean {

        val response = generate(
            apiKey = apiKey,
            prompt = "Reply with only the word OK."
        )

        return response.isNotBlank()
    }
}