package com.lensiq.app.feature.scene

sealed interface SceneDescriptionState {

    data object Disabled : SceneDescriptionState

    data object Waiting : SceneDescriptionState

    data class Analysing(
        val sampledAtMs: Long
    ) : SceneDescriptionState

    data class Ready(
        val description: String,
        val sampledAtMs: Long,
        val receivedAtMs: Long
    ) : SceneDescriptionState {

        val latencyMs: Long
            get() = receivedAtMs - sampledAtMs
    }

    data class Error(
        val message: String
    ) : SceneDescriptionState

    data class Stale(
        val snapshot: Ready
    ) : SceneDescriptionState

    data object Queued : SceneDescriptionState
}