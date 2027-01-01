package com.saldoclaro.domain.assistant

import com.saldoclaro.domain.model.IconSuggestion
import com.saldoclaro.domain.rules.ReductionAdvice
import com.saldoclaro.domain.rules.ReductionSummary
import kotlinx.coroutines.flow.Flow

interface AssistantConnection {
    val updates: Flow<Boolean>
    fun available(): Boolean
}

interface AssistantCredentials {
    fun configured(): Boolean
    fun read(): String?
    fun save(value: String)
    fun clear()
}

interface AssistantServiceStore {
    fun selected(): AssistantService
    fun select(service: AssistantService)
}

interface AppearanceSuggester {
    suspend fun suggestAppearance(name: String): List<IconSuggestion>
}

interface ReductionAnalyzer {
    suspend fun analyzeReduction(summary: ReductionSummary, language: String): List<ReductionAdvice>
}
