package com.lensiq.app.feature.library

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.local.model.PhotoLibraryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoLibraryScreen(
    libraryFlow: Flow<LibraryState>,
    onBack: () -> Unit,
    onDeletePhoto: suspend (String) -> Unit
) {

    val state by libraryFlow.collectAsStateWithLifecycle(
        initialValue = LibraryState.Loading
    )

    var query by rememberSaveable {
        mutableStateOf("")
    }

    var filter by rememberSaveable {
        mutableStateOf("All")
    }

    var selectedPhotoId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    val deletionScope = rememberCoroutineScope()

    var deletingPhotoId by remember {
        mutableStateOf<String?>(null)
    }

    var deletionError by remember {
        mutableStateOf<String?>(null)
    }

    val entries =
        (state as? LibraryState.Ready)
            ?.entries.orEmpty()

    val results by produceState<List<PhotoLibraryEntry>?>(
        null,
        entries,
        query,
        filter
    ) {

        value = null

        val searchQuery = query
        val activeFilter = filter

        try {

            value = withContext(Dispatchers.Default) {

                Log.i(
                    "LensIQSearch",
                    "SEARCH_STARTED librarySize=${entries.size}, " +
                            "queryLength=${searchQuery.length}"
                )

                val startedAt =
                    SystemClock.elapsedRealtimeNanos()

                val filtered = when (activeFilter) {

                    "AI enriched" -> entries.filter {
                        it.deepMetadata?.status ==
                                DeepTaggingStatus.COMPLETED
                    }

                    "Local only" -> entries.filter {
                        it.deepMetadata?.status !=
                                DeepTaggingStatus.COMPLETED
                    }

                    else -> entries
                }

                val matches = PhotoSearch.search(
                    entries = filtered,
                    query = searchQuery
                )

                val elapsedMs =
                    (SystemClock.elapsedRealtimeNanos() -
                            startedAt) / 1_000_000.0

                Log.i(
                    "LensIQSearch",
                    "SEARCH_COMPLETED " +
                            "librarySize=${entries.size}, " +
                            "queryLength=${searchQuery.length}, " +
                            "results=${matches.size}, " +
                            "latencyMs=$elapsedMs"
                )

                matches
            }

        } catch (e: CancellationException) {

            Log.i("LensIQSearch", "SEARCH_CANCELLED")

            throw e

        } catch (e: Exception) {

            Log.e("LensIQSearch", "SEARCH_FAILED", e)

            throw e
        }
    }

    Scaffold(

        topBar = {

            TopAppBar(
                title = { Text("LensIQ Library") },

                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("Back")
                    }
                }
            )
        }

    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),

            verticalArrangement =
                Arrangement.spacedBy(8.dp)
        ) {

            OutlinedTextField(
                value = query,

                onValueChange = {
                    query = it
                },

                modifier = Modifier.fillMaxWidth(),

                label = { Text("Search photos") },

                placeholder = {
                    Text("Dogs playing outdoors")
                },

                singleLine = true,

                trailingIcon = {
                    if (query.isNotEmpty()) {
                        TextButton(
                            onClick = { query = "" }
                        ) {
                            Text("Clear")
                        }
                    }
                }
            )

            Row(
                horizontalArrangement =
                    Arrangement.spacedBy(6.dp)
            ) {

                listOf(
                    "All",
                    "Local only",
                    "AI enriched"
                ).forEach { option ->

                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option) }
                    )
                }
            }

            when {

                state == LibraryState.Error -> {

                    Text("Could not load photo library")
                }

                state == LibraryState.Loading ||
                        results == null -> {

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),

                        contentAlignment =
                            Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                else -> {

                    val matches = results.orEmpty()

                    Text(
                        "${matches.size} of " +
                                "${entries.size} photographs",

                        modifier = Modifier.semantics {
                            liveRegion =
                                LiveRegionMode.Polite
                        }
                    )

                    if (matches.isEmpty()) {

                        Text(
                            if (entries.isEmpty()) {
                                "Capture a photo to begin"
                            } else {
                                "No matching photographs"
                            }
                        )

                    } else {

                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(
                                minSize = 150.dp
                            ),

                            modifier = Modifier.weight(1f),

                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),

                            verticalArrangement =
                                Arrangement.spacedBy(8.dp),

                            contentPadding = PaddingValues(
                                bottom = 12.dp
                            )
                        ) {

                            items(
                                items = matches,
                                key = { it.photo.id }
                            ) { entry ->

                                LibraryPhotoCard(
                                    entry = entry,
                                    onClick = {
                                        selectedPhotoId =
                                            entry.photo.id
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    entries.firstOrNull {
        it.photo.id == selectedPhotoId
    }?.let { entry ->

        val photoId = entry.photo.id

        PhotoDetailDialog(
            entry = entry,

            deleting = deletingPhotoId == photoId,

            deleteError = deletionError,

            onClose = {

                if (deletingPhotoId == null) {

                    selectedPhotoId = null
                    deletionError = null
                }
            },

            onDelete = {

                if (deletingPhotoId == null) {

                    deletingPhotoId = photoId
                    deletionError = null

                    deletionScope.launch {

                        try {

                            onDeletePhoto(photoId)

                            if (selectedPhotoId == photoId) {

                                selectedPhotoId = null
                            }

                        } catch (e: CancellationException) {

                            throw e

                        } catch (e: Exception) {

                            Log.e(
                                "LensIQLibrary",
                                "PHOTO_DELETE_FAILED",
                                e
                            )

                            deletionError =
                                "Unable to delete photograph. Retry."

                        } finally {

                            deletingPhotoId = null
                        }
                    }
                }
            }
        )
    }
}