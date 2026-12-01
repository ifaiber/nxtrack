package com.saldoclaro.app.assistant

import com.saldoclaro.core.ReductionAdvice
import org.json.JSONException
import org.json.JSONObject

internal enum class AssistantError {
    OFFLINE, CREDENTIAL, RATE_LIMIT, UNAVAILABLE, INVALID_RESPONSE, REQUEST_REJECTED, TIMEOUT, INCOMPLETE
}

internal class AssistantException(val reason: AssistantError) : Exception()

internal fun groqErrorCode(body: String): String? = try {
    JSONObject(body).optJSONObject("error")?.optString("code")
} catch (_: JSONException) {
    null
}

internal fun groqError(status: Int, code: String?): AssistantError =
    assistantHttpError(status, if (code == "json_validate_failed") AssistantError.INVALID_RESPONSE else null)

internal fun assistantHttpError(status: Int, rejection: AssistantError? = null): AssistantError = when {
    status == 401 || status == 403 -> AssistantError.CREDENTIAL
    status == 429 -> AssistantError.RATE_LIMIT
    status == 408 || status == 504 || status == 524 -> AssistantError.TIMEOUT
    rejection != null -> rejection
    status in 400..499 -> AssistantError.REQUEST_REJECTED
    else -> AssistantError.UNAVAILABLE
}

internal fun decodeGroqCompletion(choice: JSONObject): JSONObject {
    when (choice.optString("finish_reason")) {
        "stop" -> return JSONObject(choice.getJSONObject("message").getString("content"))
        "length" -> throw AssistantException(AssistantError.INCOMPLETE)
        else -> throw AssistantException(AssistantError.INVALID_RESPONSE)
    }
}

internal fun reductionResponseFormat(): JSONObject = JSONObject("""
    {
      "type": "json_schema",
      "json_schema": {
        "name": "spending_reduction",
        "strict": true,
        "schema": {
          "type": "object",
          "properties": {
            "suggestions": {
              "type": "array",
              "items": {
                "type": "object",
                "properties": {
                  "categoryIndex": {"type": "integer"},
                  "action": {"type": "string"}
                },
                "required": ["categoryIndex", "action"],
                "additionalProperties": false
              }
            }
          },
          "required": ["suggestions"],
          "additionalProperties": false
        }
      }
    }
""".trimIndent())

internal fun decodeReductionAdvice(response: JSONObject, categoryCount: Int): List<ReductionAdvice> = try {
    val suggestions = response.getJSONArray("suggestions")
    if (suggestions.length() > 3) throw AssistantException(AssistantError.INVALID_RESPONSE)
    val used = mutableSetOf<Int>()
    List(suggestions.length()) { index ->
        val item = suggestions.getJSONObject(index)
        val category = item.opt("categoryIndex") as? Int ?: throw AssistantException(AssistantError.INVALID_RESPONSE)
        val action = (item.opt("action") as? String)?.trim()
        if (category !in 0 until categoryCount || !used.add(category) || action.isNullOrBlank() || action.length > 400) {
            throw AssistantException(AssistantError.INVALID_RESPONSE)
        }
        ReductionAdvice(category, action)
    }
} catch (_: JSONException) {
    throw AssistantException(AssistantError.INVALID_RESPONSE)
}
