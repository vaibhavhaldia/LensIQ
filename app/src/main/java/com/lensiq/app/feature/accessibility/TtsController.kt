package com.lensiq.app.feature.accessibility

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import android.util.Log
import android.speech.tts.UtteranceProgressListener

class TtsController(context: Context) {

    private val handler = Handler(Looper.getMainLooper())

    private var engine: TextToSpeech? = null
    private var closed = false
    private var foreground = false

    private val _state =
        MutableStateFlow<TtsState>(TtsState.Initializing)

    val state: StateFlow<TtsState> =
        _state.asStateFlow()

    private val _speechState =
        MutableStateFlow<SpeechState>(SpeechState.Idle)

    val speechState: StateFlow<SpeechState> =
        _speechState.asStateFlow()

    private var activeUtteranceId: String? = null


    init {
        requireMainThread()
        engine = TextToSpeech(
            context.applicationContext
        ) { result ->
            handler.post {
                handleInitialization(result)
            }
        }
        Log.d(
            "LensIQTTS",
            "Controller created: ${System.identityHashCode(this)}"
        )
    }

    private fun createProgressListener():
            UtteranceProgressListener {

        return object : UtteranceProgressListener() {

            override fun onStart(utteranceId: String) {
                handler.post {

                    if (
                        isCurrentUtterance(utteranceId) &&
                        _speechState.value is SpeechState.Queued
                    ) {
                        _speechState.value =
                            SpeechState.Speaking(utteranceId)

                        Log.d("LensIQTTS", "Started: $utteranceId")
                    }
                }
            }

            override fun onDone(utteranceId: String) {
                handler.post {
                    finishUtterance(
                        utteranceId,
                        SpeechState.Completed(utteranceId)
                    )
                }
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(utteranceId: String) {
                onError(utteranceId, TextToSpeech.ERROR)
            }

            override fun onError(
                utteranceId: String,
                errorCode: Int
            ) {
                handler.post {
                    finishUtterance(
                        utteranceId,
                        SpeechState.Failed(
                            utteranceId,
                            errorCode
                        )
                    )
                }
            }

            override fun onStop(
                utteranceId: String,
                interrupted: Boolean
            ) {
                handler.post {
                    finishUtterance(
                        utteranceId,
                        SpeechState.Stopped(
                            utteranceId,
                            interrupted
                        )
                    )
                }
            }
        }
    }

    private fun isCurrentUtterance(
        utteranceId: String
    ): Boolean {
        return !closed &&
                activeUtteranceId == utteranceId
    }

    private fun finishUtterance(
        utteranceId: String,
        finalState: SpeechState
    ) {
        requireMainThread()

        if (!isCurrentUtterance(utteranceId)) {
            Log.d(
                "LensIQTTS",
                "Ignored obsolete callback: $utteranceId"
            )
            return
        }

        activeUtteranceId = null
        _speechState.value = finalState

        Log.d(
            "LensIQTTS",
            "Final state: $finalState"
        )
    }

    private fun handleInitialization(result: Int) {
        if (closed) return

        val tts = engine ?: return

        if (result != TextToSpeech.SUCCESS) {
            _state.value = TtsState.Unavailable(
                "Speech engine initialization failed"
            )
            return
        }

        val languageResult =
            tts.setLanguage(Locale.ENGLISH)

        if (languageResult < TextToSpeech.LANG_AVAILABLE) {
            _state.value = TtsState.Unavailable(
                "English speech data unavailable"
            )
            return
        }

        val listenerResult =
            tts.setOnUtteranceProgressListener(
                createProgressListener()
            )

        if (listenerResult != TextToSpeech.SUCCESS) {

            _state.value = TtsState.Unavailable(
                "Unable to register speech progress listener"
            )

            return
        }

        val voice = tts.voice

        _state.value = TtsState.Ready(
            voiceName = voice?.name,
            requiresNetwork =
                voice?.isNetworkConnectionRequired
        )
        Log.d(
            "LensIQTTS",
            "Engine ready: ${System.identityHashCode(this)}"
        )
    }

    fun setSpeechRate(rate: Float): Boolean {
        requireMainThread()

        if (
            closed ||
            _state.value !is TtsState.Ready ||
            rate !in 0.5f..2.0f
        ) {
            return false
        }

        val tts = engine ?: return false

        return tts.setSpeechRate(rate) ==
                TextToSpeech.SUCCESS
    }

    fun setForeground(active: Boolean) {
        requireMainThread()

        if (closed) return

        foreground = active

        if (!active) {
            stop()
        }
    }

    fun speak(
        text: String,
        replaceCurrent: Boolean = true
    ): Boolean {

        requireMainThread()

        if (
            closed ||
            !foreground ||
            _state.value !is TtsState.Ready ||
            text.isBlank() ||
            text.length >
            TextToSpeech.getMaxSpeechInputLength()
        ) {
            return false
        }

        if (!replaceCurrent && _speechState.value.isBusy) {
            return false
        }

        val tts = engine ?: return false

        val utteranceId = UUID.randomUUID().toString()

        val result = tts.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )

        if (result != TextToSpeech.SUCCESS) {

            if (activeUtteranceId == null) {
                _speechState.value = SpeechState.Failed(
                    utteranceId,
                    result
                )
            }

            return false
        }

        activeUtteranceId = utteranceId

        _speechState.value =
            SpeechState.Queued(utteranceId)

        Log.d("LensIQTTS", "Queued: $utteranceId")

        return true
    }

    fun stop(): Boolean {

        requireMainThread()

        if (
            closed ||
            _state.value !is TtsState.Ready
        ) {
            return false
        }

        val tts = engine ?: return false

        val stopped =
            tts.stop() == TextToSpeech.SUCCESS

        if (stopped) {

            val utteranceId = activeUtteranceId

            if (utteranceId != null) {
                finishUtterance(
                    utteranceId,
                    SpeechState.Stopped(utteranceId)
                )
            }
        }

        return stopped
    }

    fun close() {

        requireMainThread()

        if (closed) return

        closed = true
        foreground = false

        activeUtteranceId = null
        _speechState.value = SpeechState.Idle

        val tts = engine
        engine = null

        try {
            tts?.stop()
        } finally {
            try {
                tts?.shutdown()
            } finally {
                _state.value = TtsState.Closed
            }
        }
    }

    private fun requireMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "TtsController must be accessed on the main thread"
        }
    }
}