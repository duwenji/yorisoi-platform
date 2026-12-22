package io.github.duwenji.yorisoi.kit.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class VoiceTagsTest {
    // What the emulator's on-device recognizer said it can fetch (Android 16, Google).
    private val offered = listOf("de-DE", "en-AU", "en-GB", "es-US", "ko-KR", "cmn-Hans-CN", "cmn-Hant-TW", "ja-JP", "en-US")

    @Test
    fun mandarinIsFoundUnderItsOwnName() {
        assertEquals("cmn-Hans-CN", VoiceTags.pick(Locale.CHINA, offered))
        assertEquals("cmn-Hans-CN", VoiceTags.pick(Locale.forLanguageTag("zh-Hans-CN"), offered))
        assertEquals("cmn-Hant-TW", VoiceTags.pick(Locale.TAIWAN, offered))
    }

    @Test
    fun theSameCountryComesFirst() {
        assertEquals("en-US", VoiceTags.pick(Locale.US, offered))
        assertEquals("ja-JP", VoiceTags.pick(Locale.JAPAN, offered))
        assertEquals("ko-KR", VoiceTags.pick(Locale.KOREA, offered))
    }

    @Test
    fun anotherCountryOfTheLanguageServesWhenTheOwnIsMissing() {
        assertEquals("en-AU", VoiceTags.pick(Locale.US, listOf("de-DE", "en-AU", "en-GB")))
    }

    @Test
    fun simplifiedChineseIsNotTakenForTraditional() {
        assertNull(VoiceTags.pick(Locale.CHINA, listOf("cmn-Hant-TW", "en-US")))
        assertNull(VoiceTags.pick(Locale.KOREA, listOf("ja-JP")))
    }
}
