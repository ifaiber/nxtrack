package com.saldoclaro.domain.assistant

enum class AssistantService(val label: String, val storageId: String) {
    GROQ("Groq", "groq"),
    GEMINI("Gemini", "gemini"),
}

enum class AssistantError {
    OFFLINE, CREDENTIAL, RATE_LIMIT, UNAVAILABLE, INVALID_RESPONSE, REQUEST_REJECTED, TIMEOUT, INCOMPLETE
}

class AssistantException(val reason: AssistantError) : Exception()

fun parseAssistantKey(input: String, service: AssistantService): String? {
    val key = input.trim()
    val valid = when (service) {
        AssistantService.GEMINI -> key.isNotEmpty() && key.all { it in '!'..'~' }
        AssistantService.GROQ -> key.length in 12..200 && key.all {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_'
        }
    }
    return key.takeIf { valid }
}
