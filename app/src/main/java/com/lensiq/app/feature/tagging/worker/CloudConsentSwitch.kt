package com.lensiq.app.feature.tagging.worker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lensiq.app.data.preferences.CloudConsentStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun CloudConsentSwitch(
    modifier: Modifier = Modifier
) {

    val context = LocalContext.current.applicationContext

    val consent = remember(context) {
        CloudConsentStore(context)
    }

    val scheduler = remember(context) {
        DeepTaggingScheduler(context)
    }

    val session by consent.uiSession.collectAsState(
        initial = null
    )

    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    Column(modifier = modifier) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = "Automatic deep tagging",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Send newly captured photos to Google " +
                            "Gemini for semantic analysis on " +
                            "unmetered networks. Existing photos " +
                            "will not be automatically uploaded.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.width(12.dp))

            Switch(
                checked = session != null,
                enabled = !busy,
                modifier = Modifier.semantics {
                    contentDescription =
                        "Automatic cloud photo analysis"
                },
                onCheckedChange = { enabled ->

                    if (busy) return@Switch

                    busy = true
                    error = null

                    scope.launch {

                        try {

                            val revokedSession =
                                consent.setEnabled(enabled)

                            if (revokedSession != null) {

                                scheduler.revokeSession(
                                    revokedSession
                                )
                            }

                        } catch (e: CancellationException) {
                            throw e

                        } catch (e: Exception) {

                            error = "Could not finish updating " +
                                    "cloud settings. Check Logcat."

                            android.util.Log.e(
                                "LensIQConsent",
                                "UPDATE_FAILED",
                                e
                            )

                        } finally {
                            busy = false
                        }
                    }
                }
            )
        }

        Text(
            text = "Local ML Kit tagging remains enabled.",
            style = MaterialTheme.typography.bodySmall
        )

        error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}