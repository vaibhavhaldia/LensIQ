package com.lensiq.app.feature.accessibility

import android.os.SystemClock
import android.speech.tts.TextToSpeech
import com.lensiq.app.feature.ocr.OcrFrame
import com.lensiq.app.feature.ocr.OcrFramePipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal sealed interface OcrReadState {

    data object Idle : OcrReadState

    class Pending(
        val sampledAtMs: Long,
        val spokenText: String
    ) : OcrReadState

    data class Message(
        val text: String
    ) : OcrReadState
}

internal fun isFreshOcrSample(
    sampledAtMs: Long
): Boolean {

    val age = SystemClock.elapsedRealtime() -
            sampledAtMs

    return age in 0L until
            OcrFramePipeline.RESULT_TTL_MS
}

internal class OcrReadController {

    private val _state =
        MutableStateFlow<OcrReadState>(OcrReadState.Idle)

    val state = _state.asStateFlow()

    fun request(frame: OcrFrame?) {

        if (_state.value is OcrReadState.Pending) return

        val text = frame?.text?.trim()

        _state.value = when {

            frame == null ||
                    !isFreshOcrSample(frame.sampledAtMs) ->
                OcrReadState.Message(
                    "No fresh text available. Try again."
                )

            text.isNullOrBlank() ->
                OcrReadState.Message(
                    "No text detected."
                )

            else -> {

                val spokenText =
                    "Text from a recent image. $text"

                if (
                    spokenText.length >
                    TextToSpeech.getMaxSpeechInputLength()
                ) {
                    OcrReadState.Message(
                        "Too much text to read at once. " +
                                "Point the camera at a smaller section."
                    )
                } else {
                    OcrReadState.Pending(
                        sampledAtMs = frame.sampledAtMs,
                        spokenText = spokenText
                    )
                }
            }
        }
    }

    fun finish(
        request: OcrReadState.Pending,
        message: String
    ) {
        if (_state.value === request) {
            _state.value = OcrReadState.Message(message)
        }
    }

    fun clear() {
        _state.value = OcrReadState.Idle
    }
}