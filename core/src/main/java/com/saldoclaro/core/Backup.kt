package com.saldoclaro.core

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import java.time.LocalDate

object BackupCodec {
    private const val FORMAT = "saldo-claro"
    private const val VERSION = 10
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create()

    fun encode(data: FinanceSnapshot): String = gson.toJson(record(
        "format" to FORMAT,
        "version" to when {
            data.movementTemplates.isNotEmpty() -> VERSION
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
                "iconColorHex" to (it.iconColor as? HexIconColor)?.hex)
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

    fun decode(content: String): FinanceSnapshot {
        val root = try {
            gson.fromJson(content, JsonObject::class.java)
        } catch (_: JsonParseException) {
            null
        }
        require(root != null && root.required("format").text() == FORMAT) { "Selecciona un respaldo JSON de Saldo Claro." }
        require(root.required("version").integer() in 1..VERSION.toLong()) { "La versión de este respaldo no es compatible." }

        return FinanceSnapshot(
            accounts = root.records("accounts") {
                Account(required("id").integer(), required("name").text(), required("type").enumValue(),
                    required("currency").enumValue(), required("openingMinor").integer(), required("archived").flag(),
                    optional("creditLimitMinor")?.integer() ?: 0, optional("details")?.text().orEmpty(),
                    iconFromCatalog() ?: optional("icon")?.enumValue<CategoryIcon>(), iconBackground())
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
            "note" to item.note, "date" to LocalDate.ofEpochDay(item.day).toString(),
            "seriesRuleId" to item.occurrence?.ruleId,
            "seriesDate" to item.occurrence?.let { LocalDate.ofEpochDay(it.scheduledDay).toString() })

    private fun JsonObject.decodeMovement() = Movement(
        id = required("id").integer(), type = required("type").enumValue(),
        accountId = required("accountId").integer(), amountMinor = required("amountMinor").integer(),
        destinationId = optional("destinationId")?.integer(), receivedMinor = optional("receivedMinor")?.integer(),
        category = optional("category")?.text(), subcategory = optional("subcategory")?.text(),
        minuteOfDay = optional("minuteOfDay")?.number(), note = required("note").text(),
        day = required("date").date(), occurrence = decodeOccurrence(),
        externalRecipient = optional("externalRecipient")?.text()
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
}

internal fun FinanceSnapshot.validateBackup() {
    fun validateIds(ids: List<Long>) {
        require(ids.all { it in 1 until Long.MAX_VALUE } && ids.toSet().size == ids.size) {
            "El respaldo contiene identificadores inválidos o duplicados."
        }
    }
    validateIds(accounts.map(Account::id))
    validateIds(movements.map(Movement::id))
    validateIds(budgets.map(Budget::id))
    require(categoryById.size == categories.size && categories.all {
        it.id.isNotBlank() && ',' !in it.id && it.name.isNotBlank() && it.type != MovementType.TRANSFER
    }) { "El respaldo contiene categorías inválidas o duplicadas." }
    val roots = mutableMapOf<String, String>()
    categories.forEach { category ->
        val path = mutableSetOf<String>()
        var current = category
        while (current.id !in roots && current.parentId != null) {
            require(path.add(current.id)) { "El respaldo contiene un ciclo entre categorías." }
            current = requireNotNull(current.parentId?.let(categoryById::get)?.takeIf { it.type == category.type }) {
                "Hay una categoría superior inválida en el respaldo."
            }
        }
        val root = roots[current.id] ?: current.id
        path.forEach { roots[it] = root }
        roots[category.id] = root
    }

    require(accounts.all { it.name.isNotBlank() && it.openingMinor in -MAX_MINOR..MAX_MINOR &&
            it.creditLimitMinor in 0..MAX_MINOR && it.details.length <= 500 &&
            (it.type == AccountType.CREDIT || it.creditLimitMinor == 0L) }) {
        "El respaldo contiene cuentas inválidas."
    }
    validateIds(reconciliations.map(AccountReconciliation::id))
    require(reconciliations.all {
        it.accountId in accountById && it.day in firstReconciliationDay..LocalDate.of(9999, 12, 31).toEpochDay() &&
            reconciliationDifference(it.recordedMinor, it.statementMinor) != null
    }) { "El respaldo contiene conciliaciones inválidas." }
    val recurringRules = recurrence.rules.associateBy(RecurringRule::id)
    validateIds(recurrence.rules.map(RecurringRule::id))
    require(recurrence.rules.all { it.anchorDay in 1..31 && it.template.id == 0L && it.template.occurrence == null && (it.remaining == null || it.remaining >= 0) &&
        (!it.deleted || it.remaining == 0) && it.interval in 1..MAX_REPEAT_INTERVAL &&
        (it.endDay == null || it.remaining == null || it.remaining == 0) &&
        (it.frequency != RepeatFrequency.BUSINESS_DAYS || LocalDate.ofEpochDay(it.template.day).dayOfWeek.value <= 5) && (it.resumeDay == null || it.paused && !it.deleted && it.remaining != 0) &&
        (!it.variableAmount || it.mode == RecurrenceMode.MANUAL) &&
        (it.monthEnd == MonthEnd.FIXED_DAY || it.frequency == RepeatFrequency.MONTHLY &&
            it.settings.firstOccurrence(it.template.day, it.anchorDay) == it.template.day) }) {
        "El respaldo tiene reglas de repetición inválidas."
    }
    val occurrences = mutableSetOf<Pair<Long, Long>>()
    require(recurrence.pending.all {
        val rule = recurringRules[it.ruleId]
        rule != null && !rule.deleted && it.template.id == 0L && it.template.occurrence == null && it.template.day < rule.template.day && (it.reminderDay == null || it.reminderDay >= it.template.day) &&
            occurrences.add(it.ruleId to it.template.day)
    }) { "El respaldo tiene ocurrencias pendientes inválidas o duplicadas." }

    require(movements.all { movement ->
        val occurrence = movement.occurrence
        occurrence == null || recurringRules[occurrence.ruleId]?.let { rule ->
            occurrence.scheduledDay < rule.template.day &&
                occurrences.add(occurrence.ruleId to occurrence.scheduledDay)
        } == true
    }) { "El respaldo tiene ocurrencias vinculadas inválidas o duplicadas." }

    validateIds(movementTemplates.map(MovementTemplate::id))
    require(movementTemplates.all {
        it.name.isNotBlank() && it.name.length <= MAX_TEMPLATE_NAME_LENGTH &&
            it.movement.id == 0L && it.movement.day == 0L && it.movement.minuteOfDay == null && it.movement.occurrence == null
    }) { "El respaldo contiene plantillas inválidas." }
    val templates = movementTemplates.asSequence().map { it.movement to it.amountUndefined } +
        recurrence.rules.asSequence().map { it.template to it.variableAmount } +
        recurrence.pending.asSequence().map { it.template to it.variableAmount }
    (movements.asSequence().map { it to false } + templates).forEach { (movement, variable) ->
        val source = requireNotNull(accountById[movement.accountId]) { "Hay un movimiento sin cuenta en el respaldo." }
        val validAmount = if (variable) movement.amountMinor == 0L
            else movement.amountMinor in 1..MAX_MINOR
        require(validAmount && (movement.minuteOfDay == null || movement.minuteOfDay in 0..1439)) {
            "Hay un movimiento con importe u hora inválidos."
        }
        if (movement.type == MovementType.TRANSFER) {
            val destination = accountById[movement.destinationId]
            require(movement.hasValidTransferDestination(source, destination, variable) &&
                movement.category == null && movement.subcategory == null) { "Hay una transferencia inválida en el respaldo." }
        } else {
            val category = categoryById[movement.category]
            require(category != null && category.type == movement.type && category.parentId == null &&
                movement.destinationId == null && movement.receivedMinor == null && movement.externalRecipient == null &&
                (movement.subcategory == null || movement.subcategory != category.id && roots[movement.subcategory] == category.id)) {
                "Hay un movimiento con una categoría o cuenta de destino inválida."
            }
        }
    }

    budgets.forEach { budget ->
        require(budget.name.isNotBlank() && budget.limitMinor in 1..MAX_MINOR &&
            budget.interval in 1..24 && (budget.startDay != null || budget.unit == BudgetUnit.MONTH && budget.interval == 1) &&
            budget.accountIds.all { id -> accountById[id.toLongOrNull()]?.currency == budget.currency && id.toLongOrNull()?.toString() == id } &&
            budget.selectedCategoryIds.all { categoryById[it]?.type == MovementType.EXPENSE }) { "Hay un presupuesto inválido en el respaldo." }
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
