package com.saldoclaro.data.backup

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.BackupCodec
import com.saldoclaro.domain.rules.validateBackup
import java.time.LocalDate

class JsonBackupCodec : BackupCodec {
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create()

    override fun encode(data: FinanceSnapshot): String = gson.toJson(record(
        "format" to FORMAT,
        "version" to when {
            data.accounts.any(Account::isLoan) -> VERSION
            data.movements.any { it.installments != null } ||
                data.movementTemplates.any { it.movement.installments != null } ||
                data.recurrence.rules.any { it.template.installments != null } ||
                data.recurrence.pending.any { it.template.installments != null } -> 13
            data.accounts.any { it.statementDay != null } -> 12
            data.accounts.any { it.goalMinor > 0L } -> 11
            data.movementTemplates.isNotEmpty() -> 10
            data.movements.any(Movement::isExternalTransfer) ||
                data.recurrence.rules.any { it.template.isExternalTransfer } ||
                data.recurrence.pending.any { it.template.isExternalTransfer } -> 9
            data.recurrence.rules.any { it.variableAmount && it.template.type != MovementType.EXPENSE } ||
                data.recurrence.pending.any { it.variableAmount && it.template.type != MovementType.EXPENSE } -> 8
            data.recurrence.rules.any { it.interval != 1 || it.endDay != null || it.frequency == RepeatFrequency.BUSINESS_DAYS } -> 7
            data.budgets.any { it.directCategoryIds.isNotEmpty() } -> 6
            else -> 5
        },
        "accounts" to rows(data.accounts) {
            record("id" to it.id, "name" to it.name, "type" to it.type.name, "currency" to it.currency.name,
                "openingMinor" to it.openingMinor, "archived" to it.archived,
                "creditLimitMinor" to it.creditLimitMinor, "details" to it.details,
                "icon" to it.icon?.backupFallback?.name, "catalogIcon" to it.icon?.catalogName, "iconColor" to (it.iconColor as? IconColor)?.name,
                "iconColorHex" to (it.iconColor as? HexIconColor)?.hex,
                "goalMinor" to it.goalMinor.takeIf { goal -> goal > 0L },
                "goalDate" to it.goalDay?.let { day -> LocalDate.ofEpochDay(day).toString() },
                "statementDay" to it.statementDay, "paymentDay" to it.paymentDay)
        },
        "reconciliations" to rows(data.reconciliations) {
            record("id" to it.id, "accountId" to it.accountId, "date" to LocalDate.ofEpochDay(it.day).toString(),
                "recordedMinor" to it.recordedMinor, "statementMinor" to it.statementMinor)
        },
        "categories" to rows(data.categories) {
            record("id" to it.id, "name" to it.name, "type" to it.type.name, "icon" to it.icon.backupFallback.name,
                "catalogIcon" to it.icon.catalogName,
                "parentId" to it.parentId, "archived" to it.archived, "iconColor" to (it.iconColor as? IconColor)?.name,
                "iconColorHex" to (it.iconColor as? HexIconColor)?.hex)
        },
        "movements" to rows(data.movements, ::encodeMovement),
        "movementTemplates" to data.movementTemplates.takeIf { it.isNotEmpty() }?.let { templates ->
            rows(templates) { record("id" to it.id, "name" to it.name, "details" to encodeMovement(it.movement)) }
        },
        "recurringRules" to rows(data.recurrence.rules) {
            record("id" to it.id, "anchorDay" to it.anchorDay, "mode" to it.mode.name,
                "paused" to it.paused, "deleted" to it.deleted.takeIf { deleted -> deleted }, "frequency" to it.frequency.name, "remaining" to it.remaining,
                "variableAmount" to it.variableAmount, "monthEnd" to it.monthEnd.name,
                "interval" to it.interval.takeUnless { interval -> interval == 1 },
                "endDate" to it.endDay?.let { day -> LocalDate.ofEpochDay(day).toString() },
                "resumeDate" to it.resumeDay?.let { day -> LocalDate.ofEpochDay(day).toString() }, "template" to encodeMovement(it.template))
        },
        "pendingOccurrences" to rows(data.recurrence.pending) {
            record("ruleId" to it.ruleId, "reminderDay" to it.reminderDay, "variableAmount" to it.variableAmount, "template" to encodeMovement(it.template))
        },
        "budgets" to rows(data.budgets) {
            record("id" to it.id, "name" to it.name, "currency" to it.currency.name, "limitMinor" to it.limitMinor,
                "accountIds" to rows(it.accountIds.sorted()) { id -> gson.toJsonTree(id) },
                "categoryIds" to rows(it.categoryIds.sorted()) { id -> gson.toJsonTree(id) },
                "directCategoryIds" to it.directCategoryIds.takeIf(Set<String>::isNotEmpty)
                    ?.let { ids -> rows(ids.sorted()) { id -> gson.toJsonTree(id) } },
                "startDate" to it.startDay?.let { day -> LocalDate.ofEpochDay(day).toString() },
                "interval" to it.interval, "unit" to it.unit.name)
        }
    ))

    override fun decode(content: String): FinanceSnapshot {
        val root = try {
            gson.fromJson(content, JsonObject::class.java)
        } catch (_: JsonParseException) {
            null
        }
        requireRule(root != null && root.required("format").text() == FORMAT, FinanceRule.BACKUP_FORMAT)
        requireRule(root.required("version").integer() in 1..VERSION.toLong(), FinanceRule.BACKUP_VERSION)

        return FinanceSnapshot(
            accounts = root.records("accounts") {
                Account(required("id").integer(), required("name").text(), required("type").enumValue(),
                    required("currency").enumValue(), required("openingMinor").integer(), required("archived").flag(),
                    optional("creditLimitMinor")?.integer() ?: 0, optional("details")?.text().orEmpty(),
                    iconFromCatalog() ?: optional("icon")?.enumValue<CategoryIcon>(), iconBackground(),
                    optional("goalMinor")?.integer() ?: 0, optional("goalDate")?.date(),
                    optional("statementDay")?.number(), optional("paymentDay")?.number())
            },
            reconciliations = root.optionalRecords("reconciliations") {
                AccountReconciliation(required("id").integer(), required("accountId").integer(), required("date").date(),
                    required("recordedMinor").integer(), required("statementMinor").integer())
            },
            categories = root.records("categories") {
                Category(required("id").text(), required("name").text(), required("type").enumValue(),
                    iconFromCatalog() ?: required("icon").enumValue<CategoryIcon>(), optional("parentId")?.text(), required("archived").flag(),
                    iconBackground())
            },
            movements = root.records("movements") { decodeMovement() },
            movementTemplates = root.optionalRecords("movementTemplates") {
                MovementTemplate(required("id").integer(), required("name").text(), required("details").record().decodeMovement())
            },
            recurrence = RecurringState(
                rules = root.optionalRecords("recurringRules") {
                    RecurringRule(required("id").integer(), required("template").record().decodeMovement(),
                        required("anchorDay").number(), required("mode").enumValue(), required("paused").flag(),
                        optional("frequency")?.enumValue<RepeatFrequency>() ?: RepeatFrequency.MONTHLY,
                        optional("remaining")?.number(), optional("deleted")?.flag() ?: false,
                        optional("variableAmount")?.flag() ?: false,
                        optional("monthEnd")?.enumValue<MonthEnd>() ?: MonthEnd.FIXED_DAY,
                        optional("resumeDate")?.date(), optional("interval")?.number() ?: 1, optional("endDate")?.date())
                },
                pending = root.optionalRecords("pendingOccurrences") {
                    PendingOccurrence(required("ruleId").integer(), required("template").record().decodeMovement(),
                        optional("reminderDay")?.integer()?.also(LocalDate::ofEpochDay), optional("variableAmount")?.flag() ?: false)
                }
            ),
            budgets = root.records("budgets") {
                Budget(id = required("id").integer(), name = required("name").text(),
                    currency = required("currency").enumValue(), limitMinor = required("limitMinor").integer(),
                    accountIds = required("accountIds").strings(), categoryIds = required("categoryIds").strings(),
                    startDay = optional("startDate")?.date(), interval = required("interval").number(),
                    unit = required("unit").enumValue(),
                    directCategoryIds = optional("directCategoryIds")?.strings().orEmpty())
            }
        ).also(FinanceSnapshot::validateBackup)
    }

    private fun encodeMovement(item: Movement): JsonObject =
        record("id" to item.id, "type" to item.type.name, "accountId" to item.accountId,
            "amountMinor" to item.amountMinor, "destinationId" to item.destinationId, "receivedMinor" to item.receivedMinor,
            "externalRecipient" to item.externalRecipient, "category" to item.category, "subcategory" to item.subcategory, "minuteOfDay" to item.minuteOfDay,
            "note" to item.note, "date" to LocalDate.ofEpochDay(item.day).toString(), "installments" to item.installments,
            "seriesRuleId" to item.occurrence?.ruleId,
            "seriesDate" to item.occurrence?.let { LocalDate.ofEpochDay(it.scheduledDay).toString() })

    private fun JsonObject.decodeMovement() = Movement(
        id = required("id").integer(), type = required("type").enumValue(),
        accountId = required("accountId").integer(), amountMinor = required("amountMinor").integer(),
        destinationId = optional("destinationId")?.integer(), receivedMinor = optional("receivedMinor")?.integer(),
        category = optional("category")?.text(), subcategory = optional("subcategory")?.text(),
        minuteOfDay = optional("minuteOfDay")?.number(), note = required("note").text(),
        day = required("date").date(), occurrence = decodeOccurrence(),
        externalRecipient = optional("externalRecipient")?.text(),
        installments = optional("installments")?.number()
    )

    private fun JsonObject.decodeOccurrence(): SeriesOccurrence? {
        val rule = optional("seriesRuleId")?.integer()
        val date = optional("seriesDate")?.date()
        require((rule == null) == (date == null)) { "El respaldo tiene una ocurrencia vinculada incompleta." }
        return if (rule == null) null else SeriesOccurrence(rule, requireNotNull(date))
    }

    private fun JsonElement.record(): JsonObject {
        require(isJsonObject) { "Hay un registro inválido en el respaldo." }
        return asJsonObject
    }

    private fun <T> JsonObject.optionalRecords(name: String, decode: JsonObject.() -> T): List<T> =
        if (has(name)) records(name, decode) else emptyList()

    private fun record(vararg fields: Pair<String, Any?>): JsonObject = JsonObject().apply {
        fields.forEach { (name, value) -> if (value != null) add(name, gson.toJsonTree(value)) }
    }

    private fun <T> rows(items: Iterable<T>, encode: (T) -> JsonElement): JsonArray =
        JsonArray().apply { items.forEach { add(encode(it)) } }

    private fun <T> JsonObject.records(name: String, decode: JsonObject.() -> T): List<T> =
        required(name).array().map { it.record().decode() }

    private fun JsonObject.optional(name: String): JsonElement? = get(name)?.takeUnless(JsonElement::isJsonNull)

    private fun JsonObject.iconFromCatalog(): IconGlyph? =
        optional("catalogIcon")?.text()?.let(IconGlyph::parse)
    private fun JsonObject.iconBackground(): IconBackground? =
        optional("iconColorHex")?.text()?.let(HexIconColor::parse) ?: optional("iconColor")?.enumValue<IconColor>()

    private fun JsonObject.required(name: String): JsonElement =
        requireNotNull(optional(name)) { "Falta el campo $name en el respaldo." }

    private fun JsonElement.array(): JsonArray {
        require(isJsonArray) { "El respaldo contiene una lista inválida." }
        return asJsonArray
    }

    private fun JsonElement.strings(): Set<String> = array().mapTo(mutableSetOf()) { it.text() }

    private fun JsonElement.text(): String {
        require(isJsonPrimitive && asJsonPrimitive.isString) { "El respaldo contiene un texto inválido." }
        return asString
    }

    private fun JsonElement.integer(): Long {
        require(isJsonPrimitive && asJsonPrimitive.isNumber) { "El respaldo contiene un número inválido." }
        return requireNotNull(asString.toLongOrNull()) { "Se esperaba un número entero en el respaldo." }
    }

    private fun JsonElement.number(): Int {
        val value = integer()
        require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "El respaldo contiene un número fuera del rango." }
        return value.toInt()
    }

    private fun JsonElement.flag(): Boolean {
        require(isJsonPrimitive && asJsonPrimitive.isBoolean) { "El respaldo contiene un valor lógico inválido." }
        return asBoolean
    }

    private fun JsonElement.date(): Long {
        val date = runCatching { LocalDate.parse(text()) }.getOrNull()
        require(date != null && date.year in 1..9999) { "El respaldo contiene una fecha inválida." }
        return date.toEpochDay()
    }

    private inline fun <reified E : Enum<E>> JsonElement.enumValue(): E =
        requireNotNull(enumValues<E>().find { it.name == text() }) { "El respaldo contiene un tipo desconocido." }

    private companion object {
        const val FORMAT = "saldo-claro"
        const val VERSION = 14
    }
}

private val IconGlyph.catalogName: String?
    get() = name.takeUnless { backupFallback == this }

private val IconGlyph.backupFallback: CategoryIcon
    get() = when (this) {
        CategoryIcon.WALLET -> CategoryIcon.CASH
        CategoryIcon.INSURANCE, CategoryIcon.EMERGENCY, CategoryIcon.EDUCATION, CategoryIcon.WORK -> CategoryIcon.GENERAL
        CategoryIcon.INVESTMENT -> CategoryIcon.SAVINGS
        CategoryIcon.RESTAURANT, CategoryIcon.COFFEE -> CategoryIcon.FOOD
        CategoryIcon.GROCERIES, CategoryIcon.GIFTS -> CategoryIcon.SHOPPING
        CategoryIcon.UTILITIES, CategoryIcon.PHONE, CategoryIcon.MAINTENANCE, CategoryIcon.FAMILY -> CategoryIcon.HOME
        CategoryIcon.PHARMACY -> CategoryIcon.HEALTH
        CategoryIcon.SUBSCRIPTION -> CategoryIcon.LEISURE
        CategoryIcon.CAR, CategoryIcon.PUBLIC_TRANSIT, CategoryIcon.FUEL, CategoryIcon.TRAVEL -> CategoryIcon.TRANSPORT
        is CategoryIcon -> this
        is EmojiIcon -> CategoryIcon.GENERAL
    }
