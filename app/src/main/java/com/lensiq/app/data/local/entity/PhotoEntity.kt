package com.lensiq.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ImmediateTaggingStatus {
    PENDING,
    COMPLETED,
    FAILED
}

@Entity(
    tableName = "photos",
    indices = [
        Index(value = ["capturedAtEpochMs"])
    ]
)
data class PhotoEntity(

    @PrimaryKey
    val id: String,

    val capturedAtEpochMs: Long,

    val immediateTaggingStatus: ImmediateTaggingStatus =
        ImmediateTaggingStatus.PENDING,

    val cloudConsentSession: String? = null
)