package com.lensiq.app.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity

data class PhotoWithTags(

    @Embedded
    val photo: PhotoEntity,

    @Relation(
        parentColumn = "id",
        entityColumn = "photoId"
    )
    val tags: List<PhotoTagEntity>
)