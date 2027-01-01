package com.mobileai.assistant.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Minimal Claude Messages API client — no SDK dependency, one HTTPS POST per turn.
 * Docs: https://docs.claude.com/en/api/messages
 */
class AnthropicClient {

    class ApiException(message: String, val status: Int = 0) : Exception(message)

    sealed class Block {
        data class ToolUse(val id: String, val name: String, val input: JSONObject) : Block()
        data class ToolResult(val toolUseId: String, val content: String) : Block()
        data class Text(val text: String) : Block()
    }

    data class Reply(val text: String, val toolUses: List<Block.ToolUse>, val stopReason: String?)

    /** Sends one message; the caller loops: execute toolUses, append results, send again. */
    suspend fun send(
        apiKey: String,
        model: String,
        system: String,
        messages: JSONArray,
        tools: JSONArray
    ): Reply = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", system)
            .put("messages", messages)
            .put("tools", tools)

        val conn = (URL(ENDPOINT).openConnection() as HttpsURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
            setRequestProperty("anthropic-dangerous-direct-browser-access", "true")
        }

        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()

            if (status !in 200..299) {
                val msg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull() ?: raw.take(300)
                Log.w(TAG, "API error $status")
                throw ApiException(describe(status, msg), status)
            }

            val json = JSONObject(raw)
            val stopReason = json.optString("stop_reason", null)
            val content = json.optJSONArray("content") ?: JSONArray()
            val text = StringBuilder()
            val toolUses = mutableListOf<Block.ToolUse>()
            for (i in 0 until content.length()) {
                val b = content.getJSONObject(i)
                when (b.optString("type")) {
                    "text" -> text.append(b.optString("text"))
                    "tool_use" -> toolUses += Block.ToolUse(
                        b.getString("id"),
                        b.getString("name"),
                        b.optJSONObject("input") ?: JSONObject()
                    )
                }
            }
            Reply(text.toString().trim(), toolUses, stopReason)
        } finally {
            conn.disconnect()
        }
    }

    private fun describe(status: Int, msg: String?): String = when (status) {
        401 -> "مفتاح API غير صحيح. تحقق منه في الإعدادات. (Invalid API key)"
        403 -> "المفتاح لا يملك صلاحية لهذا الموديل."
        404 -> "الموديل غير متاح لهذا المفتاح. جرّب موديل آخر من الإعدادات."
        429 -> "تم تجاوز الحد المسموح مؤقتًا، حاول بعد قليل."
        in 500..599 -> "خطأ في خادم Anthropic، حاول لاحقًا."
        else -> "خطأ $status: ${msg ?: ""}"
    }

    companion object {
        private const val TAG = "AnthropicClient"
        private const val ENDPOINT = "https://api.anthropic.com/v1/messages"
    }
}
