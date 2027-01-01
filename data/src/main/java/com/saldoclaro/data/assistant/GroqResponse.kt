package com.saldoclaro.data.assistant

import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import org.json.JSONException
import org.json.JSONObject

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
