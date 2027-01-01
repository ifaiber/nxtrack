package com.saldoclaro.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE movements ADD COLUMN subcategory TEXT")
        db.execSQL("ALTER TABLE movements ADD COLUMN minuteOfDay INTEGER")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS categories (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                icon TEXT NOT NULL,
                parentId TEXT,
                archived INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_categories_parentId ON categories (parentId)")
        seedCategories(db)
    }
}

internal val migration2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE budgets_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                currency TEXT NOT NULL,
                limitMinor INTEGER NOT NULL,
                accountIds TEXT NOT NULL,
                categoryIds TEXT NOT NULL,
                startDay INTEGER,
                interval INTEGER NOT NULL,
                unit TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO budgets_new (id, name, currency, limitMinor, accountIds, categoryIds, startDay, interval, unit)
            SELECT b.id, COALESCE(c.name, b.category), b.currency, b.limitMinor, '', b.category, NULL, 1, 'MONTH'
            FROM budgets b LEFT JOIN categories c ON c.id = b.category
            """.trimIndent()
        )
        db.execSQL("DROP TABLE budgets")
        db.execSQL("ALTER TABLE budgets_new RENAME TO budgets")
    }
}

internal val migration3To4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN creditLimitMinor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE accounts ADD COLUMN details TEXT NOT NULL DEFAULT ''")
    }
}

internal val migration4To5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN icon TEXT")
        db.execSQL("ALTER TABLE accounts ADD COLUMN iconColor TEXT")
        db.execSQL("ALTER TABLE categories ADD COLUMN iconColor TEXT")
    }
}

internal val migration5To6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val template = """
            template_id INTEGER NOT NULL, template_type TEXT NOT NULL, template_accountId INTEGER NOT NULL,
            template_amountMinor INTEGER NOT NULL, template_destinationId INTEGER, template_receivedMinor INTEGER,
            template_category TEXT, template_subcategory TEXT, template_minuteOfDay INTEGER,
            template_note TEXT NOT NULL, template_day INTEGER NOT NULL
        """.trimIndent()
        db.execSQL("""
            CREATE TABLE recurring_rules (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, $template,
                anchorDay INTEGER NOT NULL, mode TEXT NOT NULL, paused INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE recurring_pending (
                ruleId INTEGER NOT NULL, $template, PRIMARY KEY(ruleId, template_day),
                FOREIGN KEY(ruleId) REFERENCES recurring_rules(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
    }
}

internal val migration6To7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN frequency TEXT NOT NULL DEFAULT 'MONTHLY'")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN remaining INTEGER")
        db.execSQL("ALTER TABLE recurring_pending ADD COLUMN reminderDay INTEGER")
    }
}

internal val migration7To8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE movements ADD COLUMN series_ruleId INTEGER")
        db.execSQL("ALTER TABLE movements ADD COLUMN series_scheduledDay INTEGER")
        listOf("recurring_rules", "recurring_pending").forEach { table ->
            db.execSQL("ALTER TABLE $table ADD COLUMN template_series_ruleId INTEGER")
            db.execSQL("ALTER TABLE $table ADD COLUMN template_series_scheduledDay INTEGER")
        }
        db.execSQL("CREATE UNIQUE INDEX index_movements_series_ruleId_series_scheduledDay ON movements (series_ruleId, series_scheduledDay)")
    }
}

internal val migration8To9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
    }
}

internal val migration9To10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN variableAmount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN monthEnd TEXT NOT NULL DEFAULT 'FIXED_DAY'")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN resumeDay INTEGER")
        db.execSQL("ALTER TABLE recurring_pending ADD COLUMN variableAmount INTEGER NOT NULL DEFAULT 0")
    }
}

internal val migration10To11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS bank_drafts (
                id TEXT NOT NULL PRIMARY KEY,
                sourcePackage TEXT NOT NULL,
                receivedAt INTEGER NOT NULL,
                amountMinor INTEGER NOT NULL,
                currency TEXT NOT NULL,
                merchant TEXT,
                resolved INTEGER NOT NULL
            )"""
        )
    }
}

internal val migration11To12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS account_reconciliations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                accountId INTEGER NOT NULL,
                day INTEGER NOT NULL,
                recordedMinor INTEGER NOT NULL,
                statementMinor INTEGER NOT NULL,
                FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_account_reconciliations_accountId_day ON account_reconciliations (accountId, day)")
    }
}

internal val migration12To13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE budgets ADD COLUMN directCategoryIds TEXT NOT NULL DEFAULT ''")
    }
}

internal val migration13To14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN interval INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN endDay INTEGER")
    }
}

internal val migration14To15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE movements ADD COLUMN externalRecipient TEXT")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN template_externalRecipient TEXT")
        db.execSQL("ALTER TABLE recurring_pending ADD COLUMN template_externalRecipient TEXT")
    }
}

internal val migration15To16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS movement_templates (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                details_id INTEGER NOT NULL,
                details_type TEXT NOT NULL,
                details_accountId INTEGER NOT NULL,
                details_amountMinor INTEGER NOT NULL,
                details_destinationId INTEGER,
                details_receivedMinor INTEGER,
                details_category TEXT,
                details_subcategory TEXT,
                details_minuteOfDay INTEGER,
                details_note TEXT NOT NULL,
                details_day INTEGER NOT NULL,
                details_externalRecipient TEXT,
                details_series_ruleId INTEGER,
                details_series_scheduledDay INTEGER
            )
        """.trimIndent())
    }
}

internal val migration16To17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Unused bank notification drafts of version 0.23: no screen reads them and backups never included them.
        db.execSQL("DROP TABLE IF EXISTS bank_drafts")
    }
}

internal val migration17To18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN goalMinor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE accounts ADD COLUMN goalDay INTEGER")
    }
}

internal val migration18To19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN statementDay INTEGER")
        db.execSQL("ALTER TABLE accounts ADD COLUMN paymentDay INTEGER")
    }
}

internal val migration19To20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // The movement columns are also embedded in rules, pending occurrences and templates.
        db.execSQL("ALTER TABLE movements ADD COLUMN installments INTEGER")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN template_installments INTEGER")
        db.execSQL("ALTER TABLE recurring_pending ADD COLUMN template_installments INTEGER")
        db.execSQL("ALTER TABLE movement_templates ADD COLUMN details_installments INTEGER")
    }
}

// Frozen copy of the categories seeded by the 1 to 2 migration: id, name, type, icon and parent.
private val initialCategories = listOf(
    listOf("FOOD", "Alimentación", "EXPENSE", "FOOD", null),
    listOf("GROCERIES", "Mercado", "EXPENSE", "SHOPPING", "FOOD"),
    listOf("DINING", "Restaurantes", "EXPENSE", "FOOD", "FOOD"),
    listOf("TRANSPORT", "Transporte", "EXPENSE", "TRANSPORT", null),
    listOf("HOME", "Hogar", "EXPENSE", "HOME", null),
    listOf("HEALTH", "Salud", "EXPENSE", "HEALTH", null),
    listOf("LEISURE", "Ocio", "EXPENSE", "LEISURE", null),
    listOf("OTHER_EXPENSE", "Otros gastos", "EXPENSE", "GENERAL", null),
    listOf("SALARY", "Salario", "INCOME", "MONEY", null),
    listOf("OTHER_INCOME", "Otros ingresos", "INCOME", "GENERAL", null),
)

private fun seedCategories(db: SupportSQLiteDatabase) {
    initialCategories.forEach { category ->
        db.execSQL(
            "INSERT INTO categories (id, name, type, icon, parentId, archived) VALUES (?, ?, ?, ?, ?, 0)",
            category.toTypedArray()
        )
    }
}

internal val migrations = arrayOf(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6, migration6To7, migration7To8, migration8To9,
    migration9To10, migration10To11, migration11To12, migration12To13, migration13To14, migration14To15, migration15To16,
    migration16To17, migration17To18,
    migration18To19, migration19To20)
