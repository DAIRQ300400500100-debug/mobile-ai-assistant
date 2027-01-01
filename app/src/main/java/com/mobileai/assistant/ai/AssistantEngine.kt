package com.mobileai.assistant.ai

import com.mobileai.assistant.brain.LocalFastPath
import com.mobileai.assistant.data.Prefs
import com.mobileai.assistant.tools.DeviceTools
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * The assistant "brain".
 *
 *  1. Local fast path — common commands run on-device with no network at all.
 *  2. Claude — text is sent with the tool schemas; returned `tool_use` blocks are
 *     executed on-device, their results are sent back as `tool_result`, and the
 *     loop repeats until Claude answers in plain language.
 *
 * If no API key is configured, step 2 degrades to a helpful message.
 */
class AssistantEngine(
    private val prefs: Prefs,
    private val tools: DeviceTools,
    private val client: AnthropicClient = AnthropicClient()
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
            return Outcome(if (lang == "ar") "أنا المساعد — بتكلمني وتحكم في إعدادات جهازك بصوتك أو بضغطة. الأمور المعقدة بفهمها من Claude، والبسيطة بتشتغل من غير نت." else "I'm your on-device assistant. Simple device commands work offline; anything harder goes through Claude.", emptyList(), true)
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

        // -- 2. Claude --
        val key = prefs.apiKey
        if (key.isBlank()) return Outcome(needKeyMessage(lang), emptyList(), false, error = true)

        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", userText))
        val executed = mutableListOf<String>()
        var last: AnthropicClient.Reply? = null

        try {
            repeat(MAX_TURNS) {
                val reply = client.send(
                    apiKey = key,
                    model = prefs.model,
                    system = ToolSchema.systemPrompt(lang, tools.statusSummary()),
                    messages = messages,
                    tools = toolsJson
                )
                last = reply
                if (reply.toolUses.isEmpty()) {
                    return Outcome(reply.text.ifBlank { fallback(lang) }, executed, false)
                }
                // Append the assistant turn verbatim (text + tool_use blocks).
                messages.put(assistantContent(reply))
                val results = JSONArray()
                for (tu in reply.toolUses) {
                    val r = if (tu.name in knownNames) tools.execute(tu.name, tu.input)
                    else com.mobileai.assistant.tools.ToolResult(false, "أداة غير معروفة: ${tu.name}")
                    executed += tu.name
                    results.put(
                        JSONObject()
                            .put("type", "tool_result")
                            .put("tool_use_id", tu.id)
                            .put("content", r.toJson())
                            .put("is_error", !r.ok)
                    )
                }
                messages.put(JSONObject().put("role", "user").put("content", results))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AnthropicClient.ApiException) {
            return Outcome(e.message ?: apiError(lang), executed, false, error = true)
        } catch (e: Exception) {
            return Outcome(if (lang == "ar") "مفيش اتصال بالإنترنت أو حصلت مشكلة شبكة." else "Network problem — check your connection.", executed, false, error = true)
        }

        // Loop exhausted: give the user whatever the last text was.
        val txt = last?.text.orEmpty()
        return Outcome(
            txt.ifBlank { if (lang == "ar") "الأمر ده محتاج خطوات أكتر — جرّب تقسمه." else "That needs more steps — try splitting it." },
            executed, false
        )
    }

    private fun assistantContent(reply: AnthropicClient.Reply): JSONObject {
        val arr = JSONArray()
        if (reply.text.isNotBlank()) arr.put(JSONObject().put("type", "text").put("text", reply.text))
        for (tu in reply.toolUses) {
            arr.put(
                JSONObject()
                    .put("type", "tool_use")
                    .put("id", tu.id)
                    .put("name", tu.name)
                    .put("input", tu.input)
            )
        }
        return JSONObject().put("role", "assistant").put("content", arr)
    }

    private fun lowerTrim(s: String) = com.mobileai.assistant.util.Arabic.normalize(s)

    private fun needKeyMessage(lang: String) = if (lang == "ar")
        "المفتاح مش متظبط. افتح الإعدادات والصق مفتاح Anthropic بتاعك، وبعدها أقدر نفهم أي أمر أعقد."
    else "No API key yet. Open Settings and paste your Anthropic API key."

    private fun apiError(lang: String) = if (lang == "ar") "حصلت مشكلة في الاتصال بخدمة الذكاء الاصطناعي." else "The AI service returned an error."

    private fun fallback(lang: String) = if (lang == "ar") "تم التنفيذ." else "Done."

    fun helpText(lang: String): String = if (lang == "ar") """
        أقدر أعمل حاجات زي:
        • الكشاف: "شغل الكشاف"
        • الصوت: "الصوت 30" / "علّي الصوت"
        • البطارية: "البطارية كام؟"
        • الواي فاي والبلوتوث والطيران
        • فتح أي تطبيق: "افتح واتساب"
        • منبه ومؤقت: "نبهني 7 الصبح" / "مؤقت 5 دقايق"
        • اتصال ورسالة وخرايط وبحث
        والأوامر الأعقد بفهمها بالذكاء الاصطناعي — بس لازم تدخل المفتاح من الإعدادات.
    """.trimIndent() else """
        I can do things like:
        • Flashlight: "turn on the flashlight"
        • Volume and brightness: "volume 30", "brighter"
        • Battery and storage status
        • Wi-Fi, Bluetooth, airplane, DND
        • Open any app: "open WhatsApp"
        • Alarms and timers
        • Calls, SMS, maps, web search
        Anything more complex is handled by Claude — add your API key in Settings.
    """.trimIndent()

    companion object {
        private const val MAX_TURNS = 5
    }
}
