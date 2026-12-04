package com.lensiq.app.feature.accessibility

sealed interface TtsState {

    data object Initializing : TtsState

    data class Ready(
        val voiceName: String?,
        val requiresNetwork: Boolean?
    ) : TtsState

    data class Unavailable(
        val message: String
    ) : TtsState

    data object Closed : TtsState
}