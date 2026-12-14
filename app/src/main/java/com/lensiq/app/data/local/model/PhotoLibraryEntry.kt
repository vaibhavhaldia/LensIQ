package com.lensiq.app.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity
import com.lensiq.app.data.local.entity.PhotoDeepMetadataEntity

data class PhotoLibraryEntry(

    @Embedded
    val photo: PhotoEntity,

    @Relation(
        parentColumn = "id",
        entityColumn = "photoId"
    )
    val tags: List<PhotoTagEntity>,

    @Relation(
        parentColumn = "id",
        entityColumn = "photoId"
    )
    val deepMetadata: PhotoDeepMetadataEntity?
)