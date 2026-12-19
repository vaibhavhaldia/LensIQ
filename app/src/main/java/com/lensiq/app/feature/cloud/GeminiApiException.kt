package com.lensiq.app.feature.cloud

import java.io.IOException

class GeminiApiException(
    val statusCode: Int
) : IOException(
    when (statusCode) {
        400 -> "Invalid request or API key"
        401 -> "Gemini authentication failed"
        403 -> "Gemini access denied"
        404 -> "Gemini model unavailable"
        429 -> "Gemini quota or rate limit exceeded"
        500 -> "Gemini server error"
        503 -> "Gemini temporarily unavailable"
        else -> "Gemini request failed: HTTP $statusCode"
    }
) {

    val isRetryable: Boolean
        get() = statusCode in 500..599
}