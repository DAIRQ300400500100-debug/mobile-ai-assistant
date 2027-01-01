package com.mobileai.assistant

import com.mobileai.assistant.brain.LocalFastPath
import com.mobileai.assistant.util.Arabic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicNormalizeTest {

    @Test
    fun `alef variants unify`() {
        assertEquals(Arabic.normalize("أفتح"), Arabic.normalize("افتح"))
        assertEquals(Arabic.normalize("إضاءة"), Arabic.normalize("اضاءه"))
    }

    @Test
    fun `ta marbuta unifies with ha`() {
        assertEquals("شاشه", Arabic.normalize("شاشة"))
    }

    @Test
    fun `diacritics are stripped`() {
        assertEquals("الصوت", Arabic.normalize("الصَّوْت"))
    }

    @Test
    fun `arabic indic digits convert`() {
        assertEquals("30", Arabic.normalize("٣٠"))
        assertEquals("30", Arabic.normalize("۳۰"))
    }

    @Test
    fun `presentation forms decompose`() {
        // U+FEFB is the isolated lam-alef
        val result = Arabic.normalize("\uFEFB")
        assertTrue(result.isNotEmpty())
        assertTrue("should become alef+lam: $result", result.contains("ا") && result.contains("ل"))
    }

    @Test
    fun `punctuation becomes space`() {
        assertEquals("الصوت ٣٠", Arabic.normalize("الصوت، ٣٠").replace("30", "٣٠"))
    }

    @Test
    fun `spelled numbers replace`() {
        assertEquals("مؤقت 5 دقايق", Arabic.replaceSpelledNumbers("مؤقت خمسه دقايق"))
    }

    @Test
    fun `detects arabic`() {
        assertTrue(Arabic.isArabic("شغل الكشاف"))
        assertTrue(!Arabic.isArabic("turn on light"))
    }
}

class LocalFastPathTest {

    private fun parse(s: String) = LocalFastPath.parse(s, "ar")

    @Test
    fun `flashlight on`() {
        val c = parse("شغّل الكشاف")!!
        assertEquals("toggle_flashlight", c.tool)
        assertEquals("on", c.input.getString("state"))
    }

    @Test
    fun `flashlight off`() {
        val c = parse("اقفل الكشاف")!!
        assertEquals("toggle_flashlight", c.tool)
        assertEquals("off", c.input.getString("state"))
    }

    @Test
    fun `flashlight english`() {
        val c = parse("turn on the flashlight")!!
        assertEquals("toggle_flashlight", c.tool)
        assertEquals("on", c.input.getString("state"))
    }

    @Test
    fun `battery status`() {
        val c = parse("البطارية كام؟")!!
        assertEquals("get_status", c.tool)
        assertEquals("battery", c.input.getString("what"))
    }

    @Test
    fun `storage status`() {
        val c = parse("فاضل مساحة كام في الموبايل")!!
        assertEquals("get_status", c.tool)
        assertEquals("storage", c.input.getString("what"))
    }

    @Test
    fun `volume absolute`() {
        val c = parse("الصوت 30")!!
        assertEquals("set_volume", c.tool)
        assertEquals(30, c.input.getInt("percent"))
    }

    @Test
    fun `volume absolute arabic digits`() {
        val c = parse("خلي الصوت ٤٥")!!
        assertEquals("set_volume", c.tool)
        assertEquals(45, c.input.getInt("percent"))
    }

    @Test
    fun `volume relative up`() {
        val c = parse("علي الصوت")!!
        assertEquals("set_volume_relative", c.tool)
        assertEquals(10, c.input.getInt("delta"))
    }

    @Test
    fun `brightness absolute`() {
        val c = parse("السطوع 20")!!
        assertEquals("set_brightness", c.tool)
        assertEquals(20, c.input.getInt("percent"))
    }

    @Test
    fun `wifi toggle`() {
        val c = parse("اقفل الواي فاي")!!
        assertEquals("toggle_wifi", c.tool)
        assertEquals("off", c.input.getString("state"))
    }

    @Test
    fun `wifi question goes to status`() {
        val c = parse("انا متصل بأي واي فاي؟")!!
        assertEquals("get_status", c.tool)
        assertEquals("wifi", c.input.getString("what"))
    }

    @Test
    fun `bluetooth panel`() {
        val c = parse("شغل البلوتوث")!!
        assertEquals("toggle_bluetooth", c.tool)
        assertEquals("on", c.input.getString("state"))
    }

    @Test
    fun `airplane on`() {
        val c = parse("شغل وضع الطيران")!!
        assertEquals("set_airplane", c.tool)
        assertEquals("on", c.input.getString("state"))
    }

    @Test
    fun `dnd on`() {
        val c = parse("فعّل عدم الإزعاج")!!
        assertEquals("set_dnd", c.tool)
        assertEquals("on", c.input.getString("state"))
    }

    @Test
    fun `auto rotate off`() {
        val c = parse("اقفل الدوران التلقائي")!!
        assertEquals("set_auto_rotate", c.tool)
        assertEquals("off", c.input.getString("state"))
    }

    @Test
    fun `battery saver`() {
        val c = parse("شغل توفير الطاقة")!!
        assertEquals("set_battery_saver", c.tool)
        assertEquals("on", c.input.getString("state"))
    }

    @Test
    fun `timer minutes`() {
        val c = parse("حط مؤقت 5 دقايق")!!
        assertEquals("set_timer", c.tool)
        assertEquals(300, c.input.getInt("seconds"))
    }

    @Test
    fun `timer spelled number`() {
        val c = parse("مؤقت عشر دقايق")!!
        assertEquals("set_timer", c.tool)
        assertEquals(600, c.input.getInt("seconds"))
    }

    @Test
    fun `timer seconds`() {
        val c = parse("مؤقت 30 ثانية")!!
        assertEquals("set_timer", c.tool)
        assertEquals(30, c.input.getInt("seconds"))
    }

    @Test
    fun `alarm time`() {
        val c = parse("نبهني الساعة 7")!!
        assertEquals("set_alarm", c.tool)
        assertEquals(7, c.input.getInt("hour"))
        assertEquals(0, c.input.getInt("minute"))
    }

    @Test
    fun `open app`() {
        val c = parse("افتح واتساب")!!
        assertEquals("open_app", c.tool)
        assertEquals("واتساب", c.input.getString("name"))
    }

    @Test
    fun `whatsapp with a person opens the chat`() {
        val c = parse("افتح محادثة واتساب مع أحمد")!!
        assertEquals("open_whatsapp_chat", c.tool)
        assertEquals("احمد", com.mobileai.assistant.util.Arabic.normalize(c.input.getString("target")))
    }

    @Test
    fun `whatsapp draft message`() {
        val c = parse("ابعت واتساب لمحمد قول أنا جاي")!!
        assertEquals("open_whatsapp_chat", c.tool)
        assertTrue(c.input.getString("target").isNotBlank())
        assertTrue(c.input.getString("message").isNotBlank())
    }

    @Test
    fun `open camera`() {
        val c = parse("افتح الكاميرا")!!
        assertEquals("open_camera", c.tool)
    }

    @Test
    fun `dial with number`() {
        val c = parse("اتصل على 01012345678")!!
        assertEquals("dial", c.tool)
        assertEquals("01012345678", c.input.getString("number"))
    }

    @Test
    fun `web search`() {
        val c = parse("ابحث عن أسعار الذهب")!!
        assertEquals("web_search", c.tool)
        assertTrue(c.input.getString("query").contains("اسعار"))
    }

    @Test
    fun `maps navigation`() {
        val c = parse("وصلني للقاهرة")!!
        assertEquals("open_maps", c.tool)
        assertTrue(c.input.getBoolean("navigate"))
    }

    @Test
    fun `lock screen`() {
        val c = parse("اقفل الشاشة")!!
        assertEquals("lock_screen", c.tool)
    }

    @Test
    fun `read screen`() {
        val c = parse("اقرأ الشاشة")!!
        assertNotNull(c)
        assertTrue(c!!.tool == "read_screen" || c.tool == "get_status")
    }

    @Test
    fun `ringer silent`() {
        val c = parse("خليه صامت")!!
        assertTrue(c.tool == "set_ringer_mode" || c.tool == "set_dnd")
    }

    @Test
    fun `status all`() {
        val c = parse("حالة الجهاز")!!
        assertEquals("get_status", c.tool)
        assertEquals("all", c.input.getString("what"))
    }

    @Test
    fun `plain conversation is not a command`() {
        assertNull(parse("إزيك عامل إيه النهاردة"))
    }

    @Test
    fun `unknown english is not a command`() {
        assertNull(parse("write me a poem about the sea"))
    }

    @Test
    fun `empty input`() {
        assertNull(LocalFastPath.parse("   ", "ar"))
    }
}
