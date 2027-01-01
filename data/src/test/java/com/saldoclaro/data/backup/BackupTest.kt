package com.saldoclaro.data.backup

import com.saldoclaro.data.local.IconAppearanceConverters
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth

class BackupTest {
    private val codec = JsonBackupCodec()
    private val demo = checkNotNull(javaClass.getResourceAsStream("/SaldoClaro-demostracion.json"))
        .bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test fun customIconAndColorSurviveBackupAndDatabaseEncoding() {
        val glyph = requireNotNull(EmojiIcon.parse("🦜"))
        val color = requireNotNull(HexIconColor.parse("#5C2E78"))
        val snapshot = FinanceSnapshot(
            accounts = listOf(Account(1, "Ahorros", AccountType.BANK, CurrencyCode.COP, 0,
                icon = glyph, iconColor = color)),
            categories = listOf(Category("pets", "Mascotas", MovementType.EXPENSE, glyph, iconColor = color)),
        )
        val backup = codec.encode(snapshot)
        assertEquals(snapshot, codec.decode(backup))
        val converters = IconAppearanceConverters()
        assertEquals(glyph, converters.glyphFromText(converters.glyphToText(glyph)))
        assertEquals(color, converters.backgroundFromText(converters.backgroundToText(color)))
        assertEquals(CategoryIcon.CASH, converters.glyphFromText("CASH"))
        assertEquals(IconColor.GREEN, converters.backgroundFromText("GREEN"))
    }

    @Test fun demonstrationBackupRoundTripsWithLinkedData() {
        val data = codec.decode(demo)
        assertEquals(7, data.accounts.size)
        assertEquals(9, data.budgets.size)
        assertTrue(data.movements.size > 450)
        assertTrue(data.movements.any { it.type == MovementType.TRANSFER })
        assertTrue(data.monthlyMovements(YearMonth.of(2026, 11)).size > 100)
        assertTrue(data.budgets.all { budget ->
            data.budgetExpenses(budget, budget.window(YearMonth.of(2026, 11).atDay(27))).isNotEmpty()
        })
        assertEquals(data, codec.decode(codec.encode(data)))
    }

    @Test fun missingAccountAndInvalidCategoryHierarchyAreRejected() {
        val data = codec.decode(demo)
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(codec.encode(data.copy(accounts = emptyList())))
        }
        val categories = data.categories.map {
            if (it.id == "FOOD") it.copy(parentId = "FRESH") else it
        }
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(codec.encode(data.copy(categories = categories)))
        }
    }

    @Test fun backupPreservesAnEmptyCategoryList() {
        val data = FinanceSnapshot(
            accounts = listOf(Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0)),
        )
        assertTrue(data.categories.isEmpty())
        assertEquals(data, codec.decode(codec.encode(data)))
    }

    @Test fun backupKeepsCatalogIconsAndProvidesAnIconForOlderApps() {
        val data = FinanceSnapshot(
            accounts = listOf(Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0, icon = CategoryIcon.WALLET)),
            categories = listOf(Category("coffee", "Café", MovementType.EXPENSE, CategoryIcon.COFFEE)),
        )
        val backup = codec.encode(data)
        assertEquals(data, codec.decode(backup))
        val legacyJson = JsonParser.parseString(backup).asJsonObject
        legacyJson.getAsJsonArray("accounts")[0].asJsonObject.remove("catalogIcon")
        legacyJson.getAsJsonArray("categories")[0].asJsonObject.remove("catalogIcon")
        val legacy = codec.decode(legacyJson.toString())
        assertEquals(CategoryIcon.CASH, legacy.accounts.single().icon)
        assertEquals(CategoryIcon.FOOD, legacy.categories.single().icon)
    }

    @Test fun foreignFilesAndNewerVersionsAreReportedAsTypedRules() {
        assertEquals(FinanceRule.BACKUP_FORMAT, assertThrows(FinanceRuleException::class.java) {
            codec.decode("{\"format\":\"otro\",\"version\":1}")
        }.rule)
        assertEquals(FinanceRule.BACKUP_VERSION, assertThrows(FinanceRuleException::class.java) {
            codec.decode("{\"format\":\"saldo-claro\",\"version\":11}")
        }.rule)
    }
}
