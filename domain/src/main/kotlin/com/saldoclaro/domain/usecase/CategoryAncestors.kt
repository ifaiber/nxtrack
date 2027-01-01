package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.Category
import com.saldoclaro.domain.repository.CategoryRepository

internal suspend fun CategoryRepository.ancestors(id: String): List<Category> {
    val path = mutableListOf<Category>()
    val visited = mutableSetOf<String>()
    var next: String? = id
    while (next != null && visited.add(next)) {
        val category = find(next) ?: break
        path.add(category)
        next = category.parentId
    }
    return path
}
