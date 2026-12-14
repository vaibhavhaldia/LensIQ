package com.lensiq.app.feature.tagging.deep

import android.os.SystemClock
import android.util.Log
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoBitmapDecoder
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DeepPhotoProcessor(
    private val storage: PhotoStorage,
    private val repository: PhotoRepository,
    private val tagger: GeminiDeepTagger
) {

    suspend fun process(
        photoId: String,
        allowCloudUpload: Boolean
    ) {

        require(allowCloudUpload) {
            "Cloud photo analysis is not authorized"
        }

        val photo = checkNotNull(
            repository.getCapturedPhoto(photoId)
        )

        val started = repository.beginDeepTagging(
            photoId = photoId,
            modelName = tagger.modelName
        )

        if (!started) return

        val startedAt = SystemClock.elapsedRealtime()

        val tags = try {

            withContext(Dispatchers.IO) {

                val bitmap = PhotoBitmapDecoder.decode(
                    file = storage.fileFor(photo),
                    maxSide = 1280
                )

                try {
                    tagger.tagPhoto(bitmap)
                } finally {
                    bitmap.recycle()
                }
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            repository.markDeepTaggingFailed(photoId)

            Log.e(
                "LensIQDeepTagging",
                "ANALYSIS_FAILED id=$photoId, " +
                        "type=${e.javaClass.simpleName}"
            )

            throw e
        }

        val analysisFinishedAt =
            SystemClock.elapsedRealtime()

        repository.saveDeepTags(
            photoId = photoId,
            modelName = tagger.modelName,
            tags = tags
        )

        val finishedAt = SystemClock.elapsedRealtime()

        Log.i(
            "LensIQDeepTagging",
            "COMPLETED id=$photoId, " +
                    "analysisMs=${analysisFinishedAt - startedAt}, " +
                    "databaseMs=${finishedAt - analysisFinishedAt}, " +
                    "totalMs=${finishedAt - startedAt}"
        )
    }
}