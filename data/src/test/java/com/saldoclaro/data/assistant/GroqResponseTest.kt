package com.saldoclaro.data.assistant

import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GroqResponseTest {
    @Test fun distinguishesRejectionsFromServiceFailures() {
        val code = groqErrorCode("""{"error":{"code":"json_validate_failed","failed_generation":"private output"}}""")
        assertEquals(AssistantError.INVALID_RESPONSE, groqError(400, code))
        assertEquals(AssistantError.REQUEST_REJECTED, groqError(400, null))
        assertEquals(AssistantError.CREDENTIAL, groqError(401, null))
        assertEquals(AssistantError.RATE_LIMIT, groqError(429, null))
        assertEquals(AssistantError.TIMEOUT, groqError(504, null))
        assertEquals(AssistantError.UNAVAILABLE, groqError(503, null))
    }

    @Test fun distinguishesTruncatedCompletionFromAValidAnswer() {
        val choice = JSONObject().put("finish_reason", "stop")
            .put("message", JSONObject().put("content", """{"ok":true}"""))
        assertEquals(true, decodeGroqCompletion(choice).getBoolean("ok"))
        val truncated = assertThrows(AssistantException::class.java) {
            decodeGroqCompletion(choice.put("finish_reason", "length"))
        }
        assertEquals(AssistantError.INCOMPLETE, truncated.reason)
        val unfinished = assertThrows(AssistantException::class.java) {
            decodeGroqCompletion(choice.put("finish_reason", "content_filter"))
        }
        assertEquals(AssistantError.INVALID_RESPONSE, unfinished.reason)
    }
}
