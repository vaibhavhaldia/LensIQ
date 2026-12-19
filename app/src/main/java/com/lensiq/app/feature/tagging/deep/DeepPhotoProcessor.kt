package com.lensiq.app.feature.tagging.deep

import android.os.SystemClock
import android.util.Log
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoBitmapDecoder
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.SocketTimeoutException

class DeepPhotoProcessor(
    private val storage: PhotoStorage,
    private val repository: PhotoRepository,
    private val tagger: GeminiDeepTagger
) {

    suspend fun process(
        photoId: String,
        allowCloudUpload: Boolean,
        isStillAuthorized: suspend () -> Boolean = {
            allowCloudUpload
        }
    ) {

        require(allowCloudUpload) {
            "Cloud upload is not authorized"
        }

        processingMutex.withLock {

            if (!isStillAuthorized()) return@withLock

            val photo = checkNotNull(
                repository.getCapturedPhoto(photoId)
            ) {
                "Photo not found"
            }

            val shouldProcess = repository.beginDeepTagging(
                photoId = photoId,
                modelName = tagger.modelName
            )

            if (!shouldProcess) return@withLock

            val startedAt = SystemClock.elapsedRealtime()

            val tags = try {

                withContext(Dispatchers.IO) {

                    val bitmap = PhotoBitmapDecoder.decode(
                        file = storage.fileFor(photo),
                        maxSide = 1280
                    )

                    try {

                        // Recheck authorization just before Gemini.
                        if (
                            !isStillAuthorized() ||
                            repository.getCapturedPhoto(photoId) == null
                        ) {
                            return@withContext null
                        }

                        currentCoroutineContext().ensureActive()

                        withTimeoutOrNull(90_000L) {
                            tagger.tagPhoto(bitmap)
                        } ?: throw SocketTimeoutException(
                            "Gemini request timed out"
                        )

                    } finally {
                        bitmap.recycle()
                    }
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                repository.markDeepTaggingFailed(photoId)

                Log.e(
                    TAG,
                    "ANALYSIS_FAILED id=$photoId, " +
                            "type=${e.javaClass.simpleName}"
                )

                throw e
            }

            if (tags == null) {
                repository.markDeepTaggingFailed(photoId)
                return@withLock
            }

            currentCoroutineContext().ensureActive()

            val analysisFinished =
                SystemClock.elapsedRealtime()

            repository.saveDeepTags(
                photoId = photoId,
                modelName = tagger.modelName,
                tags = tags
            )

            val finished = SystemClock.elapsedRealtime()

            Log.i(
                TAG,
                "COMPLETED id=$photoId, " +
                        "analysisMs=${analysisFinished - startedAt}, " +
                        "databaseMs=${finished - analysisFinished}, " +
                        "totalMs=${finished - startedAt}"
            )
        }
    }

    companion object {

        private const val TAG = "LensIQDeepTagging"

        private val processingMutex = Mutex()

        internal suspend fun markInterruptedFailed(
            repository: PhotoRepository,
            photoId: String
        ) {
            processingMutex.withLock {
                repository.markDeepTaggingFailed(photoId)
            }
        }
    }
}