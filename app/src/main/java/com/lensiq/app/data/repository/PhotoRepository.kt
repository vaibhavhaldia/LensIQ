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

            if (dao.getPhoto(photoId) == null) {
                return@withTransaction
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

        // Remove metadata for photographs whose files
        // no longer exist.

        database.withTransaction {

            for (entity in dao.getAllPhotos()) {

                val photo = CapturedPhoto(
                    id = entity.id,
                    capturedAtEpochMs = entity.capturedAtEpochMs
                )

                val exists = withContext(Dispatchers.IO) {
                    storage.fileFor(photo).exists()
                }

                if (!exists) {

                    dao.deletePhoto(photo.id)
                }
            }
        }

        // Recover published photographs that do not
        // yet have a database record.

        val photos = withContext(Dispatchers.IO) {
            storage.listPublishedPhotos()
        }

        for (photo in photos) {

            insertPublishedIfPresent(
                photo = photo,
                cloudConsentSession = null
            )
        }
    }

    suspend fun beginDeepTagging(
        photoId: String,
        modelName: String
    ): Boolean = database.withTransaction {

        if (dao.getPhoto(photoId) == null) {
            return@withTransaction false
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

            if (dao.getPhoto(photoId) == null) {
                return@withTransaction
            }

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

    private suspend fun insertPublishedIfPresent(
        photo: CapturedPhoto,
        cloudConsentSession: String?
    ): Boolean = database.withTransaction {

        val exists = withContext(Dispatchers.IO) {

            val file = storage.fileFor(photo)

            file.isFile && file.length() > 0L
        }

        if (!exists) {
            return@withTransaction false
        }

        dao.insertPhoto(
            PhotoEntity(
                id = photo.id,
                capturedAtEpochMs = photo.capturedAtEpochMs,
                cloudConsentSession = cloudConsentSession
            )
        )

        true
    }

    suspend fun registerPublishedPhoto(
        photo: CapturedPhoto,
        cloudConsentSession: String? = null
    ) {

        check(
            insertPublishedIfPresent(
                photo,
                cloudConsentSession
            )
        ) {
            "Published photo is missing: ${photo.id}"
        }
    }

    suspend fun deletePhoto(photoId: String) {

        database.withTransaction {

            val entity = dao.getPhoto(photoId)
                ?: return@withTransaction

            val photo = CapturedPhoto(
                id = entity.id,
                capturedAtEpochMs = entity.capturedAtEpochMs
            )

            withContext(Dispatchers.IO) {
                storage.deletePublishedPhoto(photo)
            }

            dao.deletePhoto(photoId)
        }
    }
}