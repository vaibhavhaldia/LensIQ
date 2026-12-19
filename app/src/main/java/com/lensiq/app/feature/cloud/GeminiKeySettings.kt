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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lensiq.app.data.preferences.GeminiCredentialStore
import com.lensiq.app.feature.tagging.worker.DeepTaggingScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GeminiKeySettings(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { GeminiCredentialStore(context) }
    val client = remember { GeminiRestClient() }
    val access by store.access.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var unreadable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Checking credentials...") }

    LaunchedEffect(store) {
        try {
            status = if (store.refresh().credentialId != null) "Personal key configured" else "No API key configured"
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { unreadable = true; status = "Stored key unavailable. Remove it and configure again." }
        finally { busy = false }
    }

    // Commit and revoke old work even if the sheet disappears after verification.
    suspend fun commit(remove: Boolean, key: String = ""): Boolean =
        withContext(NonCancellable + Dispatchers.IO) {
            val revoked = if (remove) store.clear() else store.save(key)
            if (revoked == null) true else try {
                DeepTaggingScheduler(context.applicationContext).revokeSession(revoked)
                true
            } catch (_: Exception) { false } // old session already invalidated in the credential file
        }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Personal Gemini API", style = MaterialTheme.typography.titleMedium)
        Text(status)
        Text("Requests use your project's quota and billing. Google may process uploaded images. " +
            "Use only eligible professional/business accounts and regions, and do not upload sensitive, " +
            "confidential or personal information to unpaid services. Changing the key disables automatic uploads.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = input, onValueChange = { input = it },
            label = { Text("Gemini API key") }, enabled = !busy, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy && input.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
            val key = input.trim()
            busy = true
            status = "Testing Gemini connection..."
            scope.launch {
                try {
                    check(client.testConnection(key))
                    val cleaned = commit(remove = false, key = key)
                    unreadable = false
                    input = ""
                    status = if (cleaned) "Connection verified. Key saved." else
                        "Key saved. Old uploads disabled; worker cleanup incomplete."
                } catch (e: CancellationException) { throw e }
                catch (e: GeminiApiException) { status = e.message ?: "Gemini connection failed" }
                catch (_: Exception) { status = "Unable to connect or save key." }
                finally { busy = false }
            }
        }) { Text(if (access.credentialId == null) "Verify and save key" else "Verify and replace key") }
        OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
            catch (_: Exception) { status = "Unable to open browser." }
        }) { Text("Get Gemini API key") }
        // Allow clearing even when a corrupt record cannot be decrypted.
        if (access.credentialId != null || unreadable) TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    val cleaned = commit(remove = true)
                    unreadable = false
                    input = ""
                    status = if (cleaned) "Stored key removed" else "Key removed. Worker cleanup incomplete."
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { status = "Unable to remove key" }
                finally { busy = false }
            }
        }) { Text("Remove API key", color = MaterialTheme.colorScheme.error) }
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}
