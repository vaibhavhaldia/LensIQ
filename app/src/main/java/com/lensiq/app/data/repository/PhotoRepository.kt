package com.lensiq.app.data.repository

import androidx.room.withTransaction
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.entity.ImmediateTaggingStatus
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity
import com.lensiq.app.data.local.entity.TagSource
import com.lensiq.app.feature.photo.CapturedPhoto
import com.lensiq.app.feature.photo.PhotoStorage
import com.lensiq.app.feature.tagging.PhotoTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class PhotoRepository(
    private val database: LensIQDatabase,
    private val storage: PhotoStorage
) {

    private val dao = database.photoDao()

    fun observePhotos() = dao.observePhotos()

    suspend fun registerPublishedPhoto(
        photo: CapturedPhoto
    ) {
        val exists = withContext(Dispatchers.IO) {
            val file = storage.fileFor(photo)
            file.isFile && file.length() > 0L
        }

        check(exists) {
            "Published photo is missing: ${photo.id}"
        }

        dao.insertPhoto(
            PhotoEntity(
                id = photo.id,
                capturedAtEpochMs = photo.capturedAtEpochMs
            )
        )
    }

    suspend fun saveImmediateTags(
        photoId: String,
        tags: List<PhotoTag>
    ) {
        val entities = tags
            .filter {
                it.label.isNotBlank() &&
                        it.confidence in 0f..1f
            }
            .sortedByDescending { it.confidence }
            .map {
                PhotoTagEntity(
                    photoId = photoId,
                    label = it.label.trim()
                        .lowercase(Locale.ROOT),
                    source = TagSource.ML_KIT,
                    confidence = it.confidence
                )
            }
            .distinctBy { it.label }

        database.withTransaction {

            checkNotNull(dao.getPhoto(photoId)) {
                "Photo is not registered: $photoId"
            }

            dao.deleteTags(
                photoId,
                TagSource.ML_KIT
            )

            dao.insertTags(entities)

            dao.updateImmediateStatus(
                photoId,
                ImmediateTaggingStatus.COMPLETED
            )
        }
    }

    suspend fun markImmediateTaggingFailed(
        photoId: String
    ) {
        database.withTransaction {
            val photo = dao.getPhoto(photoId)
                ?: return@withTransaction

            if (photo.immediateTaggingStatus !=
                ImmediateTaggingStatus.COMPLETED
            ) {
                dao.updateImmediateStatus(
                    photoId,
                    ImmediateTaggingStatus.FAILED
                )
            }
        }
    }

    suspend fun nextPendingPhoto(): CapturedPhoto? {

        return dao.nextPendingPhoto()?.let { entity ->

            CapturedPhoto(
                id = entity.id,
                capturedAtEpochMs = entity.capturedAtEpochMs
            )
        }
    }

    suspend fun recoverPublishedPhotos() {

        val photos = withContext(Dispatchers.IO) {
            storage.listPublishedPhotos()
        }

        for (photo in photos) {
            registerPublishedPhoto(photo)
        }
    }
}