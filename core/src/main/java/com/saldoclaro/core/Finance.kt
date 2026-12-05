package com.saldoclaro.core

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.YearMonth

enum class CurrencyCode { COP, USD }
enum class AccountType(val label: String) { BANK("Banco"), CASH("Efectivo"), CREDIT("Tarjeta"), SAVINGS("Ahorros") }
enum class MovementType(val label: String) { EXPENSE("Gasto"), INCOME("Ingreso"), TRANSFER("Transferencia") }
@Entity(tableName = "categories", indices = [Index("parentId")])
data class Category(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: MovementType,
    val icon: IconGlyph,
    val parentId: String? = null,
    val archived: Boolean = false,
    val iconColor: IconBackground? = null,
)

private val initialCategories = listOf(
    Category("FOOD", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD),
    Category("GROCERIES", "Mercado", MovementType.EXPENSE, CategoryIcon.SHOPPING, "FOOD"),
    Category("DINING", "Restaurantes", MovementType.EXPENSE, CategoryIcon.FOOD, "FOOD"),
    Category("TRANSPORT", "Transporte", MovementType.EXPENSE, CategoryIcon.TRANSPORT),
    Category("HOME", "Hogar", MovementType.EXPENSE, CategoryIcon.HOME),
    Category("HEALTH", "Salud", MovementType.EXPENSE, CategoryIcon.HEALTH),
    Category("LEISURE", "Ocio", MovementType.EXPENSE, CategoryIcon.LEISURE),
    Category("OTHER_EXPENSE", "Otros gastos", MovementType.EXPENSE, CategoryIcon.GENERAL),
    Category("SALARY", "Salario", MovementType.INCOME, CategoryIcon.MONEY),
    Category("OTHER_INCOME", "Otros ingresos", MovementType.INCOME, CategoryIcon.GENERAL),
)

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val currency: CurrencyCode,
    val openingMinor: Long,
    val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val creditLimitMinor: Long = 0,
    @ColumnInfo(defaultValue = "''") val details: String = "",
    val icon: IconGlyph? = null,
    val iconColor: IconBackground? = null,
)

@Entity(
    tableName = "movements",
    foreignKeys = [
        ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["destinationId"]),
    ],
    indices = [
        Index("accountId"), Index("destinationId"), Index("day"),
        Index(value = ["series_ruleId", "series_scheduledDay"], unique = true)
    ]
)
data class Movement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: MovementType,
    val accountId: Long,
    val amountMinor: Long,
    val destinationId: Long? = null,
    val receivedMinor: Long? = null,
    val category: String? = null,
    val subcategory: String? = null,
    val minuteOfDay: Int? = null,
    val note: String = "",
    val day: Long,
    @Embedded(prefix = "series_") val occurrence: SeriesOccurrence? = null,
    val externalRecipient: String? = null,
) {
    val isExternalTransfer: Boolean get() = type == MovementType.TRANSFER && destinationId == null
}

const val MAX_EXTERNAL_RECIPIENT_LENGTH = 80

internal fun Movement.hasValidTransferDestination(source: Account, destination: Account?, variable: Boolean = false): Boolean {
    if (isExternalTransfer) {
        return receivedMinor == null && (externalRecipient?.length ?: 0) <= MAX_EXTERNAL_RECIPIENT_LENGTH
    }
    return destination != null && source.id != destination.id && externalRecipient == null &&
        if (variable) receivedMinor == null
        else receivedMinor != null && receivedMinor in 1..MAX_MINOR &&
            (source.currency != destination.currency || amountMinor == receivedMinor)
}

internal inline fun Movement.forEachAccountDelta(add: (accountId: Long, delta: Long) -> Unit) {
    add(accountId, if (type == MovementType.INCOME) amountMinor else -amountMinor)
    if (destinationId != null && receivedMinor != null) add(destinationId, receivedMinor)
}

data class FinanceSnapshot(
    val accounts: List<Account> = emptyList(),
    val movements: List<Movement> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val categories: List<Category> = emptyList(),
    val recurrence: RecurringState = RecurringState(),
    val reconciliations: List<AccountReconciliation> = emptyList(),
    val movementTemplates: List<MovementTemplate> = emptyList(),
) {
    val reconciliationsByAccount: Map<Long, List<AccountReconciliation>> by lazy {
        reconciliations.sortedWith(compareByDescending(AccountReconciliation::day).thenByDescending(AccountReconciliation::id))
            .groupBy(AccountReconciliation::accountId)
    }

    private val netByAccount: Map<Long, Long> by lazy {
        buildMap {
            movements.forEach { movement ->
                movement.forEachAccountDelta { accountId, delta ->
                    put(accountId, getOrDefault(accountId, 0L) + delta)
                }
            }
            reconciliations.forEach {
                put(it.accountId, getOrDefault(it.accountId, 0L) + it.adjustmentMinor)
            }
        }
    }

    val categoryById: Map<String, Category> by lazy { categories.associateBy(Category::id) }
    val accountById: Map<Long, Account> by lazy { accounts.associateBy(Account::id) }

    fun categoryPath(id: String?): List<Category> {
        val visited = mutableSetOf<String>()
        return generateSequence(id?.let(categoryById::get)) { item ->
            item.parentId?.let(categoryById::get)
        }.takeWhile { visited.add(it.id) }.toList().asReversed()
    }

    fun movementTitle(movement: Movement): String =
        movement.category?.let { categoryById[it]?.name } ?: movement.type.label

    fun balance(account: Account): Long = account.openingMinor + (netByAccount[account.id] ?: 0L)

    fun balanceAt(account: Account, throughDay: Long): Long {
        var balance = account.openingMinor
        movements.forEach { movement ->
            if (movement.day <= throughDay) movement.forEachAccountDelta { id, delta ->
                if (account.id == id) balance += delta
            }
        }
        return balance + reconciliationsByAccount[account.id].orEmpty()
            .filter { it.day <= throughDay }.sumOf(AccountReconciliation::adjustmentMinor)
    }

    fun monthlyMovements(month: YearMonth): List<Movement> = movementsIn(MonthCycle().window(month))

    fun movementsIn(window: DateWindow): List<Movement> {
        val start = window.start.toEpochDay()
        val endExclusive = window.endExclusive.toEpochDay()
        return movements.filter { it.day >= start && it.day < endExclusive }
    }


}

interface FinanceRepository {
    val snapshot: Flow<FinanceSnapshot>
    suspend fun backup(): FinanceSnapshot
    suspend fun restore(backup: FinanceSnapshot)
    suspend fun saveAccount(account: Account, currentBalance: Long? = null)
    suspend fun reconcileAccount(
        accountId: Long, day: Long, statementMinor: Long, expectedBalanceMinor: Long, applyAdjustment: Boolean,
    ): ReconciliationResult
    suspend fun archiveAccount(account: Account, archived: Boolean)
    val recurrence: Flow<RecurringState>
    suspend fun processRecurrences(now: ZonedDateTime = ZonedDateTime.now())
    suspend fun saveMovementTemplate(template: MovementTemplate)
    suspend fun deleteMovementTemplate(id: Long)
    suspend fun saveMovement(movement: Movement, repeat: RepeatSettings? = null)
    suspend fun scheduleRecurrence(movement: Movement, settings: RepeatSettings)
    suspend fun editMovement(movement: Movement, scope: SeriesScope)
    suspend fun updateRecurrence(id: Long, movement: Movement, settings: RepeatSettings)
    suspend fun deleteRecurrence(id: Long)
    suspend fun pauseRecurrence(id: Long, paused: Boolean, today: Long, resumeDay: Long? = null)
    suspend fun skipRecurrence(id: Long, scheduledDay: Long)
    suspend fun remindOccurrenceLater(id: Long, day: Long, today: Long)
    suspend fun resolveOccurrence(id: Long, day: Long, movement: Movement? = null)
    suspend fun deleteMovement(movement: Movement, scope: SeriesScope = SeriesScope.SINGLE)
    suspend fun createAssistantCategory(category: Category)
    suspend fun saveCategory(category: Category)
    suspend fun deleteCategory(id: String)
    suspend fun saveBudget(budget: Budget)
    suspend fun deleteBudget(budget: Budget)
}

@Dao
internal interface FinanceDao {
    @Query("SELECT * FROM accounts ORDER BY archived, id")
    fun accounts(): Flow<List<Account>>

    @Query("SELECT * FROM movements ORDER BY day DESC, minuteOfDay DESC, id DESC")
    fun movements(): Flow<List<Movement>>

    @Query("SELECT * FROM budgets ORDER BY id")
    fun budgets(): Flow<List<Budget>>

    @Query("SELECT * FROM categories ORDER BY archived, name COLLATE NOCASE")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM accounts ORDER BY archived, id")
    suspend fun backupAccounts(): List<Account>

    @Query("SELECT * FROM movements ORDER BY day DESC, minuteOfDay DESC, id DESC")
    suspend fun backupMovements(): List<Movement>

    @Query("SELECT * FROM budgets ORDER BY id")
    suspend fun backupBudgets(): List<Budget>

    @Query("SELECT * FROM categories ORDER BY archived, name COLLATE NOCASE")
    suspend fun backupCategories(): List<Category>

    @Query("DELETE FROM movements") suspend fun clearMovements()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM categories") suspend fun clearCategories()

    @Insert suspend fun restoreAccounts(accounts: List<Account>)
    @Insert suspend fun restoreCategories(categories: List<Category>)
    @Insert suspend fun restoreMovements(movements: List<Movement>)
    @Insert suspend fun restoreBudgets(budgets: List<Budget>)

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun category(id: String): Category?

    @Query("SELECT EXISTS(SELECT 1 FROM categories WHERE parentId = :id)")
    suspend fun hasSubcategories(id: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM movements WHERE category = :id OR subcategory = :id)")
    suspend fun hasCategoryMovements(id: String): Boolean

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: String)

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun account(id: Long): Account?

    @Query("""
        SELECT COALESCE(SUM(
            CASE
                WHEN destinationId = :id THEN receivedMinor
                WHEN type = 'INCOME' THEN amountMinor
                ELSE -amountMinor
            END
        ), 0) FROM movements WHERE (accountId = :id OR destinationId = :id) AND day <= :throughDay
    """)
    suspend fun accountMovementNet(id: Long, throughDay: Long): Long

    @Query("SELECT * FROM account_reconciliations ORDER BY day DESC, id DESC")
    fun reconciliations(): Flow<List<AccountReconciliation>>

    @Query("SELECT * FROM account_reconciliations ORDER BY day DESC, id DESC")
    suspend fun backupReconciliations(): List<AccountReconciliation>

    @Query("SELECT * FROM account_reconciliations WHERE accountId = :id ORDER BY day DESC, id DESC LIMIT 1")
    suspend fun latestReconciliation(id: Long): AccountReconciliation?

    @Query("SELECT COALESCE(SUM(statementMinor - recordedMinor), 0) FROM account_reconciliations WHERE accountId = :id AND day <= :throughDay")
    suspend fun reconciliationNet(id: Long, throughDay: Long): Long

    @Insert suspend fun insert(reconciliation: AccountReconciliation)
    @Insert suspend fun restoreReconciliations(reconciliations: List<AccountReconciliation>)

    @Query("SELECT * FROM movements WHERE id = :id")
    suspend fun movement(id: Long): Movement?

    @Query("SELECT * FROM movements WHERE series_ruleId = :ruleId AND series_scheduledDay > :day")
    suspend fun laterMovements(ruleId: Long, day: Long): List<Movement>

    @Query("DELETE FROM movements WHERE series_ruleId = :ruleId AND series_scheduledDay >= :day")
    suspend fun deleteSeriesFrom(ruleId: Long, day: Long)

    @Insert suspend fun insert(movement: Movement)

    @Query("UPDATE accounts SET archived = :archived WHERE id = :id")
    suspend fun archive(id: Long, archived: Boolean)

    @Upsert suspend fun save(category: Category)
    @Upsert suspend fun save(account: Account)
    @Upsert suspend fun save(movement: Movement)
    @Upsert suspend fun save(budget: Budget)
    @Delete suspend fun delete(movement: Movement)
    @Delete suspend fun delete(budget: Budget)
}

@Database(entities = [Account::class, Movement::class, Budget::class, Category::class, RecurringRule::class, PendingOccurrence::class, BankDraft::class, AccountReconciliation::class, MovementTemplate::class], version = 16)
@TypeConverters(BudgetConverters::class, IconAppearanceConverters::class)
internal abstract class FinanceDatabase : RoomDatabase() {
    abstract fun finance(): FinanceDao
    abstract fun recurrences(): RecurrenceDao
    abstract fun movementTemplates(): MovementTemplateDao
}

fun localFinanceRepository(context: Context): FinanceRepository = RoomFinanceRepository(
    Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, "saldo-claro.db")
        .addMigrations(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6, migration6To7, migration7To8, migration8To9, migration9To10, migration10To11, migration11To12, migration12To13, migration13To14, migration14To15, migration15To16)
        .build()
)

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

internal val migration12To13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE budgets ADD COLUMN directCategoryIds TEXT NOT NULL DEFAULT ''")
    }
}

private fun seedCategories(db: SupportSQLiteDatabase) {
    initialCategories.forEach { category ->
        db.execSQL(
            "INSERT INTO categories (id, name, type, icon, parentId, archived) VALUES (?, ?, ?, ?, ?, 0)",
            arrayOf(category.id, category.name, category.type.name, category.icon.name, category.parentId)
        )
    }
}

internal val migration14To15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE movements ADD COLUMN externalRecipient TEXT")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN template_externalRecipient TEXT")
        db.execSQL("ALTER TABLE recurring_pending ADD COLUMN template_externalRecipient TEXT")
    }
}

internal class RoomFinanceRepository(private val database: FinanceDatabase) : FinanceRepository {
    private val dao = database.finance()
    private val templates = database.movementTemplates()
    private val recurring = RoomRecurrences(database, ::validatedMovement)
    override val recurrence = recurring.state
    override val snapshot = combine(
        dao.accounts(), dao.movements(), dao.budgets(), dao.categories(), dao.reconciliations(),
    ) { accounts, movements, budgets, categories, reconciliations ->
        FinanceSnapshot(accounts, movements, budgets, categories, reconciliations = reconciliations)
    }.combine(templates.watch()) { data, saved -> data.copy(movementTemplates = saved) }

    override suspend fun saveMovementTemplate(template: MovementTemplate) = database.withTransaction {
        val name = template.name.trim()
        require(name.isNotEmpty() && name.length <= MAX_TEMPLATE_NAME_LENGTH) { "Escribe un nombre para la plantilla." }
        require(template.id == 0L || templates.exists(template.id)) { "La plantilla ya no está disponible." }
        val movement = template.movement.copy(id = 0, day = 0, minuteOfDay = null, occurrence = null)
            .validatedTemplateAmount(template.amountUndefined, ::validatedMovement)
        templates.save(template.copy(name = name, movement = movement))
    }

    override suspend fun deleteMovementTemplate(id: Long) = templates.delete(id)

    override suspend fun processRecurrences(now: ZonedDateTime) = recurring.processDue(now)
    override suspend fun scheduleRecurrence(movement: Movement, settings: RepeatSettings) {
        database.withTransaction {
            val earliest = today()
            require(settings.firstDay != null && settings.firstDay >= earliest) { "Selecciona hoy o una fecha futura." }
            recurring.create(movement, settings, earliest)
        }
    }

    override suspend fun updateRecurrence(id: Long, movement: Movement, settings: RepeatSettings) = recurring.update(id, movement, settings)
    override suspend fun deleteRecurrence(id: Long) = recurring.deleteRule(id)
    override suspend fun pauseRecurrence(id: Long, paused: Boolean, today: Long, resumeDay: Long?) = recurring.pause(id, paused, today, resumeDay)
    override suspend fun skipRecurrence(id: Long, scheduledDay: Long) = recurring.skipNext(id, scheduledDay)
    override suspend fun remindOccurrenceLater(id: Long, day: Long, today: Long) = recurring.remindLater(id, day, today)
    override suspend fun resolveOccurrence(id: Long, day: Long, movement: Movement?) = recurring.confirm(id, day, movement)

    override suspend fun backup(): FinanceSnapshot = database.withTransaction {
        val recurrences = database.recurrences()
        FinanceSnapshot(dao.backupAccounts(), dao.backupMovements(), dao.backupBudgets(), dao.backupCategories(),
            RecurringState(recurrences.rules(), recurrences.pending()), dao.backupReconciliations(), templates.all())
    }

    override suspend fun restore(backup: FinanceSnapshot) = database.withTransaction {
        backup.validateBackup()
        val recurrences = database.recurrences()
        templates.clear()
        recurrences.clearRules()
        dao.clearMovements()
        dao.clearBudgets()
        dao.clearAccounts()
        dao.clearCategories()
        dao.restoreAccounts(backup.accounts)
        dao.restoreReconciliations(backup.reconciliations)
        dao.restoreCategories(backup.categories)
        dao.restoreMovements(backup.movements)
        dao.restoreBudgets(backup.budgets)
        recurrences.restoreRules(backup.recurrence.rules)
        recurrences.restorePending(backup.recurrence.pending)
        templates.restore(backup.movementTemplates)
    }

    override suspend fun saveAccount(account: Account, currentBalance: Long?) = database.withTransaction {
        val name = account.name.trim()
        require(name.isNotEmpty() && name.length <= 50) { "Escribe un nombre de hasta 50 caracteres." }
        require(account.creditLimitMinor in 0..MAX_MINOR) { "Revisa el límite de crédito." }
        require(account.details.length <= 500) { "Escribe hasta 500 caracteres en detalles." }
        val previous = if (account.id == 0L) null else requireNotNull(dao.account(account.id)) {
            "La cuenta ya no está disponible."
        }
        require(previous == null || previous.currency == account.currency) { "La moneda de una cuenta existente se conserva." }
        val opening = if (currentBalance == null) {
            previous?.openingMinor ?: account.openingMinor
        } else {
            val net = previous?.let { accountNet(it.id, today()) } ?: 0L
            openingForCurrentBalance(currentBalance, net)
        }
        require(opening in -MAX_MINOR..MAX_MINOR) { "El ajuste excede el rango permitido para el saldo inicial." }
        dao.save(account.copy(name = name, openingMinor = opening,
            creditLimitMinor = if (account.type == AccountType.CREDIT) account.creditLimitMinor else 0,
            details = account.details.trim(), archived = previous?.archived ?: account.archived))
    }

    private suspend fun accountNet(id: Long, day: Long): Long =
        dao.accountMovementNet(id, day) + dao.reconciliationNet(id, day)

    override suspend fun reconcileAccount(
        accountId: Long, day: Long, statementMinor: Long, expectedBalanceMinor: Long, applyAdjustment: Boolean,
    ): ReconciliationResult = database.withTransaction {
        val account = requireNotNull(dao.account(accountId)) { "La cuenta ya no está disponible." }
        require(!account.archived) { "La cuenta está archivada." }
        val latest = dao.latestReconciliation(accountId)
        require(day in (latest?.day ?: firstReconciliationDay)..today()) { "Revisa la fecha de conciliación." }
        val recorded = account.openingMinor + accountNet(accountId, day)
        require(reconciliationDifference(recorded, statementMinor) != null) { "Revisa el importe de conciliación." }
        if (latest?.day == day && latest.statementMinor == statementMinor && recorded == statementMinor) {
            return@withTransaction ReconciliationResult.SAVED
        }
        if (recorded != expectedBalanceMinor) return@withTransaction ReconciliationResult.BALANCE_CHANGED
        require(recorded == statementMinor || applyAdjustment) { "Confirma el ajuste de saldo." }
        dao.insert(AccountReconciliation(accountId = accountId, day = day,
            recordedMinor = recorded, statementMinor = statementMinor))
        ReconciliationResult.SAVED
    }

    override suspend fun archiveAccount(account: Account, archived: Boolean) {
        dao.archive(account.id, archived)
    }

    override suspend fun saveMovement(movement: Movement, repeat: RepeatSettings?): Unit = database.withTransaction {
        require(repeat == null || movement.id == 0L) { "Crea un movimiento nuevo para programar la repetición." }
        if (movement.id != 0L) {
            editMovement(movement, SeriesScope.SINGLE)
        } else {
            val entry = movement.copy(occurrence = null)
            if (repeat?.variableAmount == true) {
                recurring.create(entry, repeat)
            } else {
                val validated = validatedMovement(entry)
                val occurrence = repeat?.let { recurring.create(validated, it) }
                dao.insert(validated.copy(occurrence = occurrence))
            }
        }
    }

    override suspend fun editMovement(movement: Movement, scope: SeriesScope) = database.withTransaction {
        val previous = requireNotNull(dao.movement(movement.id)) { "Este movimiento ya no existe." }
        val updated = validatedMovement(movement.copy(occurrence = previous.occurrence))
        val occurrence = previous.occurrence
        if (scope == SeriesScope.THIS_AND_FUTURE && occurrence != null) {
            recurring.editFrom(occurrence, MovementEdits(previous, updated))
        }
        dao.save(updated)
    }

    private suspend fun validatedMovement(movement: Movement): Movement {
        require(movement.amountMinor in 1..MAX_MINOR) { "Introduce un importe mayor que cero." }
        require(movement.minuteOfDay == null || movement.minuteOfDay in 0 until 1440) { "Revisa la hora." }
        val previous = if (movement.id == 0L) null else dao.movement(movement.id)
        val source = requireNotNull(dao.account(movement.accountId)) { "Selecciona una cuenta." }
        require(!source.archived || previous?.accountId == source.id) { "La cuenta está archivada." }
        return if (movement.type == MovementType.TRANSFER) {
            val destination = movement.destinationId?.let { dao.account(it) }
            val transfer = movement.copy(category = null, subcategory = null, note = movement.note.trim(),
                externalRecipient = movement.externalRecipient?.trim()?.takeUnless(String::isBlank))
            require(transfer.hasValidTransferDestination(source, destination)) { "Revisa el destino y el importe de la transferencia." }
            require(destination == null || !destination.archived || previous?.destinationId == destination.id) { "El destino está archivado." }
            transfer
        } else {
            val category = movement.category?.let { dao.category(it) }
            require(category?.type == movement.type && category.parentId == null &&
                (!category.archived || previous?.category == category.id)) { "Selecciona una categoría activa." }
            movement.subcategory?.let { id ->
                require(id != category.id) { "Selecciona una subcategoría válida." }
                val path = categoryAncestors(id)
                require(path.firstOrNull()?.id == id && path.lastOrNull()?.id == category.id &&
                    (previous?.subcategory == id || path.none(Category::archived))) {
                    "Selecciona una subcategoría activa."
                }
            }
            movement.copy(destinationId = null, receivedMinor = null, externalRecipient = null, note = movement.note.trim())
        }
    }

    override suspend fun deleteMovement(movement: Movement, scope: SeriesScope) = database.withTransaction {
        val saved = dao.movement(movement.id) ?: return@withTransaction
        val occurrence = saved.occurrence
        if (scope == SeriesScope.THIS_AND_FUTURE && occurrence != null) {
            recurring.stopFrom(occurrence)
        } else {
            dao.delete(saved)
        }
    }

    override suspend fun createAssistantCategory(category: Category) = database.withTransaction {
        require(category.parentId == null && !category.archived)
        require(dao.category(category.id) == null && !FinanceSnapshot(categories = dao.backupCategories())
            .hasAssistantCategory(category.name, category.type)) { "Ya existe una categoría con este nombre." }
        saveCategory(category)
    }

    override suspend fun saveCategory(category: Category) = database.withTransaction {
        val name = category.name.trim()
        require(name.isNotEmpty() && name.length <= 50) { "Escribe un nombre de hasta 50 caracteres." }
        require(category.type != MovementType.TRANSFER) { "Elige ingreso o gasto." }
        val existing = dao.category(category.id)
        require(existing == null || (existing.type == category.type && existing.parentId == category.parentId)) {
            "El tipo y la categoría superior se conservan."
        }
        category.parentId?.let { parentId ->
            val parent = dao.category(parentId)
            require(parent != null && parent.type == category.type &&
                (existing != null || categoryAncestors(parentId).none(Category::archived))) {
                "Selecciona una categoría superior válida."
            }
        }
        dao.save(category.copy(name = name))
    }

    private suspend fun categoryAncestors(id: String): List<Category> {
        val path = mutableListOf<Category>()
        val visited = mutableSetOf<String>()
        var next: String? = id
        while (next != null && visited.add(next)) {
            val category = dao.category(next) ?: break
            path.add(category)
            next = category.parentId
        }
        return path
    }

    override suspend fun deleteCategory(id: String) = database.withTransaction {
        require(!dao.hasCategoryMovements(id) && !database.recurrences().usesCategory(id)) {
            "Esta categoría tiene movimientos o recurrencias vinculados. Puedes archivarla."
        }
        require(!templates.usesCategory(id)) { "Esta categoría está vinculada a una plantilla. Puedes archivarla." }
        require(!dao.hasSubcategories(id)) {
            "Esta categoría tiene subcategorías. Puedes archivarla."
        }
        require(dao.backupBudgets().none { id in it.selectedCategoryIds }) {
            "Esta categoría está vinculada a un presupuesto. Puedes archivarla."
        }
        dao.deleteCategory(id)
    }

    override suspend fun saveBudget(budget: Budget) = database.withTransaction {
        val name = budget.name.trim()
        require(name.isNotEmpty() && name.length <= 50 && budget.limitMinor in 1..MAX_MINOR) {
            "Escribe un nombre y un límite mayor que cero."
        }
        require(budget.interval in 1..24 &&
            (budget.startDay != null || budget.unit == BudgetUnit.MONTH && budget.interval == 1)) {
            "Revisa el intervalo y la fecha de inicio."
        }
        require(budget.accountIds.all {
            val account = it.toLongOrNull()?.let { id -> dao.account(id) }
            account?.currency == budget.currency
        }) { "Las cuentas deben estar en la moneda del presupuesto." }
        require(budget.selectedCategoryIds.all { dao.category(it)?.type == MovementType.EXPENSE }) {
            "Selecciona categorías de gasto."
        }
        dao.save(budget.copy(name = name))
    }

    override suspend fun deleteBudget(budget: Budget) = dao.delete(budget)
}

internal const val MAX_MINOR = 100_000_000_000_000L
private val amountPattern = Regex("-?\\d{1,13}(?:[.,]\\d{1,2})?")

fun parseMinor(value: String): Long? {
    val clean = value.trim()
    if (!amountPattern.matches(clean)) return null
    val minor = clean.replace(',', '.').toBigDecimal().movePointRight(2).longValueExact()
    return minor.takeIf { it in -MAX_MINOR..MAX_MINOR }
}

fun amountInput(minor: Long): String = BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()

fun today(): Long = LocalDate.now().toEpochDay()
