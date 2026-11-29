package com.bubble.intelligence

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalSpeechTest {
    @Test fun translatesCzechAndEnglishSupportedPhrases() {
        assertEquals("/time", spokenCommand("Kolik je hodin?"))
        assertEquals("/date", spokenCommand("What is the date?"))
        assertEquals("/timer 15", spokenCommand("Časovač 15 minut"))
        assertEquals("/timer 1", spokenCommand("Timer 1 minute"))
        assertEquals("/timer 4", spokenCommand("Hey Bubble, timer 4"))
        assertEquals("/time", spokenCommand("Hej Bubble, kolik je hodin?"))
    }

    @Test fun preservesUnrecognizedText() {
        assertEquals("Hello world", spokenCommand("Hello world"))
        assertEquals("/calc 8*7", spokenCommand("/calc 8*7"))
    }
}
