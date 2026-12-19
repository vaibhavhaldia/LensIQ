package com.lensiq.app.feature.library

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.local.entity.TagSource
import com.lensiq.app.data.local.model.PhotoLibraryEntry
import com.lensiq.app.feature.photo.CapturedPhoto
import com.lensiq.app.feature.photo.PhotoBitmapDecoder
import com.lensiq.app.feature.photo.PhotoStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private sealed interface PreviewState {

    data object Loading : PreviewState

    data object Missing : PreviewState

    data class Ready(
        val bitmap: Bitmap
    ) : PreviewState
}

@Composable
internal fun PhotoPreview(
    photo: PhotoEntity,
    modifier: Modifier = Modifier,
    maxSide: Int = 320,
    contentScale: ContentScale = ContentScale.Crop
) {

    val context = LocalContext.current.applicationContext

    val preview by produceState<PreviewState>(
        PreviewState.Loading,
        photo.id,
        maxSide
    ) {

        value = PreviewState.Loading

        value = try {

            val bitmap = withContext(Dispatchers.IO) {

                val storage = PhotoStorage(context)

                val captured = CapturedPhoto(
                    id = photo.id,
                    capturedAtEpochMs = photo.capturedAtEpochMs
                )

                PhotoBitmapDecoder.decode(
                    file = storage.fileFor(captured),
                    maxSide = maxSide
                )
            }

            PreviewState.Ready(bitmap)

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {

            Log.w(
                "LensIQLibrary",
                "PREVIEW_FAILED id=${photo.id}"
            )

            PreviewState.Missing
        }
    }

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {

        Box(contentAlignment = Alignment.Center) {

            when (val state = preview) {

                PreviewState.Loading ->
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp)
                    )

                PreviewState.Missing ->
                    Text("Image unavailable")

                is PreviewState.Ready ->
                    Image(
                        bitmap = state.bitmap.asImageBitmap(),
                        contentDescription = "Captured photograph",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = contentScale
                    )
            }
        }
    }
}

private fun formatDate(epochMs: Long): String =
    DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT
    ).format(Date(epochMs))

@Composable
internal fun LibraryPhotoCard(
    entry: PhotoLibraryEntry,
    onClick: () -> Unit
) {

    val enriched =
        entry.deepMetadata?.status ==
                DeepTaggingStatus.COMPLETED

    val labels = entry.tags
        .map { it.label }
        .distinct()
        .sorted()
        .take(4)

    Card(onClick = onClick) {

        Column {

            PhotoPreview(
                photo = entry.photo,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement =
                    Arrangement.spacedBy(4.dp)
            ) {

                Text(
                    text = if (enriched) {
                        "AI enriched"
                    } else {
                        "Local only"
                    },
                    style = MaterialTheme.typography.labelMedium
                )

                Text(
                    text = formatDate(
                        entry.photo.capturedAtEpochMs
                    ),
                    style = MaterialTheme.typography.labelSmall
                )

                Text(
                    text = labels.joinToString(" · ")
                        .ifBlank { "No tags yet" },
                    maxLines = 2,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun formatJsonArray(raw: String?): String {

    if (raw == null) return "Not available"

    return try {

        val array = JSONArray(raw)

        if (array.length() == 0) {
            "None reported"
        } else {
            (0 until array.length())
                .joinToString(", ") {
                    array.getString(it)
                }
        }

    } catch (e: Exception) {
        "Metadata unavailable"
    }
}

@Composable
internal fun PhotoDetailDialog(
    entry: PhotoLibraryEntry,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    deleting: Boolean,
    deleteError: String?
) {

    var confirmDeletion by remember(entry.photo.id) {
        mutableStateOf(false)
    }

    if (confirmDeletion) {

        AlertDialog(

            onDismissRequest = {

                if (!deleting) {
                    confirmDeletion = false
                }
            },

            title = {
                Text("Delete photograph?")
            },

            text = {

                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp)
                ) {

                    Text(
                        "This photograph and its locally " +
                                "stored AI metadata will be " +
                                "permanently deleted."
                    )

                    Text("This action cannot be undone.")

                    if (deleting) {

                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    deleteError?.let { error ->

                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },

            confirmButton = {

                TextButton(
                    enabled = !deleting,
                    onClick = onDelete
                ) {

                    Text(
                        text = if (deleting) {
                            "Deleting..."
                        } else {
                            "Delete"
                        },

                        color = MaterialTheme.colorScheme.error
                    )
                }
            },

            dismissButton = {

                TextButton(
                    enabled = !deleting,

                    onClick = {
                        confirmDeletion = false
                    }
                ) {

                    Text("Cancel")
                }
            }
        )

        return
    }

    val metadata = entry.deepMetadata

    AlertDialog(
        onDismissRequest = onClose,

        title = {
            Text("Photo details")
        },

        text = {

            Column(
                modifier = Modifier.verticalScroll(
                    rememberScrollState()
                ),
                verticalArrangement =
                    Arrangement.spacedBy(10.dp)
            ) {

                PhotoPreview(
                    photo = entry.photo,
                    maxSide = 1280,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentScale = ContentScale.Fit
                )

                Text(
                    formatDate(
                        entry.photo.capturedAtEpochMs
                    )
                )

                Text(
                    "Local: " +
                            entry.photo.immediateTaggingStatus.name
                )

                Text(
                    "Deep: " +
                            (metadata?.status?.name
                                ?: "NOT REQUESTED")
                )

                HorizontalDivider()

                Text(
                    "ML Kit tags",
                    style = MaterialTheme.typography.titleMedium
                )

                val localTags = entry.tags
                    .filter { it.source == TagSource.ML_KIT }
                    .sortedByDescending { it.confidence }

                if (localTags.isEmpty()) {
                    Text("No local tags")
                }

                localTags.forEach { tag ->

                    val confidence = tag.confidence?.let {
                        String.format(
                            Locale.ROOT,
                            "%.1f%%",
                            it * 100
                        )
                    } ?: "Unavailable"

                    Text("${tag.label} — $confidence")
                }

                HorizontalDivider()

                Text(
                    "Gemini semantic metadata",
                    style = MaterialTheme.typography.titleMedium
                )

                if (
                    metadata?.status ==
                    DeepTaggingStatus.COMPLETED
                ) {

                    Text("Scene: ${metadata.scene}")
                    Text("Mood: ${metadata.mood}")
                    Text("Time: ${metadata.timeOfDay}")

                    Text(
                        "Objects: " +
                                formatJsonArray(metadata.objectsJson)
                    )

                    Text(
                        "Activities: " +
                                formatJsonArray(metadata.activitiesJson)
                    )

                    Text(
                        "Colors: " +
                                formatJsonArray(metadata.colorsJson)
                    )

                    Text(
                        "Keywords: " +
                                formatJsonArray(
                                    metadata.searchKeywordsJson
                                )
                    )

                    Text("Model: ${metadata.modelName}")

                    Text(
                        "AI-generated observations may be inaccurate.",
                        style = MaterialTheme.typography.labelSmall
                    )

                } else {
                    Text("No completed cloud analysis")
                }
            }
        },

        confirmButton = {

            TextButton(
                enabled = !deleting,
                onClick = onClose
            ) {
                Text("Close")
            }
        },

        dismissButton = {

            TextButton(
                enabled = !deleting,

                onClick = {
                    confirmDeletion = true
                }
            ) {

                Text(
                    text = "Delete",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    )
}