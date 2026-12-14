package com.lensiq.app.feature.tagging.worker

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.feature.photo.CapturedPhoto
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhotoProbeWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {

            val photoId = inputData.getString(KEY_PHOTO_ID)
                ?: return@withContext Result.failure()

            val startedAt = SystemClock.elapsedRealtime()

            Log.i(
                TAG,
                "START workId=$id, photoId=$photoId, " +
                        "attempt=$runAttemptCount"
            )

            val database =
                LensIQDatabase.getInstance(applicationContext)

            val entity = database.photoDao().getPhoto(photoId)

            if (entity == null) {
                Log.e(TAG, "PHOTO_NOT_FOUND id=$photoId")

                return@withContext Result.failure(
                    workDataOf("reason" to "PHOTO_NOT_FOUND")
                )
            }

            val photo = CapturedPhoto(
                id = entity.id,
                capturedAtEpochMs = entity.capturedAtEpochMs
            )

            val storage = PhotoStorage(applicationContext)
            val file = storage.fileFor(photo)

            if (!file.isFile || file.length() == 0L) {
                Log.e(TAG, "FILE_NOT_FOUND id=$photoId")

                return@withContext Result.failure(
                    workDataOf("reason" to "FILE_NOT_FOUND")
                )
            }

            val latency =
                SystemClock.elapsedRealtime() - startedAt

            Log.i(
                TAG,
                "SUCCESS photoId=$photoId, " +
                        "fileSize=${file.length()}, " +
                        "latencyMs=$latency"
            )

            Result.success(
                workDataOf("fileSize" to file.length())
            )
        }

    companion object {
        const val KEY_PHOTO_ID = "photo_id"

        private const val TAG = "LensIQPhotoWorker"
    }
}