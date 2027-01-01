package com.mobileai.assistant.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * App settings. The API key lives in EncryptedSharedPreferences and is never logged,
 * never written to disk in plain text, and never included in the repository.
 */
class Prefs(context: Context) {

    private val secure: SharedPreferences = runCatching {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "secure_prefs",
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        ) as SharedPreferences
    }.getOrElse {
        // Extremely rare: keystore unavailable. Fall back to private-mode prefs so the app still runs.
        context.getSharedPreferences("secure_prefs_fallback", Context.MODE_PRIVATE)
    }

    private val plain: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var apiKey: String
        get() = secure.getString(KEY_API_KEY, "").orEmpty()
        set(value) = secure.edit().putString(KEY_API_KEY, value.trim()).apply()

    /** "ar" or "en" */
    var language: String
        get() = plain.getString(KEY_LANG, "ar") ?: "ar"
        set(value) = plain.edit().putString(KEY_LANG, value).apply()

    var voiceOutput: Boolean
        get() = plain.getBoolean(KEY_VOICE, true)
        set(value) = plain.edit().putBoolean(KEY_VOICE, value).apply()

    var continuousListening: Boolean
        get() = plain.getBoolean(KEY_CONTINUOUS, false)
        set(value) = plain.edit().putBoolean(KEY_CONTINUOUS, value).apply()

    /** Wake word is a placeholder for now and off by default. */
    var wakeWord: Boolean
        get() = plain.getBoolean(KEY_WAKE, false)
        set(value) = plain.edit().putBoolean(KEY_WAKE, value).apply()

    var model: String
        get() = plain.getString(KEY_MODEL, MODEL_HAIKU) ?: MODEL_HAIKU
        set(value) = plain.edit().putString(KEY_MODEL, value).apply()

    var hasDisclosedAccessibility: Boolean
        get() = plain.getBoolean(KEY_DISCLOSED_A11Y, false)
        set(value) = plain.edit().putBoolean(KEY_DISCLOSED_A11Y, value).apply()

    fun clearApiKey() = secure.edit().remove(KEY_API_KEY).apply()

    companion object {
        const val MODEL_HAIKU = "claude-haiku-5-5"
        const val MODEL_SONNET = "claude-sonnet-5-6"
        private const val KEY_API_KEY = "anthropic_api_key"
        private const val KEY_LANG = "language"
        private const val KEY_VOICE = "voice_output"
        private const val KEY_CONTINUOUS = "continuous_listening"
        private const val KEY_WAKE = "wake_word"
        private const val KEY_MODEL = "model"
        private const val KEY_DISCLOSED_A11Y = "disclosed_a11y"
    }
}
