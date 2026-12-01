package com.lensiq.app.feature.scene

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
fun GeminiTestScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val client = remember { GeminiSceneClient() }
    val scope = rememberCoroutineScope()

    var session by remember {
        mutableStateOf<GeminiRequestSession?>(null)
    }

    var requestJob by remember {
        mutableStateOf<Job?>(null)
    }

    DisposableEffect(scope) {

        val requestSession = GeminiRequestSession(scope)

        session = requestSession

        onDispose {
            requestSession.close()

            Log.d(
                "LensIQGemini",
                "Gemini session closed"
            )
        }
    }

    var description by remember {
        mutableStateOf("Ready to analyse test image")
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        requestJob?.cancel()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text("LensIQ — Gemini test")
        Text("This sends gemini_test.jpg to Google.")

        Button(
            enabled = !isLoading && session != null,
            onClick = {

                val activeSession = session

                if (
                    activeSession != null &&
                    requestJob?.isCompleted != false
                ) {

                    requestJob = activeSession.launchRequest {

                        isLoading = true

                        try {
                            val start = SystemClock.elapsedRealtime()

                            val bitmap = withContext(Dispatchers.IO) {
                                context.assets.open("gemini_test.jpg")
                                    .use { stream ->
                                        requireNotNull(
                                            BitmapFactory.decodeStream(stream)
                                        )
                                    }
                            }

                            description = withContext(Dispatchers.Default) {
                                client.describeScene(bitmap)
                            }

                            val elapsed =
                                SystemClock.elapsedRealtime() - start

                            Log.i(
                                "LensIQGemini",
                                "Scene analysis completed in $elapsed ms"
                            )

                        } catch (e: CancellationException) {

                            description = "Scene analysis cancelled"

                            Log.d(
                                "LensIQGemini",
                                "Gemini request cancelled"
                            )

                            throw e
                        } catch (e: Exception) {

                            description = "Scene analysis failed: ${e.message}"

                            var cause: Throwable? = e
                            var depth = 0

                            while (cause != null) {

                                Log.e(
                                    "LensIQGemini",
                                    "Exception [$depth]: " +
                                            "${cause.javaClass.name} | ${cause.message}"
                                )

                                cause = cause.cause
                                depth++
                            }

                            Log.e("LensIQGemini", "Full stack trace", e)
                        } finally {
                            isLoading = false
                        }
                    }
                }
            }
        ) {
            Text(
                if (isLoading) "Analysing..."
                else "Analyse test image"
            )
        }
        Button(
            enabled = isLoading,
            onClick = {
                requestJob?.cancel()
            }
        ) {
            Text("Cancel analysis")
        }
        Text(description)
    }
}