package com.saldoclaro.settings

import com.saldoclaro.domain.model.ThemeMode
import com.saldoclaro.ui.R as Strings

internal val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> Strings.string.copy_sistema
        ThemeMode.LIGHT -> Strings.string.copy_claro
        ThemeMode.DARK -> Strings.string.copy_oscuro
    }
