package com.bubble.intelligence

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeminiClientTest {
    @Test fun autoModeChoosesOnlyAnActuallyListedModel() {
        val models = listOf("gemini-3.1-pro-preview", "gemini-2.5-flash",
            "gemini-3.0-flash-preview").map { GeminiModel(it, it) }
        assertEquals("gemini-2.5-flash", GeminiClient.select(models, think = false))
        assertEquals("gemini-3.1-pro-preview", GeminiClient.select(models, think = true))
        assertNull(GeminiClient.select(emptyList(), think = false))
    }

    @Test fun replyOmitsThoughtPartsAndReadsUsageMetadata() {
        val json = JSONObject("""
            {"modelVersion":"reported-model","usageMetadata":{"totalTokenCount":42},
             "candidates":[{"content":{"parts":[{"text":"internal","thought":true},
             {"text":"First"},{"text":"second"}]}}]}
        """.trimIndent())
        assertEquals(GeminiReply("First\nsecond", "reported-model", 42),
            GeminiClient.parseReply(json, "requested-model"))
    }

    @Test fun blockedReplyDoesNotInventModelTextOrUsage() {
        assertEquals(GeminiReply("", "requested-model", null),
            GeminiClient.parseReply(JSONObject("""{"promptFeedback":{"blockReason":"SAFETY"}}"""), "requested-model"))
    }
}
