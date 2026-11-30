package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun <T : Enum<T>> SectionEditor(
    order: List<T>, hidden: Set<T>, label: (T) -> String,
    onBack: () -> Unit, description: (T) -> String? = { null }, onSave: (List<T>, Set<T>) -> Unit,
) {
    val text = uiStrings()
    var savedOrder by rememberSaveable { mutableStateOf(ArrayList(order.map { it.name })) }
    var savedHidden by rememberSaveable { mutableStateOf(ArrayList(hidden.map { it.name })) }
    val sections = remember(order) { order.associateBy { it.name } }
    val draftOrder = savedOrder.mapNotNull(sections::get)
    val draftHidden = savedHidden.mapNotNull(sections::get).toSet()
    val rowHeights = remember { mutableMapOf<T, Int>() }

    fun move(section: T, offset: Int): Boolean {
        val from = savedOrder.indexOf(section.name)
        val target = from + offset
        if (from < 0 || target !in savedOrder.indices) return false
        savedOrder = ArrayList(savedOrder).apply { add(target, removeAt(from)) }
        return true
    }

    Page(
        toolbar = {
            FormHeader(text(Strings.string.copy_editar_secciones), onBack, { onSave(draftOrder, draftHidden) },
                backLabel = text(Strings.string.copy_cancelar))
        },
        subtitle = text(Strings.string.section_count, draftOrder.size - draftHidden.size, draftOrder.size)
    ) {
        Text(text(Strings.string.copy_arrastra_el_control_para_ordenar_marca_las_secciones_que_quieres_ver),
            style = MaterialTheme.typography.bodyMedium)
        Panel {
            draftOrder.forEachIndexed { index, section ->
                key(section) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).onSizeChanged { rowHeights[section] = it.height },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tint = MaterialTheme.colorScheme.onSurfaceVariant
                        Box(
                            Modifier.size(48.dp).semantics {
                                contentDescription = text(Strings.string.reorder_section, label(section))
                                customActions = buildList {
                                    if (index > 0) add(CustomAccessibilityAction(text(Strings.string.copy_subir)) { move(section, -1) })
                                    if (index < draftOrder.lastIndex) add(CustomAccessibilityAction(text(Strings.string.copy_bajar)) { move(section, 1) })
                                }
                            }.pointerInput(section) {
                                var delta = 0f
                                detectDragGestures(onDragStart = { delta = 0f }) { change, amount ->
                                    change.consume()
                                    delta += amount.y
                                    while (delta != 0f) {
                                        val direction = if (delta > 0f) 1 else -1
                                        val current = savedOrder.indexOf(section.name)
                                        val next = savedOrder.getOrNull(current + direction)
                                            ?.let(sections::get) ?: break
                                        val distance = rowHeights[next]?.toFloat() ?: 56.dp.toPx()
                                        if (kotlin.math.abs(delta) < distance / 2 || !move(section, direction)) break
                                        val remainder = delta - distance * direction
                                        delta = if (remainder * direction < 0f) 0f else remainder
                                    }
                                }
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(Modifier.size(22.dp)) {
                                repeat(3) { row ->
                                    repeat(2) { column ->
                                        drawCircle(tint, 1.65.dp.toPx(), Offset(size.width * (0.34f + column * 0.32f),
                                            size.height * (0.22f + row * 0.28f)))
                                    }
                                }
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(label(section), style = MaterialTheme.typography.titleSmall)
                            description(section)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Checkbox(section !in draftHidden, onCheckedChange = { checked ->
                            savedHidden = ArrayList(savedHidden.filterNot { it == section.name } +
                                listOfNotNull(section.name.takeUnless { checked }))
                        }, modifier = Modifier.semantics { contentDescription = text(Strings.string.show_section, label(section)) })
                    }
                }
                if (index < draftOrder.lastIndex) HorizontalDivider()
            }
        }
    }
}
