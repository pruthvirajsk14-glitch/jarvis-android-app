package com.example.ai

import com.example.data.JarvisLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisLanguageTest {

    @Test
    fun detectLanguageCode_identifiesEnglishHindiAndMarathi() {
        assertEquals("en", LanguageDetector.detectLanguageCode("Hello Jarvis, how are you?", JarvisLanguage.AUTO))
        assertEquals("hi", LanguageDetector.detectLanguageCode("Jarvis, आज मौसम कैसा है?", JarvisLanguage.AUTO))
        assertEquals("mr", LanguageDetector.detectLanguageCode("Jarvis, मला आजची बातमी सांग.", JarvisLanguage.AUTO))
        assertEquals("hi", LanguageDetector.detectLanguageCode("Hello", JarvisLanguage.HINDI))
        assertEquals("mr", LanguageDetector.detectLanguageCode("Hello", JarvisLanguage.MARATHI))
        assertEquals("en", LanguageDetector.detectLanguageCode("नमस्ते", JarvisLanguage.ENGLISH))
    }

    @Test
    fun detectLanguageInfo_identifiesMixedLanguageConversations() {
        val mixedHindi = LanguageDetector.detectLanguageInfo(
            "Jarvis, आज weather report क्या है?",
            JarvisLanguage.AUTO
        )
        assertEquals("hi", mixedHindi.primaryCode)
        assertTrue(mixedHindi.isMixed)
        assertEquals("mixed", mixedHindi.firestoreTag)

        val mixedMarathi = LanguageDetector.detectLanguageInfo(
            "Jarvis, मला today weather update सांग.",
            JarvisLanguage.AUTO
        )
        assertEquals("mr", mixedMarathi.primaryCode)
        assertTrue(mixedMarathi.isMixed)
        assertEquals("mixed", mixedMarathi.firestoreTag)

        val hinglish = LanguageDetector.detectLanguageInfo(
            "Jarvis please aaj ka weather batao",
            JarvisLanguage.AUTO
        )
        assertEquals("hi", hinglish.primaryCode)
        assertTrue(hinglish.isMixed)
        assertEquals("mixed", hinglish.firestoreTag)

        val pureEnglish = LanguageDetector.detectLanguageInfo(
            "Hello Jarvis, check my system status.",
            JarvisLanguage.AUTO
        )
        assertEquals("en", pureEnglish.primaryCode)
        assertFalse(pureEnglish.isMixed)
        assertEquals("en", pureEnglish.firestoreTag)
    }
}
