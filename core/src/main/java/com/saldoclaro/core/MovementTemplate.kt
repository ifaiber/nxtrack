package com.saldoclaro.core

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

const val MAX_TEMPLATE_NAME_LENGTH = 60

@Entity(tableName = "movement_templates")
data class MovementTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @Embedded(prefix = "details_") val movement: Movement,
) {
    val amountUndefined: Boolean get() = movement.amountMinor == 0L
}

fun FinanceSnapshot.searchTemplates(query: String): List<MovementTemplate> {
    val terms = movementSearchKey(query).split(' ').filter(String::isNotBlank)
    return movementTemplates.filter { template ->
        val movement = template.movement
        val searchable = listOfNotNull(
            template.name, movement.note, movement.externalRecipient, movement.type.label,
            accountById[movement.accountId]?.name, accountById[movement.destinationId]?.name,
            categoryById[movement.category]?.name,
        ) + categoryPath(movement.subcategory).map(Category::name)
        val key = movementSearchKey(searchable.joinToString(" "))
        terms.all { it in key }
    }
}

fun FinanceSnapshot.canUseTemplate(template: MovementTemplate): Boolean {
    val movement = template.movement
    if (accountById[movement.accountId]?.archived != false) return false
    if (movement.type == MovementType.TRANSFER) {
        return movement.isExternalTransfer || accountById[movement.destinationId]?.archived == false
    }
    if (categoryById[movement.category]?.archived != false) return false
    val subcategory = movement.subcategory ?: return true
    val path = categoryPath(subcategory)
    return path.lastOrNull()?.id == subcategory && path.none(Category::archived)
}

internal suspend fun Movement.validatedTemplateAmount(
    variable: Boolean, validate: suspend (Movement) -> Movement,
): Movement {
    if (!variable) return validate(this)
    val sampleReceived = 1L.takeIf { type == MovementType.TRANSFER && !isExternalTransfer }
    return validate(copy(amountMinor = 1, receivedMinor = sampleReceived))
        .copy(amountMinor = 0, receivedMinor = null)
}

@Dao
internal interface MovementTemplateDao {
    @Query("SELECT * FROM movement_templates ORDER BY name COLLATE NOCASE, id")
    fun watch(): Flow<List<MovementTemplate>>

    @Query("SELECT * FROM movement_templates ORDER BY name COLLATE NOCASE, id")
    suspend fun all(): List<MovementTemplate>

    @Query("SELECT EXISTS(SELECT 1 FROM movement_templates WHERE id = :id)")
    suspend fun exists(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM movement_templates WHERE details_category = :id OR details_subcategory = :id)")
    suspend fun usesCategory(id: String): Boolean

    @Upsert suspend fun save(template: MovementTemplate)
    @Insert suspend fun restore(templates: List<MovementTemplate>)

    @Query("DELETE FROM movement_templates WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM movement_templates")
    suspend fun clear()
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
