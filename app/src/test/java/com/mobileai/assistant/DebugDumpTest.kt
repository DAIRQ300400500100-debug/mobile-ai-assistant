package com.mobileai.assistant

import com.mobileai.assistant.brain.LocalFastPath
import com.mobileai.assistant.util.Arabic
import org.junit.Test

class DebugDumpTest {
    @Test
    fun dump() {
        for (s in listOf("الصوت 30", "السطوع 20", "حط مؤقت 5 دقايق", "نبهني الساعة 7", "اقرأ الشاشة", "علي الصوت", "مؤقت 30 ثانية")) {
            println("IN=[$s] NORM=[${Arabic.normalize(s)}] REPLACED=[${Arabic.replaceSpelledNumbers(Arabic.normalize(s))}] -> ${LocalFastPath.parse(s, "ar")?.tool}")
        }
    }
}
