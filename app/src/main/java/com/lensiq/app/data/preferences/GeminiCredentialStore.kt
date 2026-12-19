package com.lensiq.app.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Public state contains identifiers only, never the API key.
data class GeminiAccess(val credentialId: String? = null, val consentSession: String? = null)

class GeminiCredentialStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.noBackupFilesDir,
        "gemini_credentials.json"))
    val access = sharedAccess.asStateFlow()

    // Not a data class: avoid a generated toString containing the secret.
    private class Record(val key: String, val id: String, val session: String?)

    suspend fun read(): String? = locked { readLocked()?.key }
    suspend fun refresh(): GeminiAccess = locked { readLocked(); sharedAccess.value }
    suspend fun keyForRevision(id: String): String? = locked {
        readLocked()?.takeIf { it.id == id }?.key
    }
    suspend fun keyForSession(session: String): String? = locked {
        readLocked()?.takeIf { it.session == session }?.key
    }

    // Replacement always invalidates the previous consent, even for the same key.
    suspend fun save(apiKey: String): String? = locked {
        require(apiKey.isNotBlank())
        val previous = readLocked()?.session
        val record = Record(apiKey, UUID.randomUUID().toString(), null)
        writeLocked(record)
        publish(record)
        previous
    }

    suspend fun clear(): String? = locked {
        // A corrupt credential can still be removed.
        val previous = sharedAccess.value.consentSession
        publish(null)
        loadKeyStore().deleteEntry(KEY_ALIAS)
        file.delete()
        check(!file.baseFile.exists()) { "Unable to remove credential file" }
        previous
    }

    suspend fun setConsent(enabled: Boolean, expectedCredentialId: String? = null): String? = locked {
        val current = readLocked()
        if (current == null) {
            check(!enabled) { "Configure Gemini first" }
            return@locked null
        }
        if (enabled && expectedCredentialId != null) {
            check(current.id == expectedCredentialId) { "Credential changed; enable again" }
        }
        if (enabled == (current.session != null)) return@locked null
        val next = Record(current.key, current.id,
            if (enabled) UUID.randomUUID().toString() else null)
        writeLocked(next)
        publish(next)
        if (enabled) null else current.session
    }

    // Serialize final metadata persistence against key replacement and consent revocation.
    suspend fun withAuthorizedSession(session: String, block: suspend () -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (readLocked()?.session != session) return@withLock false
                block()
                true
            }
        }

    private suspend fun <T> locked(block: () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    private fun publish(record: Record?) {
        sharedAccess.value = GeminiAccess(record?.id, record?.session)
    }

    private fun readLocked(): Record? {
        try {
            val bytes = try { file.readFully() } catch (e: FileNotFoundException) {
                if (!file.baseFile.exists()) { publish(null); return null }
                throw e
            }
            val envelope = JSONObject(bytes.toString(Charsets.UTF_8))
            val key = loadKeyStore().getKey(KEY_ALIAS, null) as? SecretKey
                ?: error("Credential encryption key unavailable")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key,
                GCMParameterSpec(128, decode(envelope.getString("iv"))))
            val plain = cipher.doFinal(decode(envelope.getString("ciphertext")))
                .toString(Charsets.UTF_8)
            val record = when (envelope.optInt("version", 1)) {
                1 -> Record(plain, UUID.randomUUID().toString(), null).also { writeLocked(it) }
                2 -> JSONObject(plain).let { obj ->
                    Record(obj.getString("key"), obj.getString("credentialId"),
                        if (obj.isNull("consentSession")) null else obj.getString("consentSession"))
                }
                else -> error("Unsupported credential format")
            }
            require(record.key.isNotBlank() && record.id.isNotBlank())
            publish(record)
            return record
        } catch (e: Exception) {
            publish(null)
            throw e
        }
    }

    private fun writeLocked(record: Record) {
        val plain = JSONObject().put("key", record.key)
            .put("credentialId", record.id)
            .put("consentSession", record.session ?: JSONObject.NULL)
            .toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val envelope = JSONObject().put("version", 2)
            .put("iv", encode(cipher.iv)).put("ciphertext", encode(cipher.doFinal(plain)))
            .toString().toByteArray(Charsets.UTF_8)
        val stream = file.startWrite()
        try { stream.write(envelope); file.finishWrite(stream) }
        catch (e: Exception) { file.failWrite(stream); throw e }
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun encryptionKey(): SecretKey {
        (loadKeyStore().getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)

    companion object {
        private const val KEY_ALIAS = "lensiq_gemini_credentials"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private val mutex = Mutex()
        private val sharedAccess = MutableStateFlow(GeminiAccess())
    }
}
