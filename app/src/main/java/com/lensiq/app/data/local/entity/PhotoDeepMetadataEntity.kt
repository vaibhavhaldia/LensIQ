package com.lensiq.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

enum class DeepTaggingStatus {
    PENDING,
    COMPLETED,
    FAILED
}

@Entity(
    tableName = "photo_deep_metadata",
    foreignKeys = [
        ForeignKey(
            entity = PhotoEntity::class,
            parentColumns = ["id"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PhotoDeepMetadataEntity(

    @PrimaryKey
    val photoId: String,

    val status: DeepTaggingStatus,

    val modelName: String,

    val scene: String? = null,

    val mood: String? = null,

    val timeOfDay: String? = null,

    val objectsJson: String? = null,

    val activitiesJson: String? = null,

    val colorsJson: String? = null,

    val searchKeywordsJson: String? = null,

    val analyzedAtEpochMs: Long? = null
)