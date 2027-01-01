package com.mobileai.assistant.ai

import com.mobileai.assistant.util.Arabic
import com.mobileai.assistant.ai.UniversalClient
import com.mobileai.assistant.brain.LocalFastPath
import com.mobileai.assistant.data.Prefs
import com.mobileai.assistant.data.Provider
import com.mobileai.assistant.tools.DeviceTools
import com.mobileai.assistant.tools.ToolResult
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Assistant engine updated to support multiple providers (Groq, OpenRouter, Anthropic)
 * via [UniversalClient], while keeping the offline fast-path intact.
 */
class AssistantEngine(
    private val prefs: Prefs,
    private val tools: DeviceTools
) {

    data class Outcome(
        val reply: String,
        val executed: List<String>,
        val usedLocal: Boolean,
        val error: Boolean = false
    )

    private val toolsJson = ToolSchema.all()
    private val knownNames = ToolSchema.names()

    suspend fun handle(userText: String): Outcome {
        val lang = prefs.language
        val lower = lowerTrim(userText)

        // -- built-in conversational shortcuts (no API call) --
        if (lower in setOf("السلام عليكم", "سلام", "hi", "hello", "هاي")) {
            return Outcome(if (lang == "ar") "وعليكم السلام! قولي محتاج إيه — كشاف، صوت، فتح تطبيق؟" else "Hi! What can I do — flashlight, volume, open an app?", emptyList(), true)
        }
        if (lower.contains("انت مين") || lower.contains("who are you") || lower.contains("اسمك ايه")) {
            return Outcome(if (lang == "ar") "أنا المساعد — بتكلمني وتحكم في إعدادات جهازك بصوتك أو بضغطة. الأوامر البسيطة بتشتغل من غير نت." else "I'm your on-device assistant. Simple device commands work offline.", emptyList(), true)
        }
        if (lower.contains("مساعدة") || lower == "help" || lower.contains("بتعمل ايه")) {
            return Outcome(helpText(lang), emptyList(), true)
        }

        // -- 1. local fast path --
        val local = LocalFastPath.parse(userText, lang)
        if (local != null && local.tool in knownNames) {
            val result = tools.execute(local.tool, local.input)
            val reply = local.spoken ?: result.message
            return Outcome(reply, listOf(local.tool), true, error = !result.ok)
        }

        // -- 2. AI Provider (Groq / OpenRouter / Anthropic) --
        val provider = Provider.byId(prefs.provider)
        val key = prefs.keyFor(provider.id)
        if (key.isBlank()) return Outcome(needKeyMessage(lang, provider.label), emptyList(), false, error = true)

        val turns = mutableListOf<UniversalClient.Turn>(UniversalClient.Turn.User(userText))
        val executed = mutableListOf<String>()
        var lastReply: UniversalClient.Reply? = null

        try {
            repeat(MAX_TURNS) {
                val reply = UniversalClient.send(
                    provider = provider,
                    apiKey = key,
                    model = prefs.model,
                    system = ToolSchema.systemPrompt(lang, tools.statusSummary()),
                    turns = turns,
                    tools = toolsJson
                )
                lastReply = reply
                if (reply.toolCalls.isEmpty()) {
                    return Outcome(reply.text.ifBlank { fallback(lang) }, executed, false)
                }

                // Append assistant turn
                turns += UniversalClient.Turn.Assistant(reply.text, reply.toolCalls)

                // Execute tool calls on device and collect results
                val results = mutableListOf<UniversalClient.ToolCallResult>()
                for (call in reply.toolCalls) {
                    val r = if (call.name in knownNames) tools.execute(call.name, call.input)
                    else ToolResult(false, "أداة غير معروفة: ${call.name}")
                    executed += call.name
                    results += UniversalClient.ToolCallResult(call.id, r.toJson(), !r.ok)
                }
                turns += UniversalClient.Turn.ToolResults(results)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UniversalClient.ApiException) {
            return Outcome(e.message ?: apiError(lang), executed, false, error = true)
        } catch (e: Exception) {
            return Outcome(if (lang == "ar") "مفيش اتصال بالإنترنت أو حصلت مشكلة شبكة." else "Network problem — check your connection.", executed, false, error = true)
        }

        val txt = lastReply?.text.orEmpty()
        return Outcome(
            txt.ifBlank { if (lang == "ar") "الأمر ده محتاج خطوات أكتر — جرّب تقسمه." else "That needs more steps — try splitting it." },
            executed, false
        )
    }

    private fun lowerTrim(s: String) = Arabic.normalize(s)

    private fun needKeyMessage(lang: String, providerName: String) = if (lang == "ar")
        "المفتاح غير متظبط لمزوّد $providerName. افتح الإعدادات والصق مفتاحك المجاني، وبعدها أقدر أنفذ الأوامر."
    else "No API key for $providerName. Open Settings and paste your free key."

    private fun apiError(lang: String) = if (lang == "ar") "حصلت مشكلة في الاتصال بمزوّد الذكاء الاصطناعي." else "The AI service returned an error."

    private fun fallback(lang: String) = if (lang == "ar") "تم التنفيذ." else "Done."

    fun helpText(lang: String): String = AssistantEngine::class.java.simpleName.let {
        if (lang == "ar") """
            أقدر أعمل حاجات كتير بدون نت:
            • الكشاف، الصوت، السطوع، البطارية والمساحة
            • الواي فاي، البلوتوث، وضع الطيران، عدم الإزعاج
            • فتح أي تطبيق ("افتح واتساب")
            • المؤقت والمنبه، الاتصال والرسائل والخرايط
            والأوامر الأعقد بتشتغل من خلال مزوّد الذكاء الاصطناعي المجاني (زي Groq أو OpenRouter) — اضبط مفتاحك من الإعدادات.
        """.trimIndent()
        else """
            I can do many things offline:
            • Flashlight, volume, brightness, battery and storage
            • Wi-Fi, Bluetooth, airplane mode, DND
            • Open any app ("open WhatsApp")
            • Timers, alarms, calls, SMS, maps
            More complex commands run through your free AI provider (Groq or OpenRouter) — add your key in Settings.
        """.trimIndent()
    }

    companion object {
        private const val MAX_TURNS = 5
    }
}
