package com.saldoclaro.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.saldoclaro.settings.AppPreferences
import com.saldoclaro.settings.PreferencesStore
import com.saldoclaro.settings.ThemeMode
import com.saldoclaro.ui.LocalMoneyFormat
import com.saldoclaro.ui.LocalUiStrings
import com.saldoclaro.ui.UiStrings
import com.saldoclaro.ui.colors
import java.util.Locale

internal fun localizedContext(context: Context): Context {
    val language = PreferencesStore.readLanguage(context)
    return context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        setLocale(Locale.forLanguageTag(language.tag))
    })
}

@Composable
internal fun AppAppearance(
    context: Context,
    preferences: AppPreferences,
    content: @Composable (dark: Boolean) -> Unit,
) {
    val dark = when (preferences.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val strings = remember(context, preferences.language) {
        UiStrings(localizedContext(context), Locale.forLanguageTag(preferences.language.tag))
    }
    MaterialTheme(colorScheme = preferences.palette.colors(dark)) {
        CompositionLocalProvider(LocalMoneyFormat provides preferences.moneyFormat, LocalUiStrings provides strings) {
            content(dark)
        }
    }
}
