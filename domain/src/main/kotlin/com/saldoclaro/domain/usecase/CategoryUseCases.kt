package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.assistant.hasAssistantCategory
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore

class CategoryUseCases internal constructor(private val store: FinanceStore) {
    private val categories = store.categories

    suspend fun createFromAssistant(category: Category): Unit = store.transactions.inTransaction {
        require(category.parentId == null && !category.archived)
        requireRule(categories.find(category.id) == null && !FinanceSnapshot(categories = categories.all())
            .hasAssistantCategory(category.name, category.type), FinanceRule.CATEGORY_EXISTS)
        save(category)
    }

    suspend fun save(category: Category): Unit = store.transactions.inTransaction {
        val name = category.name.trim()
        requireRule(name.isNotEmpty() && name.length <= 50, FinanceRule.NAME_LENGTH)
        requireRule(category.type != MovementType.TRANSFER, FinanceRule.CATEGORY_TYPE)
        val existing = categories.find(category.id)
        requireRule(existing == null || (existing.type == category.type && existing.parentId == category.parentId), FinanceRule.KEEP_CATEGORY_PARENT)
        category.parentId?.let { parentId ->
            val parent = categories.find(parentId)
            requireRule(parent != null && parent.type == category.type &&
                (existing != null || categories.ancestors(parentId).none(Category::archived)), FinanceRule.PARENT_CATEGORY)
        }
        categories.save(category.copy(name = name))
    }

    suspend fun delete(id: String): Unit = store.transactions.inTransaction {
        requireRule(!categories.hasMovements(id) && !store.recurrences.usesCategory(id), FinanceRule.CATEGORY_IN_USE)
        requireRule(!store.templates.usesCategory(id), FinanceRule.CATEGORY_IN_TEMPLATE)
        requireRule(!categories.hasChildren(id), FinanceRule.CATEGORY_HAS_CHILDREN)
        requireRule(store.budgets.all().none { id in it.selectedCategoryIds }, FinanceRule.CATEGORY_IN_BUDGET)
        categories.delete(id)
    }
}
