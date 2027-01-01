package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

data class MovementSubcategoryLevel(
    val parent: Category,
    val selected: Category?,
    val choices: List<Category>,
    val canClear: Boolean,
) {
    fun selectionAfterTap(tappedId: String, rootId: String?, currentId: String?): String? =
        when {
            tappedId != selected?.id -> tappedId
            canClear -> parent.id.takeUnless { it == rootId }
            else -> currentId
        }
}

data class MovementSubcategories(
    val levels: List<MovementSubcategoryLevel>,
    val validSelection: Boolean,
)

fun FinanceSnapshot.movementSubcategories(
    root: Category?, selectedId: String?, originalId: String?,
): MovementSubcategories {
    if (root == null) return MovementSubcategories(emptyList(), selectedId == null)

    val path = categoryPath(selectedId)
    val pathIsValid = path.size > 1 && path.first().id == root.id &&
        path.all { it.type == root.type } && (selectedId == originalId || path.none(Category::archived))
    val selected = if (pathIsValid) path.drop(1) else emptyList()
    val childrenByParent = categories.filter { it.type == root.type && !it.archived }.groupBy(Category::parentId)
    val levels = buildList {
        var parent: Category = root
        var activeBranch = !root.archived
        for (index in 0..selected.size) {
            val current = selected.getOrNull(index)
            val choices = if (activeBranch) childrenByParent[parent.id].orEmpty() else emptyList()
            val visible = if (current != null && current !in choices) choices + current else choices
            if (visible.isNotEmpty()) {
                add(MovementSubcategoryLevel(parent, current, visible, index == 0 || activeBranch))
            }
            if (current == null) break
            parent = current
            activeBranch = activeBranch && !current.archived
        }
    }
    return MovementSubcategories(levels, selectedId == null || pathIsValid)
}
