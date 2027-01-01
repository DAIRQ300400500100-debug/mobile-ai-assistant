package com.mobileai.assistant.ai

import android.util.Log
import com.mobileai.assistant.data.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * One turn of a conversation with whichever provider the user selected.
 *
 * Anthropic speaks its own Messages format; Groq and OpenRouter speak the OpenAI
 * chat-completions format. Both are normalised to [Turn] so [AssistantEngine]
 * has a single tool loop.
 */
object UniversalClient {

    class ApiException(message: String, val status: Int = 0) : Exception(message)

    /** A provider-neutral conversation message. */
    sealed class Turn {
        data class User(val text: String) : Turn()
        /** Assistant output: optional text plus zero or more tool calls. */
        data class Assistant(val text: String, val toolCalls: List<ToolCall>) : Turn()
        /** Results for the preceding tool calls. */
        data class ToolResults(val results: List<ToolCallResult>) : Turn()
    }

    data class ToolCall(val id: String, val name: String, val input: JSONObject)
    data class ToolCallResult(val id: String, val content: String, val isError: Boolean)

    data class Reply(val text: String, val toolCalls: List<ToolCall>, val stopReason: String?)

    suspend fun send(
        provider: Provider,
        apiKey: String,
        model: String,
        system: String,
        turns: List<Turn>,
        tools: JSONArray
    ): Reply = withContext(Dispatchers.IO) {
        if (provider == Provider.ANTHROPIC) sendAnthropic(apiKey, model, system, turns, tools)
        else sendOpenAi(provider, apiKey, model, system, turns, tools)
    }

    // ------------------------------------------------------------------ Anthropic

    private fun sendAnthropic(
        apiKey: String,
        model: String,
        system: String,
        turns: List<Turn>,
        tools: JSONArray
    ): Reply {
        val messages = JSONArray()
        for (t in turns) {
            when (t) {
                is Turn.User -> messages.put(JSONObject().put("role", "user").put("content", t.text))
                is Turn.Assistant -> {
                    val content = JSONArray()
                    if (t.text.isNotBlank()) content.put(JSONObject().put("type", "text").put("text", t.text))
                    t.toolCalls.forEach { c ->
                        content.put(
                            JSONObject().put("type", "tool_use").put("id", c.id)
                                .put("name", c.name).put("input", c.input)
                        )
                    }
                    messages.put(JSONObject().put("role", "assistant").put("content", content))
                }
                is Turn.ToolResults -> {
                    val content = JSONArray()
                    t.results.forEach { r ->
                        content.put(
                            JSONObject().put("type", "tool_result").put("tool_use_id", r.id)
                                .put("content", r.content).put("is_error", r.isError)
                        )
                    }
                    messages.put(JSONObject().put("role", "user").put("content", content))
                }
            }
        }

        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", system)
            .put("messages", messages)
            .put("tools", tools)

        val json = post(
            url = Provider.ANTHROPIC.baseUrl,
            body = body,
            headers = mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2023-06-01"
            )
        )

        val content = json.optJSONArray("content") ?: JSONArray()
        val text = StringBuilder()
        val calls = mutableListOf<ToolCall>()
        for (i in 0 until content.length()) {
            val b = content.getJSONObject(i)
            when (b.optString("type")) {
                "text" -> text.append(b.optString("text"))
                "tool_use" -> calls += ToolCall(
                    b.getString("id"), b.getString("name"),
                    b.optJSONObject("input") ?: JSONObject()
                )
            }
        }
        return Reply(text.toString().trim(), calls, json.optString("stop_reason", null))
    }

    // ------------------------------------------------------------------ OpenAI-compatible

    private fun sendOpenAi(
        provider: Provider,
        apiKey: String,
        model: String,
        system: String,
        turns: List<Turn>,
        tools: JSONArray
    ): Reply {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", system))

        for (t in turns) {
            when (t) {
                is Turn.User -> messages.put(JSONObject().put("role", "user").put("content", t.text))
                is Turn.Assistant -> {
                    val m = JSONObject().put("role", "assistant")
                    m.put("content", if (t.text.isBlank()) JSONObject.NULL else t.text)
                    if (t.toolCalls.isNotEmpty()) {
                        val arr = JSONArray()
                        t.toolCalls.forEach { c ->
                            arr.put(
                                JSONObject()
                                    .put("id", c.id)
                                    .put("type", "function")
                                    .put("function", JSONObject()
                                        .put("name", c.name)
                                        .put("arguments", c.input.toString()))
                            )
                        }
                        m.put("tool_calls", arr)
                    }
                    messages.put(m)
                }
                is Turn.ToolResults -> t.results.forEach { r ->
                    messages.put(
                        JSONObject()
                            .put("role", "tool")
                            .put("tool_call_id", r.id)
                            .put("content", r.content)
                    )
                }
            }
        }

        // Convert Anthropic-style tool schemas to OpenAI function tools.
        val openAiTools = JSONArray()
        for (i in 0 until tools.length()) {
            val t = tools.getJSONObject(i)
            openAiTools.put(
                JSONObject()
                    .put("type", "function")
                    .put("function", JSONObject()
                        .put("name", t.getString("name"))
                        .put("description", t.optString("description", ""))
                        .put("parameters", t.getJSONObject("input_schema")))
            )
        }

        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("temperature", 0.2)
            .put("messages", messages)
            .put("tools", openAiTools)
            .put("tool_choice", "auto")

        val headers = mutableMapOf("authorization" to "Bearer $apiKey")
        if (provider == Provider.OPENROUTER) {
            headers["http-referer"] = "https://github.com/mobile-ai-assistant"
            headers["x-title"] = "Mobile AI Assistant"
        }

        val json = post(provider.baseUrl, body, headers)

        val choice = json.optJSONArray("choices")?.optJSONObject(0)
        val message = choice?.optJSONObject("message")
        val text = message?.optString("content").orEmpty().let { if (it == "null") "" else it }.trim()
        val calls = mutableListOf<ToolCall>()
        val rawCalls = message?.optJSONArray("tool_calls")
        if (rawCalls != null) {
            for (i in 0 until rawCalls.length()) {
                val c = rawCalls.getJSONObject(i)
                val fn = c.optJSONObject("function") ?: continue
                val argsRaw = fn.optString("arguments", "{}")
                val args = runCatching { JSONObject(if (argsRaw.isBlank()) "{}" else argsRaw) }
                    .getOrElse { JSONObject() }
                calls += ToolCall(c.optString("id", "call_$i"), fn.optString("name"), args)
            }
        }
        return Reply(text, calls, choice?.optString("finish_reason", null))
    }

    // ------------------------------------------------------------------ transport

    private fun post(url: String, body: JSONObject, headers: Map<String, String>): JSONObject {
        val conn = (URL(url).openConnection() as HttpsURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()

            if (status !in 200..299) {
                val msg = runCatching {
                    val j = JSONObject(raw)
                    j.optJSONObject("error")?.optString("message")
                        ?: j.optString("message")
                }.getOrNull() ?: raw.take(300)
                Log.w(TAG, "HTTP $status from ${conn.url.host}")
                throw ApiException(describe(status, msg), status)
            }
            return JSONObject(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun describe(status: Int, msg: String?): String = when (status) {
        401 -> "المفتاح غير صحيح أو منتهي. تحقق منه في الإعدادات. (Invalid API key)"
        402 -> "الرصيد خلص. جرّب مزوّد مجاني من الإعدادات. (Insufficient credit)"
        403 -> "المفتاح لا يملك صلاحية لهذا الموديل."
        404 -> "الموديل غير متاح. اختر موديل آخر من الإعدادات."
        429 -> "تجاوزت الحد المسموح مؤقتًا. استنى شوية أو غيّر الموديل."
        in 500..599 -> "خطأ في الخادم، حاول لاحقًا."
        else -> "خطأ $status: ${msg ?: ""}"
    }.let { base -> if (base.length > 220) base.take(220) else base }

    private const val TAG = "UniversalClient"

    /** Kept for source compatibility with the old Anthropic-only client. */
    class LegacyBlock
}
