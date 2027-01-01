package com.saldoclaro.home

import androidx.compose.runtime.Composable
import com.saldoclaro.domain.model.HomeLayout
import com.saldoclaro.ui.SectionEditor
import com.saldoclaro.ui.label
import com.saldoclaro.ui.uiStrings

@Composable
fun HomeSectionsScreen(layout: HomeLayout, onBack: () -> Unit, onSave: (HomeLayout) -> Unit) {
    val text = uiStrings()
    SectionEditor(layout.order, layout.hidden, { text.label(it) }, onBack) { order, hidden ->
        onSave(HomeLayout(order, hidden))
    }
}
