package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.*
import org.junit.Test

class MovementSubcategoriesTest {
    private val food = Category("food", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD)
    private val market = food.copy(id = "market", name = "Mercado", parentId = food.id)
    private val produce = food.copy(id = "produce", name = "Frutas", parentId = market.id)
    private val restaurant = food.copy(id = "restaurant", name = "Restaurantes", parentId = food.id)
    private val data = FinanceSnapshot(categories = listOf(food, market, produce, restaurant))

    @Test
    fun eachLevelShowsOnlyDirectChildrenAndCanStopAtAnyDepth() {
        val root = data.movementSubcategories(food, null, null)
        assertEquals(listOf(market, restaurant), root.levels.single().choices)
        assertTrue(root.validSelection)

        val intermediate = data.movementSubcategories(food, market.id, null)
        assertEquals(listOf(market, null), intermediate.levels.map { it.selected })
        assertEquals(listOf(produce), intermediate.levels.last().choices)
        assertTrue(intermediate.validSelection)

        val leaf = data.movementSubcategories(food, produce.id, null)
        assertEquals(listOf(market, produce), leaf.levels.map { it.selected })
        assertTrue(leaf.validSelection)
        assertEquals(listOf(restaurant), data.movementSubcategories(food, restaurant.id, null).levels.map { it.selected })
    }

    @Test
    fun tappingSelectedSubcategoriesStepsBackWithoutRemovingRoot() {
        val path = data.movementSubcategories(food, produce.id, null)
        assertEquals(market.id, path.levels.last().selectionAfterTap(produce.id, food.id, produce.id))
        assertNull(path.levels.first().selectionAfterTap(market.id, food.id, produce.id))
        assertEquals(restaurant.id, path.levels.first().selectionAfterTap(restaurant.id, food.id, produce.id))
    }

    @Test
    fun existingArchivedPathCanBeKeptWithoutOfferingNewSelectionsUnderIt() {
        val archivedMarket = market.copy(archived = true)
        val snapshot = data.copy(categories = listOf(food, archivedMarket, produce, restaurant))
        val original = snapshot.movementSubcategories(food, produce.id, produce.id)
        assertTrue(original.validSelection)
        assertEquals(listOf(archivedMarket, produce), original.levels.map { it.selected })
        assertFalse(original.levels.last().canClear)
        assertEquals(produce.id, original.levels.last().selectionAfterTap(produce.id, food.id, produce.id))

        val new = snapshot.movementSubcategories(food, produce.id, null)
        assertFalse(new.validSelection)
        assertEquals(listOf(restaurant), new.levels.single().choices)
    }
}
