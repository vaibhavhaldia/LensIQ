package com.lensiq.app.feature.tagging

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.CapturedPhoto
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.lensiq.app.feature.tagging.worker.DeepTaggingScheduler

class PhotoTaggingPipeline private constructor(
    context: Context
) {

    private val storage = PhotoStorage(context)

    private val repository = PhotoRepository(
        database = LensIQDatabase.getInstance(context),
        storage = storage
    )

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO
    )

    private val wakeups =
        Channel<Unit>(Channel.CONFLATED)

    private val preparationMutex = Mutex()

    private var prepared = false

    private val deepScheduler =
        DeepTaggingScheduler(context.applicationContext)

    init {
        scope.launch {
            consumePendingPhotos()
        }
    }

    suspend fun prepare() {

        preparationMutex.withLock {

            if (!prepared) {

                repository.recoverPublishedPhotos()

                scope.launch {

                    try {

                        deepScheduler.recoverAuthorizedWork()

                    } catch (e: CancellationException) {
                        throw e

                    } catch (e: Exception) {

                        Log.e(
                            "LensIQTagging",
                            "DEEP_RECOVERY_FAILED",
                            e
                        )
                    }
                }

                prepared = true
            }
        }

        wakeups.trySend(Unit)
    }

    fun onPhotoPublished(
        photo: CapturedPhoto,
        shutterElapsedMs: Long,
        cloudConsentSession: String? = null,
        onRegistered: (Boolean) -> Unit
    ) {

        scope.launch {

            val registered = try {

                val startedAt =
                    SystemClock.elapsedRealtime()

                repository.registerPublishedPhoto(
                    photo = photo,
                    cloudConsentSession = cloudConsentSession
                )

                val finishedAt =
                    SystemClock.elapsedRealtime()

                Log.i(
                    "LensIQAutoTagging",
                    "REGISTERED id=${photo.id}, " +
                            "databaseMs=${finishedAt - startedAt}, " +
                            "shutterElapsedMs=$shutterElapsedMs, " +
                            "captureToRegisteredMs=" +
                            "${finishedAt - shutterElapsedMs}"
                )

                wakeups.trySend(Unit)

                if (cloudConsentSession != null) {

                    scope.launch {

                        try {

                            deepScheduler.enqueueIfAuthorized(photo.id)

                        } catch (e: CancellationException) {
                            throw e

                        } catch (e: Exception) {

                            Log.e(
                                "LensIQTagging",
                                "DEEP_ENQUEUE_FAILED id=${photo.id}",
                                e
                            )
                        }
                    }
                }

                true

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                Log.e(
                    "LensIQAutoTagging",
                    "REGISTRATION_FAILED id=${photo.id}",
                    e
                )

                false
            }

            onRegistered(registered)
        }
    }

    private suspend fun consumePendingPhotos() {

        var tagger: ImmediateTagger? = null

        try {

            for (signal in wakeups) {

                try {

                    while (true) {

                        val photo =
                            repository.nextPendingPhoto()
                                ?: break

                        val activeTagger = tagger
                            ?: ImmediateTagger().also {
                                tagger = it
                            }

                        ImmediatePhotoProcessor.process(
                            photo = photo,
                            storage = storage,
                            repository = repository,
                            tagger = activeTagger
                        )
                    }

                } catch (e: CancellationException) {

                    throw e

                } catch (e: Exception) {

                    Log.e(
                        "LensIQAutoTagging",
                        "Pending queue processing interrupted",
                        e
                    )
                }
            }

        } finally {
            tagger?.close()
        }
    }

    companion object {

        @Volatile
        private var instance: PhotoTaggingPipeline? = null

        fun getInstance(
            context: Context
        ): PhotoTaggingPipeline {

            return instance ?: synchronized(this) {

                instance ?: PhotoTaggingPipeline(
                    context.applicationContext
                ).also {
                    instance = it
                }
            }
        }
    }
}