package com.mobileai.assistant.util

import java.text.Normalizer

/**
 * Arabic text helpers used by the on-device fast path and by fuzzy app lookup.
 * Kept dependency-free so it is unit-testable on the JVM.
 */
object Arabic {

    private val TASHKEEL = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06DC\\u06DF-\\u06E8\\u06EA-\\u06ED]")
    private val ARABIC_INDIC = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val EXTENDED_INDIC = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun isArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }

    /** Lowercase, strip diacritics/tatweel, unify alef/ya/ta-marbuta and Arabic-Indic digits. */
    fun normalize(input: String): String {
        var s = if (NeedsDecomposition.hasArabic(input)) {
            runCatching { Normalizer.normalize(input, Normalizer.Form.NFKD) }.getOrDefault(input)
        } else input
        s = s.lowercase()
        s = TASHKEEL.replace(s, "")
        s = s.replace("\u0640", "") // tatweel
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
        s = s.replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي')
        s = s.replace('ة', 'ه')
        val sb = StringBuilder(s.length)
        for (c in s) {
            val i = ARABIC_INDIC.indexOf(c)
            val j = EXTENDED_INDIC.indexOf(c)
            sb.append(
                when {
                    i >= 0 -> ('0' + i)
                    j >= 0 -> ('0' + j)
                    else -> c
                }
            )
        }
        // Collapse punctuation into spaces so "،" and "?" don't glue words.
        return sb.toString()
            .replace(Regex("[\\p{Punct}،؛؟«»…ـ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private object NeedsDecomposition {
        // Presentation forms (U+FEFx / U+FB5x) benefit from NFKD; plain typed Arabic does not.
        private val PRESENTATION = Regex("[\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
        fun hasArabic(s: String): Boolean = PRESENTATION.containsMatchIn(s)
    }

    /** Extracts the first integer in the text, Arabic-Indic digits included. */
    fun firstNumber(text: String): Int? =
        Regex("\\d+").find(normalize(text))?.value?.toIntOrNull()

    /** Replaces spelled-out Arabic numbers ("خمسة" → "5") so "مؤقت خمس دقايق" parses. */
    fun replaceSpelledNumbers(text: String): String {
        var t = " $text "
        for ((word, value) in NUMBER_WORDS) {
            t = t.replace(Regex("(?<=[\\s])${Regex.escape(word)}(?=[\\s])"), " $value ")
        }
        return t.replace(Regex("\\s+"), " ").trim()
    }

    val NUMBER_WORDS: Map<String, Int> = linkedMapOf(
        "صفر" to 0, "واحد" to 1, "واحده" to 1, "دقيقه" to 1, "دقيقتين" to 2, "اثنين" to 2, "اتنين" to 2, "ثانيتين" to 2,
        "ثلاثه" to 3, "تلاته" to 3, "ثلاث" to 3, "تلات" to 3, "تلت" to 3, "اربع" to 4, "اربعه" to 4,
        "خمسه" to 5, "خمس" to 5, "سته" to 6, "ست" to 6, "سبعه" to 7, "سبع" to 7, "تمانيه" to 8, "ثمانيه" to 8,
        "تسعه" to 9, "تسع" to 9, "عشره" to 10, "عشر" to 10, "نص" to 1, "ربع" to 1,
        "خمستاشر" to 15, "عشرين" to 20, "ثلاثين" to 30, "تلاتين" to 30, "اربعين" to 40,
        "خمسين" to 50, "ستين" to 60, "سبعين" to 70, "تمانين" to 80, "ثمانين" to 80, "تسعين" to 90,
        "مية" to 100, "مئه" to 100, "ميه" to 100,
        "five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "half" to 1
    )

    /** Rough similarity for app-name matching: token overlap + prefix. */
    fun matches(query: String, candidate: String): Boolean {
        val q = normalize(query)
        val c = normalize(candidate)
        if (q.isEmpty() || c.isEmpty()) return false
        if (c.contains(q) || q.contains(c)) return true
        val qTokens = q.split(' ').filter { it.length >= 3 }
        return qTokens.any { c.contains(it) }
    }
}
