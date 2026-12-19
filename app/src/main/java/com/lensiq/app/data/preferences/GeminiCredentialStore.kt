package com.lensiq.app.data.preferences

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.util.Base64
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.io.FileNotFoundException
import android.util.Log

class GeminiCredentialStore(context: Context) {

    private val credentialFile = AtomicFile(
        File(
            context.applicationContext.noBackupFilesDir,
            "gemini_credentials.json"
        )
    )

    suspend fun save(apiKey: String) =
        withContext(Dispatchers.IO) {

            mutex.withLock {

                require(apiKey.isNotBlank())

                val cipher = Cipher.getInstance(
                    TRANSFORMATION
                )

                cipher.init(
                    Cipher.ENCRYPT_MODE,
                    encryptionKey()
                )

                val encrypted = cipher.doFinal(
                    apiKey.toByteArray(Charsets.UTF_8)
                )

                val data = JSONObject()
                    .put("iv", encode(cipher.iv))
                    .put("ciphertext", encode(encrypted))
                    .toString()
                    .toByteArray(Charsets.UTF_8)

                val output = credentialFile.startWrite()

                try {

                    output.write(data)

                    credentialFile.finishWrite(output)

                    Log.i(
                        "LensIQCredentials",
                        "SAVE_COMPLETE " +
                                "exists=${credentialFile.baseFile.exists()}, " +
                                "bytes=${credentialFile.baseFile.length()}"
                    )

                } catch (e: Exception) {

                    credentialFile.failWrite(output)

                    throw e
                }
            }
        }

    suspend fun read(): String? =
        withContext(Dispatchers.IO) {

            mutex.withLock {

                val bytes = try {

                    credentialFile.readFully()

                } catch (e: FileNotFoundException) {

                    if (!credentialFile.baseFile.exists()) {
                        return@withLock null
                    }

                    throw e
                }

                val data = JSONObject(
                    bytes.toString(Charsets.UTF_8)
                )

                val keyStore = loadKeyStore()

                val key = keyStore.getKey(
                    KEY_ALIAS,
                    null
                ) as? SecretKey
                    ?: error("Credential encryption key unavailable")

                val cipher = Cipher.getInstance(
                    TRANSFORMATION
                )

                cipher.init(
                    Cipher.DECRYPT_MODE,
                    key,
                    GCMParameterSpec(
                        128,
                        decode(data.getString("iv"))
                    )
                )

                cipher.doFinal(
                    decode(data.getString("ciphertext"))
                ).toString(Charsets.UTF_8)
            }
        }

    suspend fun clear() =
        withContext(Dispatchers.IO) {

            mutex.withLock {

                val keyStore = loadKeyStore()

                keyStore.deleteEntry(KEY_ALIAS)

                credentialFile.delete()

                check(!credentialFile.baseFile.exists()) {
                    "Unable to remove credential file"
                }
            }
        }

    private fun loadKeyStore(): KeyStore =
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

    private fun encryptionKey(): SecretKey {

        val store = loadKeyStore()

        val existing = store.getKey(
            KEY_ALIAS,
            null
        ) as? SecretKey

        if (existing != null) {
            return existing
        }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                        KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(
                    KeyProperties.BLOCK_MODE_GCM
                )
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setKeySize(256)
                .build()
        )

        return generator.generateKey()
    }

    private fun encode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decode(value: String): ByteArray =
        Base64.decode(value, Base64.NO_WRAP)

    companion object {

        private const val KEY_ALIAS =
            "lensiq_gemini_credentials"

        private const val TRANSFORMATION =
            "AES/GCM/NoPadding"

        private val mutex = Mutex()
    }
}