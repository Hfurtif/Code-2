package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stockage chiffré des clés API grâce à Android Keystore (AES-256-GCM).
 * Aucune clé n'est jamais écrite en clair sur le disque ni embarquée dans le code.
 */
class ApiKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _statusFlow = MutableStateFlow(readStatusSnapshot())
    val statusFlow: StateFlow<KeyStoreStatus> = _statusFlow.asStateFlow()

    data class KeyStoreStatus(
        val hasGeminiKey: Boolean = false,
        val maskedGeminiKey: String = "",
        val hasTavilyKey: Boolean = false,
        val maskedTavilyKey: String = "",
        val hasFirecrawlKey: Boolean = false,
        val maskedFirecrawlKey: String = ""
    )

    private fun readStatusSnapshot(): KeyStoreStatus {
        val g = getKeyInternal(KEY_GEMINI)
        val t = getKeyInternal(KEY_TAVILY)
        val f = getKeyInternal(KEY_FIRECRAWL)
        return KeyStoreStatus(
            hasGeminiKey = !g.isNullOrBlank(),
            maskedGeminiKey = maskKey(g),
            hasTavilyKey = !t.isNullOrBlank(),
            maskedTavilyKey = maskKey(t),
            hasFirecrawlKey = !f.isNullOrBlank(),
            maskedFirecrawlKey = maskKey(f)
        )
    }

    suspend fun getGeminiKey(): String? = withContext(Dispatchers.IO) { getKeyInternal(KEY_GEMINI) }
    suspend fun getTavilyKey(): String? = withContext(Dispatchers.IO) { getKeyInternal(KEY_TAVILY) }
    suspend fun getFirecrawlKey(): String? = withContext(Dispatchers.IO) { getKeyInternal(KEY_FIRECRAWL) }

    suspend fun saveGeminiKey(rawKey: String) = withContext(Dispatchers.IO) {
        saveKeyInternal(KEY_GEMINI, rawKey.trim())
        _statusFlow.value = readStatusSnapshot()
    }

    suspend fun saveTavilyKey(rawKey: String) = withContext(Dispatchers.IO) {
        saveKeyInternal(KEY_TAVILY, rawKey.trim())
        _statusFlow.value = readStatusSnapshot()
    }

    suspend fun saveFirecrawlKey(rawKey: String) = withContext(Dispatchers.IO) {
        saveKeyInternal(KEY_FIRECRAWL, rawKey.trim())
        _statusFlow.value = readStatusSnapshot()
    }

    suspend fun clearAllKeys() = withContext(Dispatchers.IO) {
        prefs.edit().clear().apply()
        _statusFlow.value = readStatusSnapshot()
    }

    private fun saveKeyInternal(slot: String, value: String) {
        if (value.isBlank()) {
            prefs.edit().remove("${slot}_ct").remove("${slot}_iv").apply()
            return
        }
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        prefs.edit()
            .putString("${slot}_ct", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString("${slot}_iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .apply()
    }

    private fun getKeyInternal(slot: String): String? {
        val ctB64 = prefs.getString("${slot}_ct", null) ?: return null
        val ivB64 = prefs.getString("${slot}_iv", null) ?: return null
        return runCatching {
            val secretKey = getOrCreateSecretKey()
            val ciphertext = Base64.decode(ctB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "code_api_keys_master_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "code_secure_keys"
        private const val KEY_GEMINI = "gemini"
        private const val KEY_TAVILY = "tavily"
        private const val KEY_FIRECRAWL = "firecrawl"

        fun maskKey(key: String?): String {
            if (key.isNullOrBlank()) return ""
            return if (key.length <= 4) "••••" else "••••${key.takeLast(4)}"
        }
    }
}
