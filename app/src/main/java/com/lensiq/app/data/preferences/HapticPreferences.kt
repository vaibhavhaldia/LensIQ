package com.lensiq.app.data.preferences

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.hapticDataStore by preferencesDataStore(
    name = "haptic_preferences"
)

class HapticPreferences(context: Context) {

    private val store =
        context.applicationContext.hapticDataStore

    private val enabledKey =
        booleanPreferencesKey("haptics_enabled")

    val enabled: Flow<Boolean?> = store.data
        .map<Preferences, Boolean?> { preferences ->

            preferences[enabledKey] ?: true

        }.catch { error ->

            if (error is IOException) {

                Log.e(
                    "LensIQHapticPrefs",
                    "READ_FAILED",
                    error
                )

                emit(null)

            } else {
                throw error
            }
        }

    suspend fun setEnabled(enabled: Boolean) {

        store.edit { preferences ->

            preferences[enabledKey] = enabled
        }

        Log.i(
            "LensIQHapticPrefs",
            "UPDATED enabled=$enabled"
        )
    }
}