package com.example.voice

data class KodaVoicePersona(
    val id: String,
    val displayName: String,
    val genderTone: String,
    val personality: String,
    val bestFor: String,
)

enum class KodaEmotionStyle(
    val id: String,
    val label: String,
    val instruction: String,
) {
    WARM_CONVERSATIONAL(
        "WARM_CONVERSATIONAL",
        "Warm",
        "warm, friendly, relaxed conversational Indian Hindi accent with natural gentle pauses and smooth Hinglish code-switching",
    ),
    CALM_ASSISTANT(
        "CALM_ASSISTANT",
        "Calm",
        "calm, composed, reassuring Indian Hindi assistant voice with smooth phrasing and no monotonous rhythm",
    ),
    ENERGETIC_FRIENDLY(
        "ENERGETIC_FRIENDLY",
        "Upbeat",
        "bright, lively, expressive Indian Hindi conversational tone with authentic enthusiasm",
    ),
    EMPATHETIC_SOFT(
        "EMPATHETIC_SOFT",
        "Empathetic",
        "soft, caring, attentive Indian Hindi speaking style with unhurried natural breathing rhythm",
    ),
    CRISP_EXECUTIVE(
        "CRISP_EXECUTIVE",
        "Executive",
        "confident, articulate, crisp bilingual Indian Hindi and English delivery with poised cadence",
    );

    companion object {
        fun fromId(id: String): KodaEmotionStyle =
            entries.firstOrNull { it.id == id } ?: WARM_CONVERSATIONAL
    }
}

enum class KodaSpeechPace(
    val id: String,
    val label: String,
    val instruction: String,
) {
    RELAXED("RELAXED", "Relaxed", "slightly unhurried, cozy conversational pace"),
    NATURAL("NATURAL", "Natural", "natural everyday human speaking pace"),
    BRISK("BRISK", "Brisk", "responsive, crisp, slightly brisk assistant pace");

    companion object {
        fun fromId(id: String): KodaSpeechPace =
            entries.firstOrNull { it.id == id } ?: NATURAL
    }
}

data class VoiceTestScript(
    val id: String,
    val title: String,
    val tag: String,
    val text: String,
)

object KodaVoiceCatalog {
    val personas: List<KodaVoicePersona> = listOf(
        KodaVoicePersona(
            id = "Aoede",
            displayName = "Aoede",
            genderTone = "Warm • Female",
            personality = "Soft, melodic, conversational warmth",
            bestFor = "Daily Hindi & Hinglish chat",
        ),
        KodaVoicePersona(
            id = "Kore",
            displayName = "Kore",
            genderTone = "Crisp • Female",
            personality = "Confident, expressive, poised clarity",
            bestFor = "Personal assistant & reminders",
        ),
        KodaVoicePersona(
            id = "Zephyr",
            displayName = "Zephyr",
            genderTone = "Bright • Female",
            personality = "Breezy, light, modern phrasing",
            bestFor = "Quick casual conversations",
        ),
        KodaVoicePersona(
            id = "Charon",
            displayName = "Charon",
            genderTone = "Deep • Male",
            personality = "Grounded, calm, steady baritone",
            bestFor = "Night briefings & calm updates",
        ),
        KodaVoicePersona(
            id = "Fenrir",
            displayName = "Fenrir",
            genderTone = "Resonant • Male",
            personality = "Clear, articulate, assertive presence",
            bestFor = "Commands & status readouts",
        ),
        KodaVoicePersona(
            id = "Puck",
            displayName = "Puck",
            genderTone = "Lively • Neutral",
            personality = "Expressive, upbeat, human rhythm",
            bestFor = "Friendly energetic replies",
        ),
    )

    val auditionScripts: List<VoiceTestScript> = listOf(
        VoiceTestScript(
            id = "hindi_greeting",
            title = "Natural Hindi Greeting",
            tag = "HINDI",
            text = "नमस्ते! मैं कोडा हूँ — आज आपका दिन कैसा जा रहा है? बताइए, किस चीज़ में मदद करूँ?",
        ),
        VoiceTestScript(
            id = "hinglish_mix",
            title = "Hinglish Daily Briefing",
            tag = "HINGLISH",
            text = "Boss, आपकी battery अभी 82 percent है, aur evening meeting 5:30 PM par scheduled hai. Kya main reminder set kar doon?",
        ),
        VoiceTestScript(
            id = "expressive",
            title = "Expressive & Warm",
            tag = "EMOTION",
            text = "वाह, यह तो बहुत अच्छी ख़बर है! सुनकर सच में अच्छा लगा। चलिए, इस moment को थोड़ा celebrate करते हैं।",
        ),
        VoiceTestScript(
            id = "security_check",
            title = "Calm Bilingual Status",
            tag = "SYSTEM",
            text = "Security check complete. Sabhi local controls encrypted aur ready hain. Koi unauthorized access detect nahi hua.",
        ),
    )

    fun personaById(id: String): KodaVoicePersona =
        personas.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: personas.first()

    fun buildTtsDirectorPrompt(
        textToSpeak: String,
        emotion: KodaEmotionStyle,
        pace: KodaSpeechPace,
    ): String {
        return """
Speak the following line aloud naturally as Koda, a human-like Indian Hindi-speaking AI assistant.
Style: ${emotion.instruction}.
Pace: ${pace.instruction}.
Pronunciation rules:
- Use authentic, natural Indian Hindi accent and smooth Devanagari/English pronunciation.
- Seamlessly code-switch between Hindi and English words inside Hinglish sentences.
- Use natural conversational phrasing, gentle sentence-level intonation, and realistic brief pauses.
- Do NOT sound robotic, flat, or read word-by-word like a basic translator.
- Speak ONLY the exact text below, with no extra intro or commentary:

$textToSpeak
        """.trimIndent()
    }
}
