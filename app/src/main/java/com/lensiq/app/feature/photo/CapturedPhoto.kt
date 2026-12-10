package com.lensiq.app.feature.photo

import java.util.UUID

data class CapturedPhoto(
    val id: String,
    val capturedAtEpochMs: Long
) {

    init {
        require(UUID.fromString(id).toString() == id)
    }

    val fileName: String
        get() = "lensiq-$id.jpg"
}