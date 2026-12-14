package com.lensiq.app.feature.tagging.deep

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

@Composable
fun DebugDeepTaggingButton(
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }

    OutlinedButton(
        modifier = modifier,
        onClick = { showDialog = true }
    ) {
        Text("Debug deep tagging")
    }

    if (showDialog) {
        DeepTaggingDialog(
            onClose = { showDialog = false }
        )
    }
}

@Composable
private fun DeepTaggingDialog(
    onClose: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    var photoId by remember { mutableStateOf("") }

    var selected by remember {
        mutableStateOf<DebugPhoto?>(null)
    }

    var authorized by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = {
            if (!busy) onClose()
        },
        title = {
            Text("Deep tagging diagnostics")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(
                    rememberScrollState()
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                OutlinedTextField(
                    value = photoId,
                    onValueChange = {
                        photoId = it
                        selected = null
                        authorized = false
                        message = ""
                    },
                    label = { Text("Photo UUID") },
                    enabled = !busy,
                    singleLine = true
                )

                Button(
                    enabled = !busy && photoId.isNotBlank(),
                    onClick = {
                        busy = true
                        authorized = false
                        selected = null

                        scope.launch {
                            try {
                                selected = loadDebugPhoto(
                                    context,
                                    photoId.trim()
                                )
                                message = "Photo loaded"

                            } catch (e: CancellationException) {
                                throw e

                            } catch (e: Exception) {
                                message = "Load failed: ${e.message}"

                            } finally {
                                busy = false
                            }
                        }
                    }
                ) {
                    Text("Load photo")
                }

                selected?.let { photo ->

                    Image(
                        bitmap = photo.preview.asImageBitmap(),
                        contentDescription = "Selected photograph",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    )

                    Text("Immediate: ${photo.immediateStatus}")

                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            enqueuePhotoProbe(
                                context = context,
                                photoId = photo.id
                            )

                            message = "Background probe requested. " +
                                    "Check Background Task Inspector."
                        }
                    ) {
                        Text("Schedule background probe")
                    }

                    Text(
                        "Deep: ${photo.deepStatus?.name
                            ?: "NOT REQUESTED"}"
                    )

                    if (photo.deepStatus !=
                        DeepTaggingStatus.COMPLETED
                    ) {
                        Row {
                            Checkbox(
                                checked = authorized,
                                onCheckedChange = {
                                    authorized = it
                                },
                                enabled = !busy,
                                modifier = Modifier.semantics {
                                    contentDescription =
                                        "Authorize cloud photo analysis"
                                }
                            )

                            Text(
                                "Allow Google Gemini to analyze " +
                                        "this photograph."
                            )
                        }
                    }
                }

                if (busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = message,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !busy &&
                        authorized &&
                        selected != null &&
                        selected?.deepStatus !=
                        DeepTaggingStatus.COMPLETED,

                onClick = {
                    val photo = selected ?: return@Button

                    if (busy || !authorized) return@Button

                    val allowed = authorized
                    authorized = false
                    busy = true
                    message = "Analyzing photograph..."

                    scope.launch {
                        try {
                            val startedAt =
                                SystemClock.elapsedRealtime()

                            val metadata = runDebugDeepTagging(
                                context = context,
                                photoId = photo.id,
                                authorized = allowed
                            )

                            selected = photo.copy(
                                deepStatus = metadata.status
                            )

                            val latency =
                                SystemClock.elapsedRealtime() -
                                        startedAt

                            message = """
                                COMPLETED in $latency ms

                                Scene: ${metadata.scene}
                                Mood: ${metadata.mood}
                                Time: ${metadata.timeOfDay}
                                Objects: ${metadata.objectsJson}
                                Activities: ${metadata.activitiesJson}
                                Colors: ${metadata.colorsJson}
                                Keywords: ${metadata.searchKeywordsJson}
                            """.trimIndent()

                        } catch (e: TimeoutCancellationException) {
                            selected = null
                            message = "Timed out. Reload photo."

                        } catch (e: CancellationException) {
                            throw e

                        } catch (e: Exception) {
                            selected = null
                            message = "${e.javaClass.simpleName}: " +
                                    "${e.message}"

                        } finally {
                            busy = false
                        }
                    }
                }
            ) {
                Text("Run deep tagging")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                onClick = onClose
            ) {
                Text("Close")
            }
        }
    )
}