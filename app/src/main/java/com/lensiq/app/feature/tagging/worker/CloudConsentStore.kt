package com.lensiq.app.data.preferences

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

private val Context.cloudConsentDataStore by preferencesDataStore(
    name = "cloud_consent"
)

class CloudConsentStore(context: Context) {

    private val store =
        context.applicationContext.cloudConsentDataStore

    private val sessionKey =
        stringPreferencesKey("cloud_consent_session")

    val session: Flow<String?> =
        store.data.map { preferences ->
            preferences[sessionKey]
        }

    val uiSession: Flow<String?> = session.catch { error ->
        if (error is IOException) {
            Log.e("LensIQConsent", "READ_FAILED", error)
            emit(null)
        } else {
            throw error
        }
    }

    suspend fun currentSession(): String? =
        session.first()

    suspend fun setEnabled(enabled: Boolean): String? {

        var revokedSession: String? = null

        store.edit { preferences ->

            val current = preferences[sessionKey]

            if (enabled) {
                if (current == null) {
                    preferences[sessionKey] =
                        UUID.randomUUID().toString()
                }
            } else {
                revokedSession = current
                preferences.remove(sessionKey)
            }
        }

        return revokedSession
    }
}