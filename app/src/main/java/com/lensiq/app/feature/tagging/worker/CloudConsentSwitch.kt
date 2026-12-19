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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.data.preferences.CloudConsentStore
import com.lensiq.app.data.preferences.GeminiCredentialStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CloudConsentSwitch(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val credentials = remember(context) { GeminiCredentialStore(context) }
    val consent = remember(context) { CloudConsentStore(context) }
    val access by credentials.access.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Automatic deep tagging", style = MaterialTheme.typography.titleMedium)
                Text("Send newly captured photos to Gemini on unmetered networks using your own key. " +
                        "Existing photographs will not be automatically uploaded. Only upload images you have permission to share.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = access.consentSession != null,
                enabled = access.credentialId != null && !busy,
                modifier = Modifier.semantics { contentDescription = "Automatic cloud photo analysis" },
                onCheckedChange = { enabled ->
                    val revision = access.credentialId ?: return@Switch
                    if (busy) return@Switch
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            withContext(NonCancellable + Dispatchers.IO) {
                                val revoked = consent.setEnabled(enabled, revision)
                                if (revoked != null) DeepTaggingScheduler(context).revokeSession(revoked)
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { error = "Could not finish updating cloud settings. Check the current switch state." }
                        finally { busy = false }
                    }
                })
        }
        if (access.credentialId == null) Text("Configure a personal Gemini key first.", style = MaterialTheme.typography.bodySmall)
        Text("Local ML Kit tagging remains enabled.", style = MaterialTheme.typography.bodySmall)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
