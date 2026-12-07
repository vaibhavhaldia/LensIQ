package com.lensiq.app.feature.ocr

sealed interface OcrState {

    data object Disabled : OcrState

    data object Waiting : OcrState

    data class Ready(
        val frame: OcrFrame
    ) : OcrState

    data class Error(
        val message: String
    ) : OcrState

    data object Closed : OcrState
}