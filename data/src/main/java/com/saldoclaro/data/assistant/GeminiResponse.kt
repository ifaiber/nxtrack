package com.saldoclaro.data.assistant

import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal fun geminiRequest(
    system: String, text: String, image: String?, structuredReduction: Boolean, completionTokens: Int,
): JSONObject {
    val parts = JSONArray().put(JSONObject().put("text", text))
    if (image != null) {
        parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", image)))
    }
    val generation = JSONObject()
        .put("responseMimeType", "application/json")
        .put("maxOutputTokens", completionTokens)
        .put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
    if (structuredReduction) {
        generation.put("responseJsonSchema", reductionResponseFormat().getJSONObject("json_schema").getJSONObject("schema"))
    }
    return JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
        .put("generationConfig", generation)
}

internal fun decodeGeminiCompletion(response: JSONObject): JSONObject = try {
    val candidate = response.optJSONArray("candidates")?.optJSONObject(0)
    if (candidate == null) {
        val blocked = !response.optJSONObject("promptFeedback")?.optString("blockReason").isNullOrBlank()
        throw AssistantException(if (blocked) AssistantError.REQUEST_REJECTED else AssistantError.INVALID_RESPONSE)
    }
    when (candidate.optString("finishReason")) {
        "STOP" -> {
            val parts = candidate.getJSONObject("content").getJSONArray("parts")
            val answer = buildString {
                for (index in 0 until parts.length()) {
                    val part = parts.getJSONObject(index)
                    if (!part.optBoolean("thought")) append(part.optString("text"))
                }
            }
            JSONObject(answer)
        }
        "MAX_TOKENS" -> throw AssistantException(AssistantError.INCOMPLETE)
        "SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" -> throw AssistantException(AssistantError.REQUEST_REJECTED)
        else -> throw AssistantException(AssistantError.INVALID_RESPONSE)
    }
} catch (_: JSONException) {
    throw AssistantException(AssistantError.INVALID_RESPONSE)
}

internal fun geminiError(status: Int, body: String?): AssistantError {
    val invalidKey = if (status == 400 && body != null) try {
        val details = JSONObject(body).optJSONObject("error")?.optJSONArray("details")
        details != null && (0 until details.length()).any {
            details.optJSONObject(it)?.optString("reason") == "API_KEY_INVALID"
        }
    } catch (_: JSONException) { false } else false
    return assistantHttpError(status, if (invalidKey) AssistantError.CREDENTIAL else null)
}
