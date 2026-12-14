package com.lensiq.app.feature.tagging.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.preferences.CloudConsentStore
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoStorage
import com.lensiq.app.feature.tagging.deep.DeepPhotoProcessor
import com.lensiq.app.feature.tagging.deep.GeminiDeepTagger
import kotlinx.coroutines.CancellationException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class DeepTaggingWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {

        val photoId = inputData.getString(KEY_PHOTO_ID)
            ?: return Result.failure()

        val session = inputData.getString(KEY_SESSION)
            ?: return Result.failure()

        val database =
            LensIQDatabase.getInstance(applicationContext)

        val dao = database.photoDao()

        val storage = PhotoStorage(applicationContext)

        val repository = PhotoRepository(database, storage)

        val consent = CloudConsentStore(applicationContext)

        suspend fun isAuthorized(): Boolean {

            return consent.currentSession() == session &&
                    dao.getPhoto(photoId)?.cloudConsentSession == session
        }

        suspend fun finish(result: Result): Result {

            dao.clearCloudRequest(photoId, session)

            return result
        }

        Log.i(
            TAG,
            "START id=$photoId, attempt=${runAttemptCount + 1}"
        )

        try {

            if (!isAuthorized()) {

                Log.i(TAG, "SKIPPED_UNAUTHORIZED id=$photoId")

                return finish(Result.success())
            }

            if (
                dao.getDeepMetadata(photoId)?.status ==
                DeepTaggingStatus.COMPLETED
            ) {
                Log.i(TAG, "SKIPPED_COMPLETED id=$photoId")

                return finish(Result.success())
            }

            if (runAttemptCount >= MAX_ATTEMPTS) {

                DeepPhotoProcessor.markInterruptedFailed(
                    repository,
                    photoId
                )

                return finish(
                    Result.failure(
                        workDataOf("reason" to "ATTEMPT_LIMIT")
                    )
                )
            }

            val processor = DeepPhotoProcessor(
                storage = storage,
                repository = repository,
                tagger = GeminiDeepTagger()
            )

            processor.process(
                photoId = photoId,
                allowCloudUpload = true,
                isStillAuthorized = { isAuthorized() }
            )

            if (
                dao.getDeepMetadata(photoId)?.status ==
                DeepTaggingStatus.COMPLETED
            ) {
                Log.i(TAG, "SUCCESS id=$photoId")

                return finish(Result.success())
            }

            if (!isAuthorized()) {
                Log.i(TAG, "SKIPPED_REVOKED id=$photoId")
                return finish(Result.success())
            }

            return finish(
                Result.failure(
                    workDataOf("reason" to "INCOMPLETE_RESULT")
                )
            )

        } catch (e: CancellationException) {

            Log.i(TAG, "STOPPED id=$photoId")

            throw e

        } catch (e: Exception) {

            val retryable = isRetryable(e)

            val attemptsRemaining =
                runAttemptCount + 1 < MAX_ATTEMPTS

            if (retryable && attemptsRemaining) {

                Log.w(
                    TAG,
                    "RETRY id=$photoId, " +
                            "type=${e.javaClass.simpleName}"
                )

                return Result.retry()
            }

            Log.e(
                TAG,
                "FAILED id=$photoId, " +
                        "type=${e.javaClass.simpleName}"
            )

            return finish(
                Result.failure(
                    workDataOf(
                        "reason" to e.javaClass.simpleName
                    )
                )
            )
        }
    }

    private fun isRetryable(error: Exception): Boolean {

        val causes = generateSequence<Throwable>(error) {
            it.cause
        }.take(8).toList()

        // Never blindly retry a generic Firebase server rejection.
        if (causes.any { it is ServerException }) {
            return false
        }

        return causes.any {
            it is SocketTimeoutException ||
                    it is UnknownHostException ||
                    it is ConnectException ||
                    it is RequestTimeoutException
        }
    }

    companion object {

        const val KEY_PHOTO_ID = "photo_id"
        const val KEY_SESSION = "consent_session"

        private const val MAX_ATTEMPTS = 3

        private const val TAG = "LensIQDeepWorker"
    }
}