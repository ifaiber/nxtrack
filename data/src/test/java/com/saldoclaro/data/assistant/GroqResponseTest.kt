package com.saldoclaro.data.assistant

import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import com.saldoclaro.domain.rules.ReductionAdvice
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

    @Test fun distinguishesTruncatedCompletionFromAValidAnalysis() {
        val choice = JSONObject().put("finish_reason", "stop").put("message",
            JSONObject().put("content", """{"suggestions":[{"categoryIndex":1,"action":"Revisa las suscripciones que usas menos."}]}"""))
        assertEquals(listOf(ReductionAdvice(1, "Revisa las suscripciones que usas menos.")),
            decodeReductionAdvice(decodeGroqCompletion(choice), categoryCount = 2))
        val failure = assertThrows(AssistantException::class.java) {
            decodeGroqCompletion(choice.put("finish_reason", "length"))
        }
        assertEquals(AssistantError.INCOMPLETE, failure.reason)
    }

    @Test fun acceptsLongerAdviceAndRejectsUnknownCategories() {
        val action = "a".repeat(200)
        val response = JSONObject("""{"suggestions":[{"categoryIndex":0,"action":"$action"}]}""")
        assertEquals(listOf(ReductionAdvice(0, action)), decodeReductionAdvice(response, categoryCount = 1))
        val failure = assertThrows(AssistantException::class.java) {
            decodeReductionAdvice(response, categoryCount = 0)
        }
        assertEquals(AssistantError.INVALID_RESPONSE, failure.reason)
    }
}
