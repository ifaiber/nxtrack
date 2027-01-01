package com.saldoclaro.reports

import androidx.compose.runtime.Composable
import com.saldoclaro.domain.model.ReportLayout
import com.saldoclaro.domain.model.ReportSection
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.SectionEditor
import com.saldoclaro.ui.uiStrings

@Composable
fun ReportSectionsScreen(layout: ReportLayout, onBack: () -> Unit, onSave: (ReportLayout) -> Unit) {
    val text = uiStrings()
    SectionEditor(layout.order, layout.hidden, { section ->
        text(when (section) {
            ReportSection.DAILY_ACTIVITY -> Strings.string.copy_actividad_diaria
            ReportSection.DAILY_AVERAGE -> Strings.string.copy_promedio_diario
            ReportSection.MONTHLY_COMPARISON -> Strings.string.copy_comparacion_mensual
            ReportSection.SAVINGS_RATE -> Strings.string.report_savings_rate
            ReportSection.EXPENSE_MIX -> Strings.string.report_expense_mix
            ReportSection.CATEGORIES -> Strings.string.copy_distribucion_por_categoria
            ReportSection.INSIGHTS -> Strings.string.report_insights
            ReportSection.SPENDING_REDUCTION -> Strings.string.reduction_title
        })
    }, onBack, description = { section ->
        text(Strings.string.reduction_disclosure).takeIf { section == ReportSection.SPENDING_REDUCTION }
    }) { order, hidden ->
        onSave(ReportLayout(order, hidden))
    }
}
