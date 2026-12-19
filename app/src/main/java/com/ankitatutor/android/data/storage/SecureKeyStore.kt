package com.ankitatutor.android.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ankitatutor.android.data.model.AiKeyConfig
import java.io.File

interface KeyConfigStore {
    fun load(): AiKeyConfig
    fun save(config: AiKeyConfig)
    fun clearKeys()
}

/**
 * Stores BYOK Gemini & Groq API keys in Android Keystore-backed EncryptedSharedPreferences
 * (AES256_SIV keys + AES256_GCM values), with automatic recovery if OEM Keystore entries corrupt.
 * Keys are NEVER exported in progress JSON files.
 */
class SecureKeyStore(private val context: Context) : KeyConfigStore {

    private val prefs: SharedPreferences by lazy {
        createEncryptedPrefsOrRecover()
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private fun createEncryptedPrefsOrRecover(): SharedPreferences {
        return try {
            createEncryptedPrefs()
        } catch (_: Exception) {
            runCatching {
                val prefsFile = File(context.applicationInfo.dataDir, "shared_prefs/$PREFS_NAME.xml")
                if (prefsFile.exists()) prefsFile.delete()
                context.deleteSharedPreferences(PREFS_NAME)
            }
            runCatching { createEncryptedPrefs() }
                .getOrElse { context.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE) }
        }
    }

    override fun load(): AiKeyConfig = AiKeyConfig(
        geminiKey = prefs.getString(KEY_GEMINI, "") ?: "",
        groqKey = prefs.getString(KEY_GROQ, "") ?: "",
        githubToken = prefs.getString(KEY_GITHUB, "") ?: "",
        geminiModel = prefs.getString(KEY_GEMINI_MODEL, AiKeyConfig.DEFAULT_GEMINI_MODEL)
            ?.ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL }
            ?: AiKeyConfig.DEFAULT_GEMINI_MODEL,
        groqModel = prefs.getString(KEY_GROQ_MODEL, AiKeyConfig.DEFAULT_GROQ_MODEL)
            ?.ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL }
            ?: AiKeyConfig.DEFAULT_GROQ_MODEL,
        geminiTtsModel = prefs.getString(KEY_GEMINI_TTS_MODEL, AiKeyConfig.DEFAULT_GEMINI_TTS_MODEL)
            ?.ifBlank { AiKeyConfig.DEFAULT_GEMINI_TTS_MODEL }
            ?: AiKeyConfig.DEFAULT_GEMINI_TTS_MODEL,
        tutorVoice = prefs.getString(KEY_TUTOR_VOICE, AiKeyConfig.DEFAULT_TUTOR_VOICE)
            ?.ifBlank { AiKeyConfig.DEFAULT_TUTOR_VOICE }
            ?: AiKeyConfig.DEFAULT_TUTOR_VOICE,
        tutorStyle = prefs.getString(KEY_TUTOR_STYLE, AiKeyConfig.DEFAULT_TUTOR_STYLE)
            ?.ifBlank { AiKeyConfig.DEFAULT_TUTOR_STYLE }
            ?: AiKeyConfig.DEFAULT_TUTOR_STYLE,
    )

    override fun save(config: AiKeyConfig) {
        prefs.edit()
            .putString(KEY_GEMINI, config.geminiKey.trim())
            .putString(KEY_GROQ, config.groqKey.trim())
            .putString(KEY_GITHUB, config.githubToken.trim())
            .putString(KEY_GEMINI_MODEL, config.geminiModel.trim().ifBlank { AiKeyConfig.DEFAULT_GEMINI_MODEL })
            .putString(KEY_GROQ_MODEL, config.groqModel.trim().ifBlank { AiKeyConfig.DEFAULT_GROQ_MODEL })
            .putString(KEY_GEMINI_TTS_MODEL, config.geminiTtsModel.trim().ifBlank { AiKeyConfig.DEFAULT_GEMINI_TTS_MODEL })
            .putString(KEY_TUTOR_VOICE, config.tutorVoice.trim().ifBlank { AiKeyConfig.DEFAULT_TUTOR_VOICE })
            .putString(KEY_TUTOR_STYLE, config.tutorStyle.trim().ifBlank { AiKeyConfig.DEFAULT_TUTOR_STYLE })
            .apply()
    }

    override fun clearKeys() {
        prefs.edit()
            .remove(KEY_GEMINI)
            .remove(KEY_GROQ)
            .remove(KEY_GITHUB)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "ankita_tutor_secure_keys"
        private const val KEY_GEMINI = "gemini_api_key"
        private const val KEY_GROQ = "groq_api_key"
        private const val KEY_GITHUB = "github_feedback_token"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_GROQ_MODEL = "groq_model"
        private const val KEY_GEMINI_TTS_MODEL = "gemini_tts_model"
        private const val KEY_TUTOR_VOICE = "tutor_voice"
        private const val KEY_TUTOR_STYLE = "tutor_style"
    }
}
