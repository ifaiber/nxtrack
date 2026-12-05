package com.saldoclaro.core

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class RecurrenceMode(val label: String) {
    AUTOMATIC("Automático"), MANUAL("Confirmación manual")
}

data class RepeatSettings(
    val mode: RecurrenceMode,
    val frequency: RepeatFrequency = RepeatFrequency.MONTHLY,
    val firstDay: Long? = null,
    val remaining: Int? = null,
    val variableAmount: Boolean = false,
    val monthEnd: MonthEnd = MonthEnd.FIXED_DAY,
    val interval: Int = 1,
    val endDay: Long? = null,
) {
    fun firstOccurrence(earliestDay: Long, anchorDay: Int): Long {
        val reference = firstDay ?: earliestDay
        return when {
            frequency == RepeatFrequency.BUSINESS_DAYS -> LocalDate.ofEpochDay(reference).onWeekday().toEpochDay()
            monthEnd == MonthEnd.FIXED_DAY -> reference
            else -> frequency.resume(reference, anchorDay, reference, monthEnd)
        }
    }
}

enum class MonthEnd {
    FIXED_DAY, LAST_DAY, LAST_WEEKDAY;

    internal fun date(month: YearMonth, anchor: Int): LocalDate {
        if (this == FIXED_DAY) return month.atDay(minOf(anchor, month.lengthOfMonth()))
        val last = month.atEndOfMonth()
        if (this == LAST_DAY) return last
        return when (last.dayOfWeek) {
            DayOfWeek.SATURDAY -> last.minusDays(1)
            DayOfWeek.SUNDAY -> last.minusDays(2)
            else -> last
        }
    }
}

enum class RepeatFrequency {
    DAILY, WEEKLY, EVERY_TWO_WEEKS, MONTHLY, YEARLY, BUSINESS_DAYS;

    fun next(day: Long, anchorDay: Int, monthEnd: MonthEnd = MonthEnd.FIXED_DAY, interval: Int = 1): Long {
        val date = LocalDate.ofEpochDay(day)
        val weekday = date.dayOfWeek.value
        val origin = if (this == BUSINESS_DAYS && weekday > 5) date.minusDays(weekday - 5L) else date
        return dateAt(origin, anchorDay, monthEnd, interval.toLong()).toEpochDay()
    }

    internal fun resume(
        day: Long, anchorDay: Int, today: Long, monthEnd: MonthEnd = MonthEnd.FIXED_DAY, interval: Int = 1,
    ): Long {
        val origin = LocalDate.ofEpochDay(day)
        val target = LocalDate.ofEpochDay(maxOf(day, today))
        if (origin == target && monthEnd == MonthEnd.FIXED_DAY && this != BUSINESS_DAYS) return day
        val days = target.toEpochDay() - day
        val units = when (this) {
            DAILY -> days
            WEEKLY -> days / 7
            EVERY_TWO_WEEKS -> days / 14
            BUSINESS_DAYS -> {
                val weekday = origin.onWeekday()
                val elapsed = (target.toEpochDay() - weekday.toEpochDay()).coerceAtLeast(0)
                elapsed / 7 * 5 + (0L until elapsed % 7).count { weekday.plusDays(it).dayOfWeek.value <= 5 }
            }
            MONTHLY -> ChronoUnit.MONTHS.between(YearMonth.from(origin), YearMonth.from(target))
            YEARLY -> (target.year - origin.year).toLong()
        }
        val index = units / interval
        val candidate = if (index == 0L && monthEnd == MonthEnd.FIXED_DAY && this != BUSINESS_DAYS) origin
            else dateAt(origin, anchorDay, monthEnd, index * interval)
        return (if (candidate >= target) candidate else dateAt(origin, anchorDay, monthEnd, (index + 1) * interval)).toEpochDay()
    }

    private fun dateAt(date: LocalDate, anchor: Int, monthEnd: MonthEnd, units: Long): LocalDate = when (this) {
        DAILY -> date.plusDays(units)
        WEEKLY -> date.plusWeeks(units)
        EVERY_TWO_WEEKS -> date.plusWeeks(units * 2)
        BUSINESS_DAYS -> {
            val start = date.onWeekday()
            val weekday = start.dayOfWeek.value - 1
            start.plusDays(units + 2 * ((weekday + units) / 5))
        }
        MONTHLY -> monthEnd.date(YearMonth.from(date).plusMonths(units), anchor)
        YEARLY -> MonthEnd.FIXED_DAY.date(YearMonth.from(date).plusYears(units), anchor)
    }
}

private fun LocalDate.onWeekday(): LocalDate =
    if (dayOfWeek.value <= 5) this else plusDays(8L - dayOfWeek.value)

const val MAX_REPEAT_INTERVAL = 999
const val DEFAULT_RECURRENCE_MINUTE = 9 * 60

fun recurrenceTime(day: Long, minuteOfDay: Int?, zone: ZoneId): ZonedDateTime =
    LocalDate.ofEpochDay(day).atTime(LocalTime.ofSecondOfDay((minuteOfDay ?: DEFAULT_RECURRENCE_MINUTE) * 60L))
        .atZone(zone)

internal fun Movement.isDueAt(now: ZonedDateTime): Boolean =
    !recurrenceTime(day, minuteOfDay, now.zone).isAfter(now)

@Entity(tableName = "recurring_rules")
data class RecurringRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @Embedded(prefix = "template_") val template: Movement,
    val anchorDay: Int,
    val mode: RecurrenceMode,
    val paused: Boolean = false,
    @ColumnInfo(defaultValue = "'MONTHLY'") val frequency: RepeatFrequency = RepeatFrequency.MONTHLY,
    val remaining: Int? = null,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val variableAmount: Boolean = false,
    @ColumnInfo(defaultValue = "'FIXED_DAY'") val monthEnd: MonthEnd = MonthEnd.FIXED_DAY,
    val resumeDay: Long? = null,
    @ColumnInfo(defaultValue = "1") val interval: Int = 1,
    val endDay: Long? = null,
) {
    val settings: RepeatSettings get() = RepeatSettings(mode, frequency, template.day, remaining, variableAmount, monthEnd, interval, endDay)

    val finished: Boolean get() = remaining == 0 || endDay?.let { template.day > it } == true

    internal fun resumed(day: Long): RecurringRule = copy(
        template = template.copy(day = frequency.resume(template.day, anchorDay, day, monthEnd, interval)),
        paused = false,
        resumeDay = null,
    )

    internal fun advance(): RecurringRule = copy(
        template = template.copy(day = frequency.next(template.day, anchorDay, monthEnd, interval)),
        remaining = remaining?.minus(1),
    )
}

@Entity(
    tableName = "recurring_pending",
    primaryKeys = ["ruleId", "template_day"],
    foreignKeys = [ForeignKey(entity = RecurringRule::class, parentColumns = ["id"],
        childColumns = ["ruleId"], onDelete = ForeignKey.CASCADE)]
)
data class PendingOccurrence(
    val ruleId: Long,
    @Embedded(prefix = "template_") val template: Movement,
    val reminderDay: Long? = null,
    @ColumnInfo(defaultValue = "0") val variableAmount: Boolean = false,
)

data class RecurringState(
    val rules: List<RecurringRule> = emptyList(),
    val pending: List<PendingOccurrence> = emptyList(),
)

@Dao
internal interface RecurrenceDao {
    @Query("SELECT * FROM recurring_rules WHERE deleted = 0 ORDER BY template_day, id")
    fun watchRules(): Flow<List<RecurringRule>>

    @Query("SELECT * FROM recurring_pending ORDER BY template_day, ruleId")
    fun watchPending(): Flow<List<PendingOccurrence>>

    @Query("SELECT * FROM recurring_rules ORDER BY template_day, id")
    suspend fun rules(): List<RecurringRule>

    @Query("SELECT * FROM recurring_pending ORDER BY template_day, ruleId")
    suspend fun pending(): List<PendingOccurrence>

    @Query("""
        SELECT EXISTS(SELECT 1 FROM recurring_rules WHERE template_category = :id OR template_subcategory = :id)
            OR EXISTS(SELECT 1 FROM recurring_pending WHERE template_category = :id OR template_subcategory = :id)
    """)
    suspend fun usesCategory(id: String): Boolean

    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun rule(id: Long): RecurringRule?

    @Query("SELECT * FROM recurring_pending WHERE ruleId = :id AND template_day = :day")
    suspend fun pending(id: Long, day: Long): PendingOccurrence?

    @Query("SELECT * FROM recurring_rules WHERE deleted = 0 AND (remaining IS NULL OR remaining > 0) AND (endDay IS NULL OR template_day <= endDay) AND ((paused = 0 AND template_day <= :day) OR (paused = 1 AND resumeDay <= :day)) ORDER BY template_day, id")
    suspend fun due(day: Long): List<RecurringRule>

    @Query("SELECT * FROM recurring_pending WHERE ruleId = :ruleId AND template_day > :day")
    suspend fun laterPending(ruleId: Long, day: Long): List<PendingOccurrence>

    @Query("DELETE FROM recurring_pending WHERE ruleId = :ruleId AND template_day >= :day")
    suspend fun deletePendingFrom(ruleId: Long, day: Long)

    @Insert suspend fun insert(rule: RecurringRule): Long
    @Update suspend fun update(rule: RecurringRule)
    @Insert suspend fun insert(pending: PendingOccurrence)
    @Update suspend fun update(pending: PendingOccurrence)
    @Delete suspend fun delete(pending: PendingOccurrence)

    @Query("DELETE FROM recurring_pending WHERE ruleId = :ruleId")
    suspend fun deletePending(ruleId: Long)

    @Query("DELETE FROM recurring_rules")
    suspend fun clearRules()

    @Insert suspend fun restoreRules(rules: List<RecurringRule>)
    @Insert suspend fun restorePending(pending: List<PendingOccurrence>)
}

internal class RoomRecurrences(
    private val database: FinanceDatabase,
    private val validate: suspend (Movement) -> Movement,
) {
    private val dao = database.recurrences()
    private val finance = database.finance()
    val state = combine(dao.watchRules(), dao.watchPending(), ::RecurringState)

    // Called inside the transaction that creates the rule and, for fixed amounts, its first movement.
    suspend fun create(
        movement: Movement,
        settings: RepeatSettings,
        earliest: Long = movement.day + if (settings.variableAmount) 0 else 1,
    ): SeriesOccurrence {
        val firstDay = settings.firstDay
        require(firstDay == null || firstDay >= earliest) { "La primera repetición debe ser posterior al movimiento." }
        require(settings.remaining == null || settings.remaining > 0)
        validateSettings(settings)
        val anchor = LocalDate.ofEpochDay(firstDay ?: movement.day).dayOfMonth
        val start = when {
            firstDay != null || settings.monthEnd != MonthEnd.FIXED_DAY || settings.variableAmount ->
                settings.firstOccurrence(earliest, anchor)
            else -> settings.frequency.next(movement.day, anchor, interval = settings.interval)
        }
        require(settings.endDay == null || settings.endDay >= start)
        val template = validateTemplate(movement.copy(id = 0, day = start, occurrence = null), settings.variableAmount)
        val id = dao.insert(RecurringRule(
            template = template, anchorDay = anchor, mode = settings.mode,
            frequency = settings.frequency, remaining = settings.remaining,
            variableAmount = settings.variableAmount, monthEnd = settings.monthEnd,
            interval = settings.interval, endDay = settings.endDay
        ))
        return SeriesOccurrence(id, movement.day)
    }

    private fun validateSettings(settings: RepeatSettings) {
        require(settings.interval in 1..MAX_REPEAT_INTERVAL)
        require(settings.endDay == null || settings.remaining == null)
        require(!settings.variableAmount || settings.mode == RecurrenceMode.MANUAL)
        require(settings.monthEnd == MonthEnd.FIXED_DAY || settings.frequency == RepeatFrequency.MONTHLY)
    }

    private suspend fun validateTemplate(template: Movement, variable: Boolean): Movement {
        if (!variable) return validate(template)
        val receivedForValidation = if (template.type == MovementType.TRANSFER && !template.isExternalTransfer) 1L else null
        // Validate the accounts and category without storing a monetary amount.
        return validate(template.copy(amountMinor = 1, receivedMinor = receivedForValidation))
            .copy(amountMinor = 0, receivedMinor = null)
    }

    suspend fun processDue(now: ZonedDateTime) = database.withTransaction {
        dao.due(now.toLocalDate().toEpochDay()).forEach { rule ->
            var occurrence = rule.resumeDay?.let { rule.resumed(it) } ?: rule
            val automatic = if (rule.mode == RecurrenceMode.AUTOMATIC && !rule.variableAmount) {
                try { validate(rule.template) } catch (_: IllegalArgumentException) { null }
            } else null
            while (!occurrence.finished && occurrence.template.isDueAt(now)) {
                val scheduledDay = occurrence.template.day
                if (automatic != null) {
                    finance.insert(automatic.copy(day = scheduledDay, occurrence = SeriesOccurrence(rule.id, scheduledDay)))
                } else {
                    dao.insert(PendingOccurrence(rule.id, occurrence.template, variableAmount = rule.variableAmount))
                }
                occurrence = occurrence.advance()
            }
            if (occurrence != rule) dao.update(occurrence)
        }
    }

    suspend fun update(id: Long, template: Movement, settings: RepeatSettings) = database.withTransaction {
        val rule = requireNotNull(dao.rule(id)?.takeUnless(RecurringRule::deleted)) { "Este movimiento recurrente ya no existe." }
        val day = settings.firstDay ?: rule.template.day
        require(day >= rule.template.day) { "La fecha no puede ser anterior a la próxima ocurrencia." }
        require(settings.remaining == null || settings.remaining >= 0)
        val anchor = if (day == rule.template.day) rule.anchorDay else LocalDate.ofEpochDay(day).dayOfMonth
        validateSettings(settings)
        val scheduled = settings.firstOccurrence(day, anchor)
        require(settings.endDay == null || settings.endDay >= scheduled)
        val updated = validateTemplate(template.copy(id = 0, day = scheduled, occurrence = null), settings.variableAmount)
        dao.update(rule.copy(template = updated, anchorDay = anchor, mode = settings.mode,
            frequency = settings.frequency, remaining = settings.remaining,
            variableAmount = settings.variableAmount, monthEnd = settings.monthEnd,
            interval = settings.interval, endDay = settings.endDay))
    }

    suspend fun pause(id: Long, paused: Boolean, today: Long, resumeDay: Long?) = database.withTransaction {
        val rule = requireNotNull(dao.rule(id)?.takeUnless(RecurringRule::deleted)) { "Este movimiento recurrente ya no existe." }
        require(resumeDay == null || paused && resumeDay > today)
        if (!rule.finished && (rule.paused != paused || rule.resumeDay != resumeDay)) {
            dao.update(if (paused) rule.copy(paused = true, resumeDay = resumeDay) else rule.resumed(today))
        }
    }

    suspend fun skipNext(id: Long, scheduledDay: Long) = database.withTransaction {
        val rule = requireNotNull(dao.rule(id)?.takeUnless(RecurringRule::deleted)) { "Este movimiento recurrente ya no existe." }
        require(!rule.paused && !rule.finished && rule.template.day == scheduledDay) {
            "La próxima fecha cambió. Revisa el calendario."
        }
        dao.update(rule.advance())
    }

    // The repository owns the transaction that includes the selected movement.
    suspend fun editFrom(occurrence: SeriesOccurrence, edits: MovementEdits) {
        val rule = requireNotNull(dao.rule(occurrence.ruleId))
        val updatedTemplate = edits.applyTo(rule.template)
        if (!rule.finished && updatedTemplate != rule.template) {
            dao.update(rule.copy(template = validateTemplate(updatedTemplate, rule.variableAmount)))
        }
        dao.laterPending(occurrence.ruleId, occurrence.scheduledDay).forEach { pending ->
            val updated = edits.applyTo(pending.template)
            if (updated != pending.template) dao.update(pending.copy(template = validateTemplate(updated, pending.variableAmount)))
        }
        finance.laterMovements(occurrence.ruleId, occurrence.scheduledDay).forEach { movement ->
            val updated = edits.applyTo(movement)
            if (updated != movement) finance.save(validate(updated))
        }
    }

    suspend fun stopFrom(occurrence: SeriesOccurrence) {
        val rule = requireNotNull(dao.rule(occurrence.ruleId))
        dao.update(rule.copy(remaining = 0, resumeDay = null))
        dao.deletePendingFrom(occurrence.ruleId, occurrence.scheduledDay)
        finance.deleteSeriesFrom(occurrence.ruleId, occurrence.scheduledDay)
    }

    suspend fun deleteRule(id: Long) = database.withTransaction {
        val rule = dao.rule(id) ?: return@withTransaction
        if (!rule.deleted) {
            // Keep the series identity for movements already recorded and for their backups.
            dao.update(rule.copy(remaining = 0, deleted = true, resumeDay = null))
            dao.deletePending(id)
        }
    }

    suspend fun remindLater(id: Long, day: Long, today: Long) = database.withTransaction {
        val pending = dao.pending(id, day) ?: return@withTransaction
        dao.update(pending.copy(reminderDay = today + 3))
    }

    suspend fun confirm(id: Long, day: Long, movement: Movement?) = database.withTransaction {
        val pending = requireNotNull(dao.pending(id, day)) { "Esta ocurrencia ya se procesó." }
        if (movement != null) {
            finance.insert(validate(movement.copy(id = 0, occurrence = SeriesOccurrence(id, day))))
        }
        dao.delete(pending)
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

internal val migration13To14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN interval INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN endDay INTEGER")
    }
}
