package com.lensiq.app.feature.tagging.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.preferences.CloudConsentStore
import java.util.concurrent.TimeUnit

class DeepTaggingScheduler(context: Context) {

    private val appContext = context.applicationContext

    private val workManager =
        WorkManager.getInstance(appContext)

    private val dao =
        LensIQDatabase.getInstance(appContext).photoDao()

    private val consent = CloudConsentStore(appContext)

    suspend fun enqueueIfAuthorized(photoId: String) {

        val session = consent.currentSession() ?: return

        val photo = dao.getPhoto(photoId) ?: return

        if (photo.cloudConsentSession != session) return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .build()

        val request =
            OneTimeWorkRequestBuilder<DeepTaggingWorker>()
                .setInputData(
                    workDataOf(
                        DeepTaggingWorker.KEY_PHOTO_ID to photoId,
                        DeepTaggingWorker.KEY_SESSION to session
                    )
                )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .addTag(TAG_ALL)
                .addTag(sessionTag(session))
                .build()

        workManager.enqueueUniqueWork(
            workName(photoId),
            ExistingWorkPolicy.KEEP,
            request
        ).await()

        Log.i(
            TAG,
            "ENQUEUE_PROCESSED id=$photoId"
        )
    }

    suspend fun recoverAuthorizedWork() {

        val session = consent.currentSession() ?: return

        val photoIds =
            dao.getAuthorizedCloudPhotoIds(session)

        for (photoId in photoIds) {
            enqueueIfAuthorized(photoId)
        }

        Log.i(
            TAG,
            "RECOVERY_SCAN candidates=${photoIds.size}"
        )
    }

    suspend fun revokeSession(session: String) {

        workManager.cancelAllWorkByTag(
            sessionTag(session)
        ).await()

        dao.clearCloudSession(session)

        Log.i(TAG, "SESSION_REVOKED")
    }

    private fun workName(photoId: String): String =
        "lensiq-deep-$photoId"

    private fun sessionTag(session: String): String =
        "lensiq-cloud-session-$session"

    companion object {

        private const val TAG = "LensIQDeepScheduler"

        const val TAG_ALL = "lensiq-deep-tagging"
    }

    suspend fun cancelPhoto(photoId: String) {

        workManager.cancelUniqueWork(
            workName(photoId)
        ).await()

        Log.i(
            TAG,
            "PHOTO_WORK_CANCELLED id=$photoId"
        )
    }
}