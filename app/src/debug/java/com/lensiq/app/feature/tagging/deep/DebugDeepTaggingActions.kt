package com.lensiq.app.feature.tagging.deep

import android.content.Context
import android.graphics.Bitmap
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.local.entity.PhotoDeepMetadataEntity
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoBitmapDecoder
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.lensiq.app.feature.tagging.worker.PhotoProbeWorker
import java.util.concurrent.TimeUnit

internal data class DebugPhoto(
    val id: String,
    val preview: Bitmap,
    val immediateStatus: String,
    val deepStatus: DeepTaggingStatus?
)

internal suspend fun loadDebugPhoto(
    context: Context,
    photoId: String
): DebugPhoto = withContext(Dispatchers.IO) {

    val storage = PhotoStorage(context)
    val database = LensIQDatabase.getInstance(context)

    val dao = database.photoDao()
    val repository = PhotoRepository(database, storage)

    val entity = checkNotNull(dao.getPhoto(photoId)) {
        "Photo not found: $photoId"
    }

    val photo = checkNotNull(
        repository.getCapturedPhoto(photoId)
    )

    val deepStatus = dao.getDeepMetadata(photoId)?.status

    val preview = PhotoBitmapDecoder.decode(
        file = storage.fileFor(photo),
        maxSide = 640
    )

    DebugPhoto(
        id = photoId,
        preview = preview,
        immediateStatus = entity.immediateTaggingStatus.name,
        deepStatus = deepStatus
    )
}

internal suspend fun runDebugDeepTagging(
    context: Context,
    photoId: String,
    authorized: Boolean
): PhotoDeepMetadataEntity = withContext(Dispatchers.IO) {

    require(authorized) {
        "Cloud upload is not authorized"
    }

    val storage = PhotoStorage(context)
    val database = LensIQDatabase.getInstance(context)

    val repository = PhotoRepository(database, storage)

    val processor = DeepPhotoProcessor(
        storage = storage,
        repository = repository,
        tagger = GeminiDeepTagger()
    )

    withTimeout(90_000L) {
        processor.process(
            photoId = photoId,
            allowCloudUpload = authorized
        )
    }

    val metadata = checkNotNull(
        database.photoDao().getDeepMetadata(photoId)
    )

    check(metadata.status == DeepTaggingStatus.COMPLETED) {
        "Unexpected final status: ${metadata.status}"
    }

    metadata
}

internal fun enqueuePhotoProbe(
    context: Context,
    photoId: String
) {

    val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.UNMETERED)
        .build()

    val request =
        OneTimeWorkRequestBuilder<PhotoProbeWorker>()
            .setInputData(
                workDataOf(
                    PhotoProbeWorker.KEY_PHOTO_ID to photoId
                )
            )
            .setConstraints(constraints)
            .setInitialDelay(15, TimeUnit.SECONDS)
            .addTag("lensiq-photo-probe")
            .build()

    WorkManager.getInstance(context)
        .enqueueUniqueWork(
            "photo-probe-$photoId",
            ExistingWorkPolicy.KEEP,
            request
        )

    Log.i(
        "LensIQPhotoWorker",
        "ENQUEUE_REQUESTED photoId=$photoId, " +
                "requestId=${request.id}"
    )
}