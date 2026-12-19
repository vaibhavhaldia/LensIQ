package com.lensiq.app.feature.cloud

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class GeminiRestClient(val modelName: String = "gemini-3.5-flash-lite") {
    init { require(modelName.matches(Regex("[a-zA-Z0-9._-]+"))) }

    suspend fun generate(
        apiKey: String,
        prompt: String,
        bitmap: Bitmap? = null,
        generationConfig: JSONObject? = null,
        beforeSend: suspend () -> Boolean = { true }
    ): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank())
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (bitmap != null) {
            val output = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output))
            parts.put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP))))
        }
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        generationConfig?.let { body.put("generationConfig", it) }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        check(beforeSend()) { "Cloud authorization changed" }
        ensureActive()
        val raw = awaitBody(http.newCall(request))
        ensureActive()
        val candidate = JSONObject(raw).optJSONArray("candidates")?.optJSONObject(0)
            ?: error("Gemini returned no candidate")
        check(candidate.optString("finishReason") == "STOP") { "Gemini response incomplete or blocked" }
        val answer = candidate.getJSONObject("content").getJSONArray("parts")
        buildString {
            for (i in 0 until answer.length()) {
                val part = answer.getJSONObject(i)
                if (!part.optBoolean("thought", false)) append(part.optString("text"))
            }
        }.trim().also { check(it.isNotBlank()) { "Gemini returned no usable text" } }
    }

    private suspend fun awaitBody(call: Call): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use {
                        if (!it.isSuccessful) throw GeminiApiException(it.code)
                        it.body?.string() ?: error("Empty Gemini response")
                    }
                } catch (e: Exception) { cont.resumeWithException(e); return }
                cont.resume(result)
            }
        })
    }

    suspend fun testConnection(apiKey: String): Boolean =
        generate(apiKey, "Reply with only the word OK.").isNotBlank()

    companion object {
        private val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).build()
    }
}
