package com.lensiq.app.feature.library

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.model.PhotoLibraryEntry
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import com.lensiq.app.feature.tagging.worker.DeepTaggingScheduler
import kotlinx.coroutines.NonCancellable

internal sealed interface LibraryState {

    data object Loading : LibraryState

    data object Error : LibraryState

    data class Ready(
        val entries: List<PhotoLibraryEntry>
    ) : LibraryState
}

class PhotoLibraryActivity : ComponentActivity() {

    private val libraryFlow by lazy {

        flow<LibraryState> {

            val repository = withContext(Dispatchers.IO) {

                PhotoRepository(
                    database = LensIQDatabase.getInstance(
                        applicationContext
                    ),
                    storage = PhotoStorage(
                        applicationContext
                    )
                )
            }

            repository.observeLibrary().collect { entries ->

                emit(LibraryState.Ready(entries))
            }

        }.catch { error ->

            if (error is CancellationException) {
                throw error
            }

            Log.e(
                "LensIQLibrary",
                "LIBRARY_LOAD_FAILED",
                error
            )

            emit(LibraryState.Error)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContent {

            MaterialTheme {

                PhotoLibraryScreen(
                    libraryFlow = libraryFlow,

                    onBack = { finish() },

                    onDeletePhoto = { photoId ->

                        withContext(
                            NonCancellable + Dispatchers.IO
                        ) {

                            val repository = PhotoRepository(
                                database = LensIQDatabase.getInstance(
                                    applicationContext
                                ),
                                storage = PhotoStorage(
                                    applicationContext
                                )
                            )

                            repository.deletePhoto(photoId)

                            try {

                                DeepTaggingScheduler(
                                    applicationContext
                                ).cancelPhoto(photoId)

                            } catch (e: Exception) {

                                Log.w(
                                    "LensIQLibrary",
                                    "WORK_CANCEL_FAILED id=$photoId",
                                    e
                                )
                            }

                            Log.i(
                                "LensIQLibrary",
                                "PHOTO_DELETED id=$photoId"
                            )
                        }
                    }
                )
            }
        }
    }
}