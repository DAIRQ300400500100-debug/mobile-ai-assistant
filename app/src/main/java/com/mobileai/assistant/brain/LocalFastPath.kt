package com.mobileai.assistant.brain

import com.mobileai.assistant.util.Arabic
import org.json.JSONObject

/**
 * Offline intent parser: common Arabic (Egyptian) and English commands are executed
 * without a network round trip. Anything not recognised returns null and the caller
 * falls back to Claude for planning.
 *
 * Pure Kotlin (no Android imports) so it can be unit-tested on the JVM.
 */
object LocalFastPath {

    data class Command(val tool: String, val input: JSONObject, val spoken: String?) {
        fun args(vararg kv: Pair<String, Any?>): Command {
            kv.forEach { (k, v) -> if (v != null) input.put(k, v) }
            return this
        }
    }

    private fun cmd(tool: String, spoken: String? = null) = Command(tool, JSONObject(), spoken)

    // ---- keyword banks (already normalised: ة→ه, أ→ا, ى→ي) ----
    private val FLASHLIGHT = listOf("كشاف", "الكشاف", "النور", "خط البط", "لمبه", "فلاش", "flashlight", "torch", "light")
    private val WIFI = listOf("واي فاي", "wifi", "wi-fi", "الواي", "الشبكه", "النت", "وايفاي")
    private val BLUETOOTH = listOf("بلوتوث", "bluetooth")
    private val AIRPLANE = listOf("طيران", "طيران", "airplane", "flight mode")
    private val DND = listOf("عدم الازعاج", "متزعجش", "صامت", "dnd", "do not disturb", "dont disturb")
    private val ROTATE = listOf("دوران", "تلقايي", "autorotate", "auto rotate", "rotation")
    private val BATTERY_SAVER = listOf("توفير الطاقه", "موفر الطاقه", "battery saver", "powersave")
    private val VOLUME = listOf("صوت", "volume", "sound")
    private val BRIGHTNESS = listOf("سطوع", "brightness", "الشمعه")
    private val BATTERY = listOf("بطاريه", "الشحن", "battery", "charge level")
    private val STORAGE = listOf("مساحه", "storage", "ذاكره", "الميموري")
    private val TIMER = listOf("مؤقت", "timer", "عد تنازلي", "countdown")
    private val ALARM = listOf("منبه", "alarm", "صحيني", "نبهني")
    private val CAMERA = listOf("كاميرا", "الكاميرا", "camera", "صوريني", "خد صوره")
    private val CALL = listOf("اتصل", "كلم", "call", "dial", "رن على")
    private val SMS = listOf("رساله", "sms", "message", "ابعت لل")
    private val WHATSAPP = listOf("واتس", "whatsapp", "whats app")
    private val MAPS = listOf("خرايط", "خريطه", "maps", "اتجاهات", "وصلني", "navigate", "دلني")
    private val SEARCH = listOf("دور على", "ابحث", "بحث", "search", "google", "جوجل", "قوليلي")
    private val SETTINGS = listOf("اعدادات", "settings", "ضبط")
    private val SHARE = listOf("شارك", "share")
    private val MEDIA = listOf("شغل", "بلاي", "play", "باز", "pause", "وقف", "next", "التالي", "السابق", "previous")
    private val DARK = listOf("دارك", "الوضع الليلي", "dark", "night mode", "تيم مظلم")
    private val OPEN_APP = listOf("افتح", "شغل تطبيق", "open", "launch", "start", "هات")

    private val UP = listOf("شغل", "افتح", "on", "enable", "شغلي", "فعل", "خلي")
    private val DOWN = listOf("قفل", "اقفل", "اقفلي", "off", "disable", "اطفي", "بطل", "الغي", "close", "اوقف")
    private val TOGGLE = listOf("بدل", "toggle", "العكس", "اعكس")

    /**
     * Arabic attaches prefixes (ال، ب، و، لل، اللي…) to the word, so a strict word
     * boundary never matches "صوت" inside "الصوت". Tokens are compared by allowing
     * up to three prefix letters (clitics are 1–3 chars), and English words must
     * still respect word boundaries so "on" does not match "phone".
     */
    private fun hasAny(text: String, words: List<String>): Boolean {
        val tokens = text.split(' ')
        return words.any { w ->
            // Keyword banks are written naturally; normalise them the same way as input.
            val key = Arabic.normalize(w.trim())
            if (key.isEmpty()) return@any false
            tokens.any { tok ->
                tok == key ||
                    tok.startsWith(key) && tok.length - key.length <= 3 ||
                    tok.endsWith(key) && tok.length - key.length <= 3 ||
                    (key.length >= 4 && tok.contains(key))
            } || (key.length >= 4 && Arabic.isArabic(key) && text.contains(key))
        }
    }

    private fun stateWord(text: String): String? = when {
        hasAny(text, DOWN) -> "off"
        hasAny(text, TOGGLE) -> "toggle"
        hasAny(text, UP) -> "on"
        else -> null
    }

    fun parse(raw: String, lang: String): Command? {
        if (raw.isBlank()) return null
        val t = Arabic.replaceSpelledNumbers(Arabic.normalize(raw))

        // ---------- read state (most specific first) ----------
        if (hasAny(t, BATTERY) && !hasAny(t, BATTERY_SAVER)) return cmd("get_status").args("what" to "battery")
        if (hasAny(t, STORAGE)) return cmd("get_status").args("what" to "storage")
        if (t.contains("اقرا الشاشه") || t.contains("اقرء الشاشه") || t.contains("read the screen") || t.contains("read screen"))
            return cmd("read_screen")
        val asksValue = isQuestion(t) && Arabic.firstNumber(t) == null && relative(t) == null
        if (t.contains("درجه الصوت") || (hasAny(t, VOLUME) && asksValue) || t.contains("volume level"))
            return cmd("get_status").args("what" to if (hasAny(t, BRIGHTNESS)) "brightness" else "volume")
        if (hasAny(t, BRIGHTNESS) && asksValue) return cmd("get_status").args("what" to "brightness")
        if (hasAny(t, DND) && isQuestion(t)) return cmd("get_status").args("what" to "dnd")
        if (hasAny(t, WIFI) && asksValue) return cmd("get_status").args("what" to "wifi")
        if (hasAny(t, BLUETOOTH) && asksValue) return cmd("get_status").args("what" to "bluetooth")
        if (t == "حاله" || t == "status" || t.contains("كل حاجه") || t.contains("حاله الجهاز"))
            return cmd("get_status").args("what" to "all")

        // ---------- timers & alarms ----------
        if (hasAny(t, TIMER)) {
            val seconds = parseDurationSeconds(t)
            if (seconds != null && seconds > 0) return cmd("set_timer").args("seconds" to seconds)
        }
        if (hasAny(t, ALARM)) {
            val hm = parseHourMinute(t)
            if (hm != null) return cmd("set_alarm").args("hour" to hm.first, "minute" to hm.second, "label" to "")
        }

        // ---------- volume / brightness values ----------
        if (hasAny(t, VOLUME)) {
            val pct = Arabic.firstNumber(t)
            if (pct != null) {
                val stream = when {
                    t.contains("رنه") || t.contains("ring") -> "ring"
                    t.contains("الارم") || t.contains("منبه") || t.contains("alarm") -> "alarm"
                    t.contains("اشعار") || t.contains("notification") -> "notification"
                    else -> "music"
                }
                return cmd("set_volume").args("stream" to stream, "percent" to pct.coerceIn(0, 100))
            }
            val rel = relative(t)
            if (rel != null) return cmd("set_volume_relative").args("delta" to rel)
        }
        if (hasAny(t, BRIGHTNESS)) {
            val pct = Arabic.firstNumber(t)
            if (pct != null) return cmd("set_brightness").args("percent" to pct.coerceIn(0, 100))
            val rel = relative(t)
            if (rel != null) return cmd("set_brightness_relative").args("delta" to rel)
        }

        // ---------- toggles ----------
        if (hasAny(t, FLASHLIGHT)) return cmd("toggle_flashlight").args("state" to (stateWord(t) ?: if (isQuestion(t)) "toggle" else "toggle"))
        if (hasAny(t, WIFI)) {
            if (containsWord(t, "اعدادات") || t.contains("panel") || t.contains("لوحه"))
                return cmd("open_panel").args("key" to "wifi")
            return cmd("toggle_wifi").args("state" to (stateWord(t) ?: "toggle"))
        }
        if (hasAny(t, BLUETOOTH)) {
            if (containsWord(t, "اعدادات")) return cmd("open_settings").args("key" to "bluetooth")
            return cmd("toggle_bluetooth").args("state" to (stateWord(t) ?: "toggle"))
        }
        if (hasAny(t, AIRPLANE)) return cmd("set_airplane").args("state" to (stateWord(t) ?: "toggle"))
        if (hasAny(t, DND)) return cmd("set_dnd").args("state" to (stateWord(t) ?: "toggle"))
        if (hasAny(t, ROTATE)) return cmd("set_auto_rotate").args("state" to (stateWord(t) ?: "toggle"))
        if (hasAny(t, BATTERY_SAVER)) return cmd("set_battery_saver").args("state" to (stateWord(t) ?: "toggle"))
        if (hasAny(t, DARK)) return cmd("set_dark_theme").args("state" to (stateWord(t) ?: "toggle"))

        // ---------- media ----------
        if (t.contains("الشاشه") || t.contains("screen")) {
            if (t.contains("قفل") || t.contains("lock") || t.contains("اقفل")) return cmd("lock_screen")
        }
        if (hasAny(t, MEDIA) && t.split(' ').size <= 4) {
            when {
                t.contains("التالي") || t.contains("next") -> return cmd("media_control").args("action" to "next")
                t.contains("السابق") || t.contains("previous") -> return cmd("media_control").args("action" to "previous")
                t.contains("وقف") || t.contains("باز") || t.contains("pause") -> return cmd("media_control").args("action" to "pause")
                t.contains("شغل") || t.contains("play") -> return cmd("media_control").args("action" to "play")
            }
        }

        // ---------- launches ----------
        if (hasAny(t, CAMERA)) return cmd("open_camera")
        if (hasAny(t, CALL)) {
            val number = Regex("[+0-9][0-9\\s\\-]{6,}").find(t)?.value
            val name = if (number == null) afterKeyword(t, CALL) else null
            return cmd("dial").args("number" to (number ?: name ?: ""))
        }
        if (hasAny(t, WHATSAPP)) {
            val rest = afterKeyword(t, WHATSAPP) ?: ""
            val target = rest.substringBefore("قول").substringBefore("اكتب")
                .replace(Regex("^(مع|لـ|ل|الي|لل)\\s+"), "")
                .replace(Regex("(محادثه|شات|chat)\\s*"), "")
                .trim()
            val wantsChat = target.isNotBlank() || t.contains("محادثه") || t.contains("شات") ||
                t.contains("كلم") || t.contains("ابعت") || t.contains("chat") || t.contains("message")
            if (!wantsChat) {
                // Bare "افتح واتساب" — open the app, then offer the chat follow-up.
                return cmd("open_app", "فتحت واتساب. لو عايز محادثة مع حد قولي: افتح محادثة واتساب مع [الاسم].")
                    .args("name" to "واتساب")
            }
            val message = if (rest.contains("قول") || rest.contains("اكتب")) rest.substringAfter("قول", rest).substringAfter("اكتب", rest).trim() else ""
            return cmd("open_whatsapp_chat").args("target" to target, "message" to message)
        }
        if (hasAny(t, SMS)) {
            val number = Regex("[+0-9][0-9\\s\\-]{6,}").find(t)?.value ?: ""
            val msg = afterKeyword(t, listOf("قول", "مكتوب", "يقول")).orEmpty()
            return cmd("send_sms").args("number" to number, "message" to msg)
        }
        if (hasAny(t, MAPS)) {
            val q = afterKeyword(t, MAPS).orEmpty()
            return cmd("open_maps").args("query" to q, "navigate" to (t.contains("وصلني") || t.contains("navigate")))
        }
        if (hasAny(t, SETTINGS)) {
            val key = settingsKey(t) ?: "main"
            return cmd("open_settings").args("key" to key)
        }
        if (hasAny(t, SEARCH)) {
            val q = afterKeyword(t, SEARCH).orEmpty()
            if (q.isNotBlank()) return cmd("web_search").args("query" to q)
        }
        if (hasAny(t, SHARE)) {
            val text = afterKeyword(t, SHARE).orEmpty()
            if (text.isNotBlank()) return cmd("share_text").args("text" to text)
        }
        if (hasAny(t, OPEN_APP)) {
            val name = afterKeyword(t, OPEN_APP) ?: return null
            val clean = name.replace(Regex("^(تطبيق|ابليكيشن|app)\\s+"), "").trim()
            if (clean.isNotBlank() && clean.length in 2..40) return cmd("open_app").args("name" to clean)
        }
        return null
    }

    // ---------- helpers ----------

    private fun containsWord(text: String, w: String) = Regex("(^|\\s)${Regex.escape(w)}(\\s|$)").containsMatchIn(text)

    private fun isQuestion(t: String): Boolean {
        val raw = t
        return raw.contains("كام") || raw.contains("قد ايه") || raw.contains("ايه") || raw.contains("كم")
            || raw.contains("what") || raw.contains("how") || raw.contains("is ") || raw.contains("قولي")
            || raw.contains("الحاله") || raw.contains("مين") || raw.contains("?") || raw.contains("بأي") || raw.contains("باي")
    }

    private fun relative(t: String): Int? = when {
        t.contains("زود") || t.contains("علي") || t.contains("ارفع") || t.contains("up") || t.contains("زياده") -> 10
        t.contains("قلل") || t.contains("وطي") || t.contains("نزل") || t.contains("down") || t.contains("تقليل") -> -10
        t.contains("اخر درجه") || t.contains("max") -> 1000 // caller clamps to max
        t.contains("اخفض") || t.contains("min") || t.contains("بدون صوت") || t.contains("اسكت") -> -1000
        else -> null
    }

    /**
     * Text after the keyword *token* (not just after the keyword substring), so
     * "واتساب" consumes the whole word and not only "واتس".
     */
    private fun afterKeyword(t: String, words: List<String>): String? {
        for (rawWord in words) {
            val w = Arabic.normalize(rawWord)
            // Match a full token that starts with (or equals) the keyword.
            val m = Regex("(^|\\s)(\\S*${Regex.escape(w)}\\S*)(\\s|$)").find(t) ?: continue
            val end = m.range.last - if (m.groupValues[3] == " ") 1 else 0
            val rest = t.substring(end + 1)
                .replace(Regex("^(لي|لى|علي|مع|ل|الي|لل|about|for|to)\\s+"), "")
                .trim()
            if (rest.isNotBlank()) return rest
        }
        return null
    }

    fun parseDurationSeconds(t: String): Int? {
        val m = Regex("(\\d+)\\s*(ثانيه|ثواني|second|seconds|sec)").find(t)
        val mi = Regex("(\\d+)\\s*(دقيقه|دقايق|دقائق|minute|minutes|min)").find(t)
        val h = Regex("(\\d+)\\s*(ساعه|ساعات|hour|hours|hr)").find(t)
        var total = 0
        mi?.let { total += it.groupValues[1].toInt() * 60 }
        h?.let { total += it.groupValues[1].toInt() * 3600 }
        if (m != null && mi == null && h == null) total = m.groupValues[1].toInt()
        else if (m != null && (mi != null || h != null)) total += m.groupValues[1].toInt()
        return if (total > 0) total else null
    }

    fun parseHourMinute(t: String): Pair<Int, Int>? {
        val explicit = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})").find(t)
        if (explicit != null) {
            return explicit.groupValues[1].toInt().coerceIn(0, 23) to explicit.groupValues[2].toInt().coerceIn(0, 59)
        }
        val bare = Regex("(\\d{1,2})").find(t)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val pm = t.contains("بعد الظهر") || t.contains("مساء") || t.contains("مصر") || t.contains("pm") || t.contains("ليل")
        val am = t.contains("صباح") || t.contains("am")
        var hour = bare
        if (pm && hour < 12) hour += 12
        if (am && hour == 12) hour = 0
        return hour.coerceIn(0, 23) to 0
    }

    private fun settingsKey(t: String): String? = when {
        t.contains("واي") || t.contains("wifi") -> "wifi"
        t.contains("بلوتوث") || t.contains("bluetooth") -> "bluetooth"
        t.contains("طيران") || t.contains("airplane") -> "airplane"
        t.contains("بيانات") || t.contains("data") -> "data"
        t.contains("بطاريه") || t.contains("battery") -> "battery"
        t.contains("صوت") || t.contains("sound") -> "sound"
        t.contains("شاشه") || t.contains("display") -> "display"
        t.contains("تطبيق") || t.contains("apps") -> "apps"
        t.contains("لوكيشن") || t.contains("ملاحه") || t.contains("location") -> "location"
        t.contains("لغه") || t.contains("language") -> "language"
        t.contains("تاريخ") || t.contains("date") -> "date"
        t.contains("تاسيليتي") || t.contains("accessibility") -> "accessibility"
        t.contains("مطور") || t.contains("developer") -> "developer"
        else -> null
    }
}
