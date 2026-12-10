package com.lensiq.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

enum class TagSource {
    ML_KIT,
    GEMINI
}

@Entity(
    tableName = "photo_tags",

    primaryKeys = [
        "photoId",
        "label",
        "source"
    ],

    foreignKeys = [
        ForeignKey(
            entity = PhotoEntity::class,
            parentColumns = ["id"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],

    indices = [
        Index(value = ["label"])
    ]
)
data class PhotoTagEntity(

    val photoId: String,

    val label: String,

    val source: TagSource,

    val confidence: Float?
)