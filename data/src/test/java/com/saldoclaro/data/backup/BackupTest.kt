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

    @Test fun savingsGoalsUseVersionElevenAndAreOmittedWithoutOne() {
        val plain = Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0)
        // The date may already have passed when the backup is read.
        val data = FinanceSnapshot(accounts = listOf(plain.copy(goalMinor = 500_000, goalDay = 10_000),
            Account(2, "Viaje", AccountType.SAVINGS, CurrencyCode.USD, 0, goalMinor = 1),
            plain.copy(id = 3)))
        val backup = JsonParser.parseString(codec.encode(data)).asJsonObject
        assertEquals(11, backup["version"].asInt)
        val rows = backup.getAsJsonArray("accounts").map { it.asJsonObject }
        assertEquals("1997-05-19", rows[0]["goalDate"].asString)
        assertFalse(rows[1].has("goalDate"))
        assertFalse(rows[2].has("goalMinor") || rows[2].has("goalDate"))
        assertEquals(data, codec.decode(backup.toString()))

        val without = FinanceSnapshot(accounts = listOf(plain))
        assertEquals(5, JsonParser.parseString(codec.encode(without)).asJsonObject["version"].asInt)
        val templates = without.copy(movementTemplates = listOf(MovementTemplate(1, "Café",
            Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 100, category = "c", day = 0))),
            categories = listOf(Category("c", "Comida", MovementType.EXPENSE, CategoryIcon.FOOD)))
        assertEquals(10, JsonParser.parseString(codec.encode(templates)).asJsonObject["version"].asInt)
    }

    @Test fun invalidSavingsGoalsAreRejected() {
        val account = Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0)
        listOf(
            account.copy(goalMinor = -1),
            account.copy(goalMinor = 100_000_000_000_000_001),
            account.copy(goalDay = 20_000),
            account.copy(type = AccountType.CREDIT, goalMinor = 100),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) {
                FinanceSnapshot(accounts = listOf(invalid)).validateBackup()
            }
        }
    }

    @Test fun cardDatesUseVersionTwelveAndAreOmittedWithoutThem() {
        val card = Account(1, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, 0)
        val data = FinanceSnapshot(accounts = listOf(card.copy(statementDay = 15, paymentDay = 5), card.copy(id = 2)))
        val backup = JsonParser.parseString(codec.encode(data)).asJsonObject
        assertEquals(12, backup["version"].asInt)
        val rows = backup.getAsJsonArray("accounts").map { it.asJsonObject }
        assertEquals(15 to 5, rows[0]["statementDay"].asInt to rows[0]["paymentDay"].asInt)
        assertFalse(rows[1].has("statementDay") || rows[1].has("paymentDay"))
        assertEquals(data, codec.decode(backup.toString()))
        assertEquals(5, JsonParser.parseString(codec.encode(FinanceSnapshot(accounts = listOf(card))))
            .asJsonObject["version"].asInt)
    }

    @Test fun invalidCardDatesAreRejected() {
        val card = Account(1, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, 0, statementDay = 15, paymentDay = 5)
        listOf(
            card.copy(paymentDay = null),
            card.copy(statementDay = null),
            card.copy(statementDay = 0),
            card.copy(paymentDay = 32),
            card.copy(type = AccountType.BANK),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) {
                FinanceSnapshot(accounts = listOf(invalid)).validateBackup()
            }
        }
    }

    @Test fun foreignFilesAndNewerVersionsAreReportedAsTypedRules() {
        assertEquals(FinanceRule.BACKUP_FORMAT, assertThrows(FinanceRuleException::class.java) {
            codec.decode("{\"format\":\"otro\",\"version\":1}")
        }.rule)
        assertEquals(FinanceRule.BACKUP_VERSION, assertThrows(FinanceRuleException::class.java) {
            codec.decode("{\"format\":\"saldo-claro\",\"version\":13}")
        }.rule)
    }
}
