package com.saldoclaro.app.assistant

import com.saldoclaro.core.CategoryIcon
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeminiResponseTest {
    @Test fun suggestionsOnlyReturnUpToThreeDistinctCatalogIcons() {
        val response = JSONObject("""{"icons":["CAR","CAR","UNKNOWN",12,"FUEL","TRAVEL","CASH"]}""")
        assertEquals(listOf(CategoryIcon.CAR, CategoryIcon.FUEL, CategoryIcon.TRAVEL), decodeIconSuggestions(response))
    }

    @Test fun buildsTextImageAndStructuredRequests() {
        val request = geminiRequest("System", "Describe", "aW1hZ2U=", true, 4096)
        assertEquals("System", request.getJSONObject("systemInstruction").getJSONArray("parts")
            .getJSONObject(0).getString("text"))
        val parts = request.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("Describe", parts.getJSONObject(0).getString("text"))
        val image = parts.getJSONObject(1).getJSONObject("inlineData")
        assertEquals("image/jpeg", image.getString("mimeType"))
        assertEquals("aW1hZ2U=", image.getString("data"))
        val config = request.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        assertEquals("object", config.getJSONObject("responseJsonSchema").getString("type"))
        assertEquals(1, geminiRequest("System", "Text", null, false, 1024)
            .getJSONArray("contents").getJSONObject(0).getJSONArray("parts").length())
    }

    @Test fun decodesOnlyFinalTextAndRejectsInvalidJson() {
        val response = JSONObject("""
            {"candidates":[{"finishReason":"STOP","content":{"parts":[
                {"thought":true,"text":"ignored"},{"text":"{\"ok\":"},{"text":"true}"}
            ]}}]}
        """.trimIndent())
        assertEquals(true, decodeGeminiCompletion(response).getBoolean("ok"))
        val invalid = JSONObject("""{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"invalid"}]}}]}""")
        assertEquals(AssistantError.INVALID_RESPONSE,
            assertThrows(AssistantException::class.java) { decodeGeminiCompletion(invalid) }.reason)
    }

    @Test fun distinguishesQuotaCredentialBlockAndTruncation() {
        assertEquals(AssistantError.CREDENTIAL,
            geminiError(400, """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(AssistantError.RATE_LIMIT, geminiError(429, null))
        assertEquals(AssistantError.UNAVAILABLE, geminiError(503, null))
        val blocked = JSONObject("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        assertEquals(AssistantError.REQUEST_REJECTED,
            assertThrows(AssistantException::class.java) { decodeGeminiCompletion(blocked) }.reason)
        val truncated = JSONObject("""{"candidates":[{"finishReason":"MAX_TOKENS"}]}""")
        assertEquals(AssistantError.INCOMPLETE,
            assertThrows(AssistantException::class.java) { decodeGeminiCompletion(truncated) }.reason)
    }
}
