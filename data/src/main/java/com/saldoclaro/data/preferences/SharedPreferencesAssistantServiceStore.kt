package com.saldoclaro.data.preferences

import android.content.Context
import com.saldoclaro.domain.assistant.AssistantService
import com.saldoclaro.domain.assistant.AssistantServiceStore

class SharedPreferencesAssistantServiceStore(context: Context) : AssistantServiceStore {
    private val storage = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    override fun selected(): AssistantService {
        val selectedId = storage.getString("provider", null)
        return AssistantService.entries.find { it.storageId == selectedId } ?: AssistantService.GROQ
    }

    override fun select(service: AssistantService) {
        storage.edit().putString("provider", service.storageId).apply()
    }
}
