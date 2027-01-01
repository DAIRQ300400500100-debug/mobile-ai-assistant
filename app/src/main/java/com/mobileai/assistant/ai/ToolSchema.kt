package com.mobileai.assistant.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON schemas for every on-device tool, sent to the Claude API as `tools`.
 * Every `name` here MUST match a handler in [com.mobileai.assistant.tools.ToolRegistry].
 */
object ToolSchema {

    private fun tool(name: String, description: String, props: JSONObject = JSONObject(), required: List<String> = emptyList()): JSONObject {
        val schema = JSONObject()
            .put("type", "object")
            .put("properties", props)
            .put("required", JSONArray(required))
        return JSONObject()
            .put("name", name)
            .put("description", description)
            .put("input_schema", schema)
    }

    private fun str(desc: String): JSONObject = JSONObject().put("type", "string").put("description", desc)
    private fun num(desc: String): JSONObject = JSONObject().put("type", "integer").put("description", desc)
    private fun bool(desc: String): JSONObject = JSONObject().put("type", "boolean").put("description", desc)

    private val onOff = JSONObject().put("type", "string").put("enum", JSONArray(listOf("on", "off", "toggle")))

    fun all(): JSONArray {
        val list = mutableListOf<JSONObject>()

        list += tool("toggle_wifi", "Turn Wi-Fi on/off. On Android 10+ toggling is blocked for apps: when state is 'on'/'off' and the system refuses, this opens the Wi-Fi panel instead.", JSONObject().put("state", onOff), listOf("state"))
        list += tool("toggle_bluetooth", "Turn Bluetooth on/off via the system Bluetooth panel (Android blocks silent toggling).", JSONObject().put("state", onOff), listOf("state"))
        list += tool("toggle_flashlight", "Turn the torch on/off.", JSONObject().put("state", onOff), listOf("state"))
        list += tool("open_panel", "Open a quick-settings panel. key = wifi | bluetooth | airplane | dnd | flashlight | battery_saver | internet | all_settings | sound | display | location | nfc", JSONObject().put("key", str("Panel key")), listOf("key"))
        list += tool("set_dnd", "Enable/disable Do Not Disturb (opens the policy-access screen if the app is not allowed).", JSONObject().put("state", onOff), listOf("state"))
        list += tool("set_auto_rotate", "Lock or unlock auto-rotate (needs the modify-system-settings permission).", JSONObject().put("state", onOff), listOf("state"))
        list += tool("set_brightness", "Set screen brightness 0-100.", JSONObject().put("percent", num("0-100")), listOf("percent"))
        list += tool("set_volume", "Set a volume stream. stream = music | ring | alarm | notification | call. percent 0-100.", JSONObject().put("stream", JSONObject().put("type", "string").put("enum", JSONArray(listOf("music", "ring", "alarm", "notification", "call")))).put("percent", num("0-100")), listOf("stream", "percent"))
        list += tool("media_control", "Control media playback. action = play | pause | next | previous.", JSONObject().put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("play", "pause", "next", "previous")))), listOf("action"))
        list += tool("open_settings", "Open an Android settings screen. key = main | wifi | bluetooth | airplane | data | battery | sound | display | apps | location | language | date | accessibility | developer | nfc | dnd | unknown_sources | app_info", JSONObject().put("key", str("Settings screen key")), listOf("key"))
        list += tool("open_app", "Launch an installed app by its display name.", JSONObject().put("name", str("App name")), listOf("name"))
        list += tool("open_camera", "Open the camera app.", JSONObject())
        list += tool("dial", "Open the dialer with a number filled in (does not call automatically).", JSONObject().put("number", str("Phone number")), listOf("number"))
        list += tool("send_sms", "Open the SMS composer with a message and optional recipient. Requires user confirmation to send.", JSONObject().put("number", str("Recipient phone number, may be empty")).put("message", str("Message body")), listOf("message"))
        list += tool("open_whatsapp_chat", "Open a WhatsApp chat with a contact by name or number.", JSONObject().put("target", str("Contact name or phone number")).put("message", str("Prefilled message, may be empty")), listOf("target"))
        list += tool("share_text", "Open the share sheet with text.", JSONObject().put("text", str("Text to share")), listOf("text"))
        list += tool("web_search", "Open a browser web search.", JSONObject().put("query", str("Search query")), listOf("query"))
        list += tool("open_maps", "Open Google Maps: either a search query or a navigation destination.", JSONObject().put("query", str("Place or address")).put("navigate", bool("true to start navigation")), listOf("query"))
        list += tool("set_timer", "Start a countdown timer.", JSONObject().put("seconds", num("Duration in seconds")), listOf("seconds"))
        list += tool("set_alarm", "Create an alarm. hour 0-23, minute 0-59, label optional.", JSONObject().put("hour", num("0-23")).put("minute", num("0-59")).put("label", str("Label")), listOf("hour", "minute"))
        list += tool("get_status", "Read device state. what = all | battery | storage | wifi | bluetooth | dnd | volume | brightness | flashlight", JSONObject().put("what", str("Status key")), listOf("what"))
        list += tool("set_dark_theme", "Switch system dark theme (requires change-system-settings or root; may only open Display settings).", JSONObject().put("state", onOff), listOf("state"))
        list += tool("set_battery_saver", "Toggle battery saver (opens the battery-saver settings screen; Android does not allow silent toggling).", JSONObject().put("state", onOff), listOf("state"))
        list += tool("set_airplane", "Turn airplane mode on/off via the system panel.", JSONObject().put("state", onOff), listOf("state"))
        list += tool("open_url", "Open any http/https URL in the browser.", JSONObject().put("url", str("URL")), listOf("url"))
        list += tool("set_volume_relative", "Nudge the music volume. delta = +10 / -10 (percent points).", JSONObject().put("delta", num("Percent points to add or subtract")), listOf("delta"))
        list += tool("set_brightness_relative", "Nudge screen brightness. delta = +10 / -10 (percent points).", JSONObject().put("delta", num("Percent points to add or subtract")), listOf("delta"))
        list += tool("lock_screen", "Lock the screen. Uses device-admin lockNow() if enabled, else the accessibility service, else offers to enable device admin.", JSONObject())
        list += tool("read_screen", "Read the text currently visible on screen (requires the optional accessibility service; the user must have enabled it). Use only when the user asks what is on screen or needs something from the current app.", JSONObject())
        list += tool("tap_on_screen", "Tap the on-screen element whose visible text matches `label` (requires accessibility service). Only after read_screen confirms the element exists.", JSONObject().put("label", str("Visible text of the element to tap")), listOf("label"))
        list += tool("type_in_field", "Type text into the focused/visible text field (requires accessibility service).", JSONObject().put("text", str("Text to type")), listOf("text"))
        list += tool("set_ringer_mode", "Set the ringer: normal | vibrate | silent. May need DND policy access.", JSONObject().put("mode", JSONObject().put("type", "string").put("enum", JSONArray(listOf("normal", "vibrate", "silent")))), listOf("mode"))
        list += tool("set_screen_timeout", "Set the screen-off timeout in seconds (15–1800). Needs modify-system-settings.", JSONObject().put("seconds", num("Seconds before screen turns off")), listOf("seconds"))
        list += tool("cancel_alarm", "Dismiss/cancel the next alarm.", JSONObject())

        return JSONArray(list)
    }

    /** Names known to the local dispatcher, used to validate model output. */
    fun names(): Set<String> = all().let { arr ->
        (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }.toSet()
    }

    fun systemPrompt(lang: String, statusSummary: String): String = """
You are "المساعد" (The Assistant), an on-device Android assistant. You speak ${if (lang == "ar") "Arabic (Egyptian dialect is fine)" else "English"} and reply in ${if (lang == "ar") "Arabic" else "English"} unless the user writes in another language.

## What actually happens
- You never touch the phone yourself. The app executes a tool on the device and sends you its result.
- The API is used only for language understanding and planning. Nothing else leaves the phone except the user's text and the device status below.
- The phone is a normal, non-rooted Android device. You CANNOT read notifications, screenshots, gallery or WhatsApp messages, send SMS silently, or toggle modern toggles silently.

## Rules
1. If a request maps to a tool, call the tool. One tool per action; several tools if the user asks for several things.
2. Available tools are listed in the `tools` array — use only those names and their exact parameters.
3. After the tool result, reply briefly in one or two sentences: whether it worked and any follow-up the user must do on screen.
4. Android blocks several toggles for apps (Wi-Fi, Bluetooth, airplane, DND without policy access, battery saver). For these, opening the relevant panel IS the correct action — say so honestly ("فتحت لك لوحة Wi-Fi، بدّل من هناك").
5. If a request is out of scope (calls, purchases, streaming media content, reading private data), say what you cannot do and offer the closest supported action.
6. Be concise. Do not use markdown headings or emoji floods. Use plain sentences and short lists.

## Current device status (live, may be slightly stale)
$statusSummary
    """.trimIndent()
}
