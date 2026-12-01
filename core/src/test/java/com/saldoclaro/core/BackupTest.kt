package com.saldoclaro.core

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth

class BackupTest {
    private val demo = checkNotNull(javaClass.getResourceAsStream("/SaldoClaro-demostracion.json"))
        .bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test fun demonstrationBackupRoundTripsWithLinkedData() {
        val data = BackupCodec.decode(demo)
        assertEquals(7, data.accounts.size)
        assertEquals(9, data.budgets.size)
        assertTrue(data.movements.size > 450)
        assertTrue(data.movements.any { it.type == MovementType.TRANSFER })
        assertTrue(data.monthlyMovements(YearMonth.of(2026, 11)).size > 100)
        assertTrue(data.budgets.all { budget ->
            data.budgetExpenses(budget, budget.window(YearMonth.of(2026, 11).atDay(27))).isNotEmpty()
        })
        assertEquals(data, BackupCodec.decode(BackupCodec.encode(data)))
    }

    @Test fun missingAccountAndInvalidCategoryHierarchyAreRejected() {
        val data = BackupCodec.decode(demo)
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(data.copy(accounts = emptyList())))
        }
        val categories = data.categories.map {
            if (it.id == "FOOD") it.copy(parentId = "FRESH") else it
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(data.copy(categories = categories)))
        }
    }

    @Test fun backupPreservesAnEmptyCategoryList() {
        val data = FinanceSnapshot(
            accounts = listOf(Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0)),
        )
        assertTrue(data.categories.isEmpty())
        assertEquals(data, BackupCodec.decode(BackupCodec.encode(data)))
    }

    @Test fun backupKeepsCatalogIconsAndProvidesAnIconForOlderApps() {
        val data = FinanceSnapshot(
            accounts = listOf(Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0, icon = CategoryIcon.WALLET)),
            categories = listOf(Category("coffee", "Café", MovementType.EXPENSE, CategoryIcon.COFFEE)),
        )
        val backup = BackupCodec.encode(data)
        assertEquals(data, BackupCodec.decode(backup))
        val legacyJson = JsonParser.parseString(backup).asJsonObject
        legacyJson.getAsJsonArray("accounts")[0].asJsonObject.remove("catalogIcon")
        legacyJson.getAsJsonArray("categories")[0].asJsonObject.remove("catalogIcon")
        val legacy = BackupCodec.decode(legacyJson.toString())
        assertEquals(CategoryIcon.CASH, legacy.accounts.single().icon)
        assertEquals(CategoryIcon.FOOD, legacy.categories.single().icon)
    }
}
