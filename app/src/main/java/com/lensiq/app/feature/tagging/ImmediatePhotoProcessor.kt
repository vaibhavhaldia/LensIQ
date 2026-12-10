package com.lensiq.app.feature.tagging

import android.os.SystemClock
import android.util.Log
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.CapturedPhoto
import com.lensiq.app.feature.photo.PhotoBitmapDecoder
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object ImmediatePhotoProcessor {

    suspend fun process(
        photo: CapturedPhoto,
        storage: PhotoStorage,
        repository: PhotoRepository,
        tagger: ImmediateTagger
    ) {

        val startedAt = SystemClock.elapsedRealtime()

        val tags = try {

            withContext(Dispatchers.IO) {

                val file = storage.fileFor(photo)

                val bitmap = PhotoBitmapDecoder.decode(
                    file = file,
                    maxSide = 1280
                )

                try {
                    val result = tagger.tagPhoto(bitmap)

                    currentCoroutineContext().ensureActive()

                    result

                } finally {
                    bitmap.recycle()
                }
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(
                "LensIQAutoTagging",
                "INFERENCE_FAILED id=${photo.id}",
                e
            )

            repository.markImmediateTaggingFailed(photo.id)

            return
        }

        val inferenceFinishedAt =
            SystemClock.elapsedRealtime()

        repository.saveImmediateTags(
            photoId = photo.id,
            tags = tags
        )

        val finishedAt = SystemClock.elapsedRealtime()

        Log.i(
            "LensIQAutoTagging",
            "COMPLETED id=${photo.id}, " +
                    "tags=${tags.size}, " +
                    "decodeAndInferenceMs=" +
                    "${inferenceFinishedAt - startedAt}, " +
                    "databaseMs=" +
                    "${finishedAt - inferenceFinishedAt}, " +
                    "totalProcessingMs=" +
                    "${finishedAt - startedAt}, " +
                    "doneElapsedMs=$finishedAt"
        )
    }
}