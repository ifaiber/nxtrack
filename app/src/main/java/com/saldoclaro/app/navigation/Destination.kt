package com.saldoclaro.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import com.saldoclaro.ui.R as Strings

internal enum class Destination(val route: String, val title: Int, val icon: ImageVector) {
    HOME("home", Strings.string.copy_inicio, Icons.Default.Home),
    MOVEMENTS("movements", Strings.string.copy_movimientos, Icons.AutoMirrored.Filled.List),
    REPORTS("reports", Strings.string.copy_analisis, Icons.Default.CheckCircle),
    CATEGORIES("categories", Strings.string.copy_categorias, Icons.Default.Star),
    RECURRING("recurring", Strings.string.copy_recurrentes, Icons.Default.CheckCircle),
    ACCOUNTS("accounts", Strings.string.copy_cuentas, Icons.Default.Star),
    BUDGETS("budgets", Strings.string.copy_presupuestos, Icons.Default.CheckCircle),
    BUDGET_DETAIL("budgets/{budgetId}", Strings.string.copy_presupuestos, Icons.Default.CheckCircle),
    SETTINGS("settings", Strings.string.settings_title, Icons.Default.Settings),
    SETTINGS_SECTION("settings/{section}", Strings.string.settings_title, Icons.Default.Settings),
    SETTINGS_BACKUP("settings-backup", Strings.string.settings_backup, Icons.Default.Settings),
    HOME_SECTIONS("home-sections", Strings.string.copy_editar_secciones, Icons.Default.Star),
    REPORT_SECTIONS("report-sections", Strings.string.copy_editar_secciones, Icons.Default.Star),
    ASSISTANT("assistant", Strings.string.assistant_title, Icons.Default.Face),
    ASSISTANT_SETTINGS("assistant-settings", Strings.string.assistant_title, Icons.Default.Face),
    ASSISTANT_IMAGE("assistant-image", Strings.string.assistant_image_title, Icons.Default.Face)
}

internal val mainTabs = listOf(Destination.HOME, Destination.MOVEMENTS, Destination.REPORTS, Destination.CATEGORIES)
