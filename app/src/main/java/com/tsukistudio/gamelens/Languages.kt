package com.tsukistudio.gamelens
import com.google.mlkit.nl.translate.TranslateLanguage

object Languages {
    /** Languages from the spec that ML Kit On-Device Translation supports. */
    val translatable: List<Pair<String, String>> = listOf(
        TranslateLanguage.ARABIC to "العربية (Arabic)",
        TranslateLanguage.ENGLISH to "English",
        TranslateLanguage.FRENCH to "Français",
        TranslateLanguage.GERMAN to "Deutsch",
        TranslateLanguage.SPANISH to "Español",
        TranslateLanguage.ITALIAN to "Italiano",
        TranslateLanguage.PORTUGUESE to "Português",
        TranslateLanguage.RUSSIAN to "Русский",
        TranslateLanguage.JAPANESE to "日本語",
        TranslateLanguage.KOREAN to "한국어",
        TranslateLanguage.CHINESE to "中文 (Chinese)",
        TranslateLanguage.TURKISH to "Türkçe",
        TranslateLanguage.HINDI to "हिन्दी",
        TranslateLanguage.INDONESIAN to "Bahasa Indonesia",
        TranslateLanguage.VIETNAMESE to "Tiếng Việt",
        TranslateLanguage.THAI to "ไทย",
        TranslateLanguage.POLISH to "Polski",
        TranslateLanguage.UKRAINIAN to "Українська",
    )
    fun name(code: String) = translatable.firstOrNull { it.first == code }?.second ?: code
}
