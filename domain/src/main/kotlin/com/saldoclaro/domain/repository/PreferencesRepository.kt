package com.saldoclaro.domain.repository

import com.saldoclaro.domain.model.AppPreferences
import kotlinx.coroutines.flow.StateFlow

interface PreferencesRepository {
    val preferences: StateFlow<AppPreferences>
    fun update(value: AppPreferences)
}
