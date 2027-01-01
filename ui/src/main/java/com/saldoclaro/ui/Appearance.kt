package com.saldoclaro.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.AppPalette
import com.saldoclaro.domain.model.LogoBackground

private data class PaletteTones(
    val darkBackground: Long, val darkSurface: Long, val darkAccent: Long, val darkContainer: Long,
    val lightBackground: Long, val lightSurface: Long, val lightAccent: Long, val lightContainer: Long
)

private val AppPalette.tones: PaletteTones
    get() = when (this) {
        AppPalette.PETROL -> PaletteTones(0xFF101A1A, 0xFF192625, 0xFF8FE0CB, 0xFF173E38, 0xFFF5FAF7, 0xFFE6F1EC, 0xFF195E50, 0xFFC4EDE0)
        AppPalette.NAVY -> PaletteTones(0xFF101A29, 0xFF19273B, 0xFFA8CAFF, 0xFF223B60, 0xFFF5F8FF, 0xFFE8EFFC, 0xFF264D86, 0xFFD5E5FF)
        AppPalette.FOREST -> PaletteTones(0xFF111D16, 0xFF1B2A20, 0xFFAADEB6, 0xFF263F2D, 0xFFF5FAF4, 0xFFE7F1E7, 0xFF2D623C, 0xFFD5EBD8)
        AppPalette.BURGUNDY -> PaletteTones(0xFF211519, 0xFF312027, 0xFFF1ADC4, 0xFF4B293A, 0xFFFFF6F8, 0xFFF5E7ED, 0xFF833F5A, 0xFFFAD8E6)
    }

private val LogoBackground.color: Long
    get() = when (this) {
        LogoBackground.PETROL -> 0xFF17382F
        LogoBackground.NAVY -> 0xFF213B60
        LogoBackground.FOREST -> 0xFF2B4C33
        LogoBackground.BURGUNDY -> 0xFF5E2D42
    }

fun AppPalette.colors(dark: Boolean): ColorScheme = with(tones) {
    if (dark) darkColorScheme(
        primary = Color(darkAccent), onPrimary = Color(darkBackground),
        primaryContainer = Color(darkContainer), onPrimaryContainer = Color(0xFFE6EFEE),
        secondaryContainer = Color(darkContainer), onSecondaryContainer = Color(darkAccent),
        tertiary = Color(0xFF9DE1AA), error = Color(0xFFF4AB92),
        background = Color(darkBackground), surface = Color(darkBackground),
        surfaceContainer = Color(darkSurface), surfaceContainerHigh = Color(darkContainer),
        surfaceVariant = Color(darkContainer), onSurface = Color(0xFFE3EEEC),
        onSurfaceVariant = Color(0xFFB9C9C7), outlineVariant = Color(0xFF476164)
    ) else lightColorScheme(
        primary = Color(lightAccent), onPrimary = Color.White,
        primaryContainer = Color(lightContainer), onPrimaryContainer = Color(lightAccent),
        secondaryContainer = Color(lightContainer), onSecondaryContainer = Color(lightAccent),
        tertiary = Color(0xFF23683D), error = Color(0xFFA0372B),
        background = Color(lightBackground), surface = Color(lightBackground),
        surfaceContainer = Color(lightSurface), surfaceContainerHigh = Color(lightSurface),
        surfaceVariant = Color(lightContainer), onSurfaceVariant = Color(0xFF425752),
        outlineVariant = Color(0xFFB8CDC5)
    )
}

@Composable
fun SaldoLogo(background: LogoBackground, size: Dp) {
    Box(
        modifier = Modifier.size(size).background(Color(background.color), RoundedCornerShape(size * 0.23f)),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(R.drawable.ic_saldo_mark), contentDescription = null, modifier = Modifier.size(size * 0.72f))
    }
}
