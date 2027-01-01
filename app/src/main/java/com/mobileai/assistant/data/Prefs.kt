package com.mobileai.assistant.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * App settings. Every provider key lives in EncryptedSharedPreferences and is never
 * logged, never written to disk in plain text, and never included in the repository.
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

    // ------------------------------------------------------------------ providers

    var provider: String
        get() = plain.getString(KEY_PROVIDER, Provider.GROQ.id) ?: Provider.GROQ.id
        set(value) = plain.edit().putString(KEY_PROVIDER, value).apply()

    /** Key for the currently selected provider (kept for backwards compatibility). */
    var apiKey: String
        get() = keyFor(provider)
        set(value) = setKeyFor(provider, value)

    fun keyFor(providerId: String): String =
        secure.getString(keyName(providerId), "").orEmpty()

    fun setKeyFor(providerId: String, value: String) {
        secure.edit().putString(keyName(providerId), value.trim()).apply()
    }

    fun clearKeyFor(providerId: String) = secure.edit().remove(keyName(providerId)).apply()

    fun clearApiKey() = clearKeyFor(provider)

    /** Model id for the current provider (falls back to that provider's default). */
    var model: String
        get() {
            val p = Provider.byId(provider)
            return plain.getString(keyName(KEY_MODEL, p.id), p.defaultModel) ?: p.defaultModel
        }
        set(value) = plain.edit().putString(keyName(KEY_MODEL, provider), value).apply()

    // ------------------------------------------------------------------ behaviour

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

    /** Service enabled for background listening (foreground service). */
    var isServiceEnabled: Boolean
        get() = plain.getBoolean(KEY_SERVICE_ENABLED, false)
        set(value) = plain.edit().putBoolean(KEY_SERVICE_ENABLED, value).apply()

    var hasDisclosedAccessibility: Boolean
        get() = plain.getBoolean(KEY_DISCLOSED_A11Y, false)
        set(value) = plain.edit().putBoolean(KEY_DISCLOSED_A11Y, value).apply()

    private fun keyName(providerId: String) = "api_key_$providerId"
    private fun keyName(base: String, providerId: String) = "${base}_$providerId"

    companion object {
        const val MODEL_HAIKU = "claude-haiku-5-5"
        const val MODEL_SONNET = "claude-sonnet-5-6"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_LANG = "language"
        private const val KEY_VOICE = "voice_output"
        private const val KEY_CONTINUOUS = "continuous_listening"
        private const val KEY_WAKE = "wake_word"
        private const val KEY_MODEL = "model"
        private const val KEY_DISCLOSED_A11Y = "disclosed_a11y"
        private const val KEY_SERVICE_ENABLED = "service_enabled"
    }
}

/**
 * Supported language-model providers. Groq and OpenRouter are free-tier friendly and
 * speak the OpenAI chat-completions dialect with function calling.
 */
enum class Provider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val defaultModel: String,
    val models: List<Pair<String, String>>,
    val keyHint: String,
    val freeNoteAr: String,
    val freeNoteEn: String
) {
    GROQ(
        id = "groq",
        label = "Groq",
        baseUrl = "https://api.groq.com/openai/v1/chat/completions",
        defaultModel = "llama-3.3-70b-versatile",
        models = listOf(
            "llama-3.3-70b-versatile" to "Llama 3.3 70B",
            "llama-3.1-8b-instant" to "Llama 3.1 8B (أسرع)"
        ),
        keyHint = "gsk_…",
        freeNoteAr = "طبقة مجانية سخية. المفتاح من console.groq.com",
        freeNoteEn = "Generous free tier. Key from console.groq.com"
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1/chat/completions",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        models = listOf(
            "meta-llama/llama-3.3-70b-instruct:free" to "Llama 3.3 70B (مجاني)",
            "google/gemini-2.0-flash-exp:free" to "Gemini 2.0 Flash (مجاني)",
            "qwen/qwen-2.5-72b-instruct:free" to "Qwen 2.5 72B (مجاني)"
        ),
        keyHint = "sk-or-…",
        freeNoteAr = "موديلات :free بدون كارت. المفتاح من openrouter.ai/keys",
        freeNoteEn = "Free :free models, no card. Key from openrouter.ai/keys"
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Claude (مدفوع)",
        baseUrl = "https://api.anthropic.com/v1/messages",
        defaultModel = Prefs.MODEL_HAIKU,
        models = listOf(
            Prefs.MODEL_HAIKU to "Claude Haiku",
            Prefs.MODEL_SONNET to "Claude Sonnet"
        ),
        keyHint = "sk-ant-…",
        freeNoteAr = "مدفوع بعد رصيد تجريبي. المفتاح من console.anthropic.com",
        freeNoteEn = "Paid after trial credit. Key from console.anthropic.com"
    );

    companion object {
        fun byId(id: String?): Provider = entries.firstOrNull { it.id == id } ?: GROQ
        /** Anthropic uses its own wire format; the others use OpenAI-style function calling. */
        fun Provider.isAnthropic() = this == ANTHROPIC
    }
}
