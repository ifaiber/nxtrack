package com.saldoclaro.data.assistant

import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import com.saldoclaro.domain.model.HexIconColor
import com.saldoclaro.domain.model.IconGlyph
import com.saldoclaro.domain.model.IconSuggestion
import org.json.JSONObject

internal fun decodeIconSuggestions(response: JSONObject): List<IconSuggestion> {
    val suggestions = response.optJSONArray("suggestions") ?: throw AssistantException(AssistantError.INVALID_RESPONSE)
    return (0 until suggestions.length()).asSequence()
        .mapNotNull { index ->
            val pair = suggestions.optJSONObject(index) ?: return@mapNotNull null
            val icon = (pair.opt("icon") as? String)?.let(IconGlyph::parse) ?: return@mapNotNull null
            val color = (pair.opt("color") as? String)?.let(HexIconColor::parse) ?: return@mapNotNull null
            IconSuggestion(icon, color)
        }
        .distinct()
        .take(3)
        .toList()
}
