package com.lensiq.app.feature.accessibility

sealed interface SpeechState {

    data object Idle : SpeechState

    data class Queued(
        val utteranceId: String
    ) : SpeechState

    data class Speaking(
        val utteranceId: String
    ) : SpeechState

    data class Completed(
        val utteranceId: String
    ) : SpeechState

    data class Stopped(
        val utteranceId: String,
        val interrupted: Boolean? = null
    ) : SpeechState

    data class Failed(
        val utteranceId: String,
        val errorCode: Int
    ) : SpeechState
}

val SpeechState.isBusy: Boolean
    get() = this is SpeechState.Queued ||
            this is SpeechState.Speaking