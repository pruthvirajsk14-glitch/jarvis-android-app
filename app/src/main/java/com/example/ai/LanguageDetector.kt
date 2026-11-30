package com.example.ai

import com.example.data.JarvisLanguage

data class DetectedLanguageInfo(
    val primaryCode: String,
    val isMixed: Boolean,
    val firestoreTag: String
)

object LanguageDetector {

    private val marathiDevanagariMarkers = listOf(
        "मला", "आहे", "आहेत", "सांग", "सांगा", "आजची", "बातमी", "बातम्या",
        "कसा", "कसे", "कशी", "काय", "मी", "तुम्हाला", "तुम्ही", "नक्की",
        "माहिती", "वेळ", "पाहिजे", "होते", "करू", "शकतो", "शकते", "माझ्या", "माझा"
    )

    private val marathiRomanHints = listOf(
        "mala", "aajchi", "batmi", "batmya", "sang", "sanga", "kasa", "kashi",
        "kase", "aahe", "aahet", "kuthe", "kaay", "nakki", "tumhala", "mahiti", "majhya"
    )

    private val hindiRomanHints = listOf(
        "aaj", "mausam", "kaisa", "kaisi", "hai", "hain", "kya", "batao",
        "bataiye", "mujhe", "kaise", "samachar", "kal", "abhi", "karo", "mera", "meri"
    )

    private val romanStopWords = setOf(
        "the", "is", "are", "was", "were", "what", "how", "why", "when", "where",
        "please", "tell", "open", "play", "check", "today", "weather", "news",
        "update", "schedule", "summary", "explain", "create", "hello", "jarvis",
        "can", "you", "for", "with", "and", "from", "about", "status", "report"
    )

    fun detectLanguageInfo(text: String, preferred: JarvisLanguage): DetectedLanguageInfo {
        if (preferred != JarvisLanguage.AUTO) {
            return DetectedLanguageInfo(
                primaryCode = preferred.code,
                isMixed = false,
                firestoreTag = preferred.code
            )
        }

        val devanagariChars = text.count { it in '\u0900'..'\u097F' }
        val latinWords = Regex("[A-Za-z]+").findAll(text.lowercase())
            .map { it.value }
            .filter { it != "jarvis" }
            .toList()

        if (devanagariChars == 0) {
            val tokens = latinWords.toSet()
            val hasMarathiRoman = marathiRomanHints.any { it in tokens }
            val hasHindiRoman = hindiRomanHints.any { it in tokens }
            val hasEnglishContext = latinWords.any { it in romanStopWords }

            return when {
                hasMarathiRoman -> DetectedLanguageInfo(
                    primaryCode = "mr",
                    isMixed = hasEnglishContext,
                    firestoreTag = if (hasEnglishContext) "mixed" else "mr"
                )
                hasHindiRoman -> DetectedLanguageInfo(
                    primaryCode = "hi",
                    isMixed = hasEnglishContext,
                    firestoreTag = if (hasEnglishContext) "mixed" else "hi"
                )
                else -> DetectedLanguageInfo(
                    primaryCode = "en",
                    isMixed = false,
                    firestoreTag = "en"
                )
            }
        }

        val primaryDevanagari = if (marathiDevanagariMarkers.any { text.contains(it) }) "mr" else "hi"
        val isMixedWithEnglish = latinWords.isNotEmpty()
        return DetectedLanguageInfo(
            primaryCode = primaryDevanagari,
            isMixed = isMixedWithEnglish,
            firestoreTag = if (isMixedWithEnglish) "mixed" else primaryDevanagari
        )
    }

    fun detectLanguageCode(text: String, preferred: JarvisLanguage): String {
        return detectLanguageInfo(text, preferred).primaryCode
    }
}
