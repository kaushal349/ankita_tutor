package com.ankitatutor.android.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ankitatutor.android.data.model.AiKeyConfig

interface KeyConfigStore {
    fun load(): AiKeyConfig
    fun save(config: AiKeyConfig)
    fun clearKeys()
}

/**
 * Stores BYOK Gemini & Groq API keys in Android Keystore-backed EncryptedSharedPreferences
 * (AES256_SIV keys + AES256_GCM values). Keys are NEVER exported in progress JSON files.
 */
class SecureKeyStore(context: Context) : KeyConfigStore {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun load(): AiKeyConfig = AiKeyConfig(
        geminiKey = prefs.getString(KEY_GEMINI, "") ?: "",
        groqKey = prefs.getString(KEY_GROQ, "") ?: "",
        geminiModel = prefs.getString(KEY_GEMINI_MODEL, AiKeyConfig.DEFAULT_GEMINI_MODEL)
            ?.ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL }
            ?: AiKeyConfig.DEFAULT_GEMINI_MODEL,
        groqModel = prefs.getString(KEY_GROQ_MODEL, AiKeyConfig.DEFAULT_GROQ_MODEL)
            ?.ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL }
            ?: AiKeyConfig.DEFAULT_GROQ_MODEL,
    )

    override fun save(config: AiKeyConfig) {
        prefs.edit()
            .putString(KEY_GEMINI, config.geminiKey.trim())
            .putString(KEY_GROQ, config.groqKey.trim())
            .putString(
                KEY_GEMINI_MODEL,
                config.geminiModel.trim().ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL },
            )
            .putString(
                KEY_GROQ_MODEL,
                config.groqModel.trim().ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL },
            )
            .apply()
    }

    override fun clearKeys() {
        prefs.edit()
            .remove(KEY_GEMINI)
            .remove(KEY_GROQ)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "ankita_tutor_secure_keys"
        private const val KEY_GEMINI = "gemini_api_key"
        private const val KEY_GROQ = "groq_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_GROQ_MODEL = "groq_model"
    }
}
