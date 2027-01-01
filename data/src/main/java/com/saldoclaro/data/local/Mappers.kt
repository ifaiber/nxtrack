package com.saldoclaro.data.local

import com.saldoclaro.domain.model.*

internal fun CategoryEntity.toDomain() = Category(
    id = id,
    name = name,
    type = type,
    icon = icon,
    parentId = parentId,
    archived = archived,
    iconColor = iconColor,
)

internal fun Category.toEntity() = CategoryEntity(
    id = id,
    name = name,
    type = type,
    icon = icon,
    parentId = parentId,
    archived = archived,
    iconColor = iconColor,
)

internal fun AccountEntity.toDomain() = Account(
    id = id,
    name = name,
    type = type,
    currency = currency,
    openingMinor = openingMinor,
    archived = archived,
    creditLimitMinor = creditLimitMinor,
    details = details,
    icon = icon,
    iconColor = iconColor,
    goalMinor = goalMinor,
    goalDay = goalDay,
    statementDay = statementDay,
    paymentDay = paymentDay,
)

internal fun Account.toEntity() = AccountEntity(
    id = id,
    name = name,
    type = type,
    currency = currency,
    openingMinor = openingMinor,
    archived = archived,
    creditLimitMinor = creditLimitMinor,
    details = details,
    icon = icon,
    iconColor = iconColor,
    goalMinor = goalMinor,
    goalDay = goalDay,
    statementDay = statementDay,
    paymentDay = paymentDay,
)

internal fun SeriesOccurrenceEntity.toDomain() = SeriesOccurrence(
    ruleId = ruleId,
    scheduledDay = scheduledDay,
)

internal fun SeriesOccurrence.toEntity() = SeriesOccurrenceEntity(
    ruleId = ruleId,
    scheduledDay = scheduledDay,
)

internal fun MovementEntity.toDomain() = Movement(
    id = id,
    type = type,
    accountId = accountId,
    amountMinor = amountMinor,
    destinationId = destinationId,
    receivedMinor = receivedMinor,
    category = category,
    subcategory = subcategory,
    minuteOfDay = minuteOfDay,
    note = note,
    day = day,
    occurrence = occurrence?.toDomain(),
    externalRecipient = externalRecipient,
    installments = installments,
)

internal fun Movement.toEntity() = MovementEntity(
    id = id,
    type = type,
    accountId = accountId,
    amountMinor = amountMinor,
    destinationId = destinationId,
    receivedMinor = receivedMinor,
    category = category,
    subcategory = subcategory,
    minuteOfDay = minuteOfDay,
    note = note,
    day = day,
    occurrence = occurrence?.toEntity(),
    externalRecipient = externalRecipient,
    installments = installments,
)

internal fun BudgetEntity.toDomain() = Budget(
    id = id,
    name = name,
    currency = currency,
    limitMinor = limitMinor,
    accountIds = accountIds,
    categoryIds = categoryIds,
    startDay = startDay,
    interval = interval,
    unit = unit,
    directCategoryIds = directCategoryIds,
)

internal fun Budget.toEntity() = BudgetEntity(
    id = id,
    name = name,
    currency = currency,
    limitMinor = limitMinor,
    accountIds = accountIds,
    categoryIds = categoryIds,
    startDay = startDay,
    interval = interval,
    unit = unit,
    directCategoryIds = directCategoryIds,
)

internal fun RecurringRuleEntity.toDomain() = RecurringRule(
    id = id,
    template = template.toDomain(),
    anchorDay = anchorDay,
    mode = mode,
    paused = paused,
    frequency = frequency,
    remaining = remaining,
    deleted = deleted,
    variableAmount = variableAmount,
    monthEnd = monthEnd,
    resumeDay = resumeDay,
    interval = interval,
    endDay = endDay,
)

internal fun RecurringRule.toEntity() = RecurringRuleEntity(
    id = id,
    template = template.toEntity(),
    anchorDay = anchorDay,
    mode = mode,
    paused = paused,
    frequency = frequency,
    remaining = remaining,
    deleted = deleted,
    variableAmount = variableAmount,
    monthEnd = monthEnd,
    resumeDay = resumeDay,
    interval = interval,
    endDay = endDay,
)

internal fun PendingOccurrenceEntity.toDomain() = PendingOccurrence(
    ruleId = ruleId,
    template = template.toDomain(),
    reminderDay = reminderDay,
    variableAmount = variableAmount,
)

internal fun PendingOccurrence.toEntity() = PendingOccurrenceEntity(
    ruleId = ruleId,
    template = template.toEntity(),
    reminderDay = reminderDay,
    variableAmount = variableAmount,
)

internal fun AccountReconciliationEntity.toDomain() = AccountReconciliation(
    id = id,
    accountId = accountId,
    day = day,
    recordedMinor = recordedMinor,
    statementMinor = statementMinor,
)

internal fun AccountReconciliation.toEntity() = AccountReconciliationEntity(
    id = id,
    accountId = accountId,
    day = day,
    recordedMinor = recordedMinor,
    statementMinor = statementMinor,
)

internal fun MovementTemplateEntity.toDomain() = MovementTemplate(
    id = id,
    name = name,
    movement = movement.toDomain(),
)

internal fun MovementTemplate.toEntity() = MovementTemplateEntity(
    id = id,
    name = name,
    movement = movement.toEntity(),
)
