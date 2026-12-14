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
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.local.entity.PhotoDeepMetadataEntity
import com.lensiq.app.feature.tagging.deep.DeepPhotoTags
import org.json.JSONArray
import com.lensiq.app.data.local.model.PhotoLibraryEntry
import kotlinx.coroutines.flow.Flow

class PhotoRepository(
    private val database: LensIQDatabase,
    private val storage: PhotoStorage
) {

    private val dao = database.photoDao()

    fun observePhotos() = dao.observePhotos()

    fun observeLibrary(): Flow<List<PhotoLibraryEntry>> =
        dao.observeLibrary()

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

    suspend fun beginDeepTagging(
        photoId: String,
        modelName: String
    ): Boolean = database.withTransaction {

        checkNotNull(dao.getPhoto(photoId)) {
            "Photo is not registered"
        }

        val existing = dao.getDeepMetadata(photoId)

        if (existing?.status == DeepTaggingStatus.COMPLETED) {
            return@withTransaction false
        }

        dao.upsertDeepMetadata(
            PhotoDeepMetadataEntity(
                photoId = photoId,
                status = DeepTaggingStatus.PENDING,
                modelName = modelName
            )
        )

        true
    }

    suspend fun saveDeepTags(
        photoId: String,
        modelName: String,
        tags: DeepPhotoTags
    ) {

        val searchableTags = tags.searchableLabels().map {

            PhotoTagEntity(
                photoId = photoId,
                label = it,
                source = TagSource.GEMINI,
                confidence = null
            )
        }

        val metadata = PhotoDeepMetadataEntity(
            photoId = photoId,
            status = DeepTaggingStatus.COMPLETED,
            modelName = modelName,
            scene = tags.scene,
            mood = tags.mood,
            timeOfDay = tags.timeOfDay,
            objectsJson = JSONArray(tags.objects).toString(),
            activitiesJson = JSONArray(tags.activities).toString(),
            colorsJson = JSONArray(tags.colors).toString(),
            searchKeywordsJson =
                JSONArray(tags.searchKeywords).toString(),
            analyzedAtEpochMs = System.currentTimeMillis()
        )

        database.withTransaction {

            val current = checkNotNull(
                dao.getDeepMetadata(photoId)
            )

            check(
                current.status == DeepTaggingStatus.PENDING &&
                        current.modelName == modelName
            )

            dao.deleteTags(
                photoId,
                TagSource.GEMINI
            )

            dao.insertTags(searchableTags)

            dao.upsertDeepMetadata(metadata)
        }
    }

    suspend fun markDeepTaggingFailed(
        photoId: String
    ) {

        dao.updatePendingDeepStatus(
            photoId,
            DeepTaggingStatus.FAILED
        )
    }

    suspend fun getCapturedPhoto(
        photoId: String
    ): CapturedPhoto? {

        return dao.getPhoto(photoId)?.let {

            CapturedPhoto(
                id = it.id,
                capturedAtEpochMs = it.capturedAtEpochMs
            )
        }
    }

    suspend fun registerPublishedPhoto(
        photo: CapturedPhoto,
        cloudConsentSession: String? = null
    ) {

        withContext(Dispatchers.IO) {

            val file = storage.fileFor(photo)

            check(file.isFile && file.length() > 0L) {
                "Published photo is missing"
            }
        }

        dao.insertPhoto(
            PhotoEntity(
                id = photo.id,
                capturedAtEpochMs = photo.capturedAtEpochMs,
                cloudConsentSession = cloudConsentSession
            )
        )
    }
}