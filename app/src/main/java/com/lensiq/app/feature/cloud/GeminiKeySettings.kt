package com.lensiq.app.feature.cloud

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lensiq.app.data.preferences.GeminiCredentialStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import android.util.Log

@Composable
fun GeminiKeySettings(
    modifier: Modifier = Modifier
) {

    val context = LocalContext.current

    val store = remember(context) {
        GeminiCredentialStore(context)
    }

    val client = remember {
        GeminiRestClient()
    }

    val scope = rememberCoroutineScope()

    var input by remember {
        mutableStateOf("")
    }

    var configured by remember {
        mutableStateOf(false)
    }

    var busy by remember {
        mutableStateOf(true)
    }

    var status by remember {
        mutableStateOf("Checking credentials...")
    }

    LaunchedEffect(store) {

        try {

            configured = store.read() != null

            status = if (configured) {
                "Personal key configured"
            } else {
                "No API key configured"
            }

        } catch (e: CancellationException) {
            throw e

        } catch (_: Exception) {

            status = "Stored key unavailable. Configure again."

        } finally {
            busy = false
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        Text(
            text = "Personal Gemini API",
            style = MaterialTheme.typography.titleMedium
        )

        Text(status)

        Text(
            text = "Requests use your own Google project's " +
                    "quota and billing. No LensIQ account required.",
            style = MaterialTheme.typography.bodySmall
        )

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Gemini API key") },
            enabled = !busy,
            singleLine = true,
            visualTransformation =
                PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = input.isNotBlank() && !busy,
            onClick = {

                val key = input.trim()

                busy = true
                status = "Testing Gemini connection..."

                scope.launch {

                    try {

                        Log.i("LensIQCredentials", "VALIDATION_STARTED")

                        check(client.testConnection(key))

                        Log.i("LensIQCredentials", "VALIDATION_PASSED")

                        store.save(key)

                        Log.i("LensIQCredentials", "STORAGE_PASSED")

                        input = ""
                        configured = true

                        status = "Connection verified. Key saved."

                    } catch (e: CancellationException) {

                        throw e

                    } catch (e: GeminiApiException) {

                        status = e.message
                            ?: "Gemini connection failed"

                    } catch (e: Exception) {

                        Log.e(
                            "LensIQCredentials",
                            "SETUP_FAILED type=${e.javaClass.simpleName}"
                        )

                        status = "Unable to connect or save key."
                    } finally {
                        busy = false
                    }
                }
            }
        ) {
            Text("Verify and save key")
        }

        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            onClick = {

                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(
                        "https://aistudio.google.com/apikey"
                    )
                )

                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    status = "Unable to open browser."
                }
            }
        ) {
            Text("Get Gemini API key")
        }

        if (configured) {

            TextButton(
                enabled = !busy,
                onClick = {

                    busy = true

                    scope.launch {

                        try {

                            store.clear()

                            input = ""
                            configured = false
                            status = "Stored key removed"

                        } catch (e: CancellationException) {

                            throw e

                        } catch (_: Exception) {

                            status = "Unable to remove key"

                        } finally {
                            busy = false
                        }
                    }
                }
            ) {

                Text(
                    text = "Remove API key",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}