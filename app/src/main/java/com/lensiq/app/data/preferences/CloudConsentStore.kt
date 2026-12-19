package com.lensiq.app.data.preferences

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class CloudConsentStore(context: Context) {

    private val credentials =
        GeminiCredentialStore(context)

    val uiSession = credentials.access
        .map { it.consentSession }
        .onStart {
            try {
                credentials.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fail closed: no cloud authorization.
            }
        }
        .distinctUntilChanged()

    suspend fun currentSession(): String? = try {

        credentials.refresh().consentSession

    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun setEnabled(
        enabled: Boolean,
        expectedCredentialId: String? = null
    ): String? =
        credentials.setConsent(
            enabled,
            expectedCredentialId
        )
}