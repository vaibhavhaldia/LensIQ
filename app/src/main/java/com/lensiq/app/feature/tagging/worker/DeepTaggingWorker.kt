package com.lensiq.app.feature.tagging.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.preferences.CloudConsentStore
import com.lensiq.app.data.preferences.GeminiCredentialStore
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.cloud.GeminiApiException
import com.lensiq.app.feature.photo.PhotoStorage
import com.lensiq.app.feature.tagging.deep.DeepPhotoProcessor
import com.lensiq.app.feature.tagging.deep.GeminiDeepTagger
import kotlinx.coroutines.CancellationException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class DeepTaggingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val photoId = inputData.getString(KEY_PHOTO_ID) ?: return Result.failure()
        val session = inputData.getString(KEY_SESSION) ?: return Result.failure()
        val database = LensIQDatabase.getInstance(applicationContext)
        val dao = database.photoDao()
        val storage = PhotoStorage(applicationContext)
        val repository = PhotoRepository(database, storage)
        val consent = CloudConsentStore(applicationContext)
        val credentials = GeminiCredentialStore(applicationContext)

        suspend fun isAuthorized() = consent.currentSession() == session &&
            dao.getPhoto(photoId)?.cloudConsentSession == session
        suspend fun finish(result: Result): Result {
            dao.clearCloudRequest(photoId, session)
            return result
        }
        Log.i(TAG, "START id=$photoId, attempt=${runAttemptCount + 1}")
        try {
            if (!isAuthorized()) return finish(Result.success())
            // Snapshot a key only for this exact session. Never substitute a newer key.
            val key = credentials.keyForSession(session) ?: return finish(Result.success())
            if (dao.getDeepMetadata(photoId)?.status == DeepTaggingStatus.COMPLETED)
                return finish(Result.success())
            if (runAttemptCount >= MAX_ATTEMPTS) {
                DeepPhotoProcessor.markInterruptedFailed(repository, photoId)
                return finish(Result.failure(workDataOf("reason" to "ATTEMPT_LIMIT")))
            }
            val tagger = GeminiDeepTagger(apiKey = key, isAuthorized = { isAuthorized() })
            val processor = DeepPhotoProcessor(storage, repository, tagger)
            processor.process(photoId, allowCloudUpload = true, isStillAuthorized = { isAuthorized() },
                persistResult = { tags ->
                    var saved = false
                    credentials.withAuthorizedSession(session) {
                        // Do not call currentSession() here: credential mutex is already held.
                        if (dao.getPhoto(photoId)?.cloudConsentSession == session) {
                            repository.saveDeepTags(photoId, tagger.modelName, tags)
                            saved = true
                        }
                    }
                    saved
                })
            if (dao.getDeepMetadata(photoId)?.status == DeepTaggingStatus.COMPLETED) {
                Log.i(TAG, "SUCCESS id=$photoId")
                return finish(Result.success())
            }
            if (!isAuthorized()) return finish(Result.success())
            return finish(Result.failure(workDataOf("reason" to "INCOMPLETE_RESULT")))
        } catch (e: CancellationException) {
            Log.i(TAG, "STOPPED id=$photoId")
            throw e
        } catch (e: Exception) {
            if (!isAuthorized()) return finish(Result.success())
            if (isRetryable(e) && runAttemptCount + 1 < MAX_ATTEMPTS) {
                Log.w(TAG, "RETRY id=$photoId, type=${e.javaClass.simpleName}")
                return Result.retry()
            }
            val reason = if (e is GeminiApiException) "HTTP_${e.statusCode}" else e.javaClass.simpleName
            Log.w(TAG, "FAILED id=$photoId, reason=$reason")
            return finish(Result.failure(workDataOf("reason" to reason)))
        }
    }
    private fun isRetryable(error: Exception): Boolean {
        val causes = generateSequence<Throwable>(error) { it.cause }.take(8).toList()
        causes.filterIsInstance<GeminiApiException>().firstOrNull()?.let { return it.isRetryable }
        return causes.any { it is SocketTimeoutException || it is UnknownHostException || it is ConnectException }
    }
    companion object {
        const val KEY_PHOTO_ID = "photo_id"
        const val KEY_SESSION = "consent_session"
        private const val MAX_ATTEMPTS = 3
        private const val TAG = "LensIQDeepWorker"
    }
}
