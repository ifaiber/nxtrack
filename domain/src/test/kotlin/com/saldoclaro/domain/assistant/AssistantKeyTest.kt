package com.saldoclaro.domain.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantKeyTest {
    @Test fun preservesGeminiAuthorizationKeyWithDotsAndLongPayload() {
        val key = "AQ.synthetic.${"sample_".repeat(40)}"
        assertEquals(key, parseAssistantKey("  $key\n", AssistantService.GEMINI))
    }

    @Test fun rejectsEmptyKeysAndInteriorWhitespace() {
        assertNull(parseAssistantKey("  ", AssistantService.GEMINI))
        assertNull(parseAssistantKey("AQ.synthetic\ninvalid", AssistantService.GEMINI))
        assertNull(parseAssistantKey("AQ.synthetic invalid", AssistantService.GEMINI))
    }
}
