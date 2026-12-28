package com.example.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KodaVoiceCatalogTest {

    @Test
    fun `catalog contains six neural personas and Hindi Hinglish scripts`() {
        assertEquals(6, KodaVoiceCatalog.personas.size)
        assertTrue(KodaVoiceCatalog.personas.any { it.id == "Aoede" })
        assertTrue(KodaVoiceCatalog.personas.any { it.id == "Kore" })
        assertTrue(KodaVoiceCatalog.auditionScripts.size >= 4)
        assertTrue(KodaVoiceCatalog.auditionScripts.any { it.tag == "HINDI" })
        assertTrue(KodaVoiceCatalog.auditionScripts.any { it.tag == "HINGLISH" })
    }

    @Test
    fun `persona and style lookup gracefully fall back to defaults`() {
        assertEquals("Aoede", KodaVoiceCatalog.personaById("unknown").id)
        assertEquals("Kore", KodaVoiceCatalog.personaById("kore").id)
        assertEquals(KodaEmotionStyle.WARM_CONVERSATIONAL, KodaEmotionStyle.fromId("nope"))
        assertEquals(KodaSpeechPace.NATURAL, KodaSpeechPace.fromId("nope"))
    }

    @Test
    fun `director prompt includes Hinglish rules and exact line to speak`() {
        val line = "Boss, aapki battery 82 percent hai."
        val prompt = KodaVoiceCatalog.buildTtsDirectorPrompt(
            textToSpeak = line,
            emotion = KodaEmotionStyle.WARM_CONVERSATIONAL,
            pace = KodaSpeechPace.NATURAL,
        )
        assertTrue(prompt.contains("Indian Hindi accent"))
        assertTrue(prompt.contains("Hinglish"))
        assertTrue(prompt.endsWith(line))
    }
}
