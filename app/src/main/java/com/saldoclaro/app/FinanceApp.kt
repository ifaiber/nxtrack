package com.saldoclaro.app

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.saldoclaro.accounts.AccountsScreen
import com.saldoclaro.accounts.AccountEditor
import com.saldoclaro.accounts.AccountOverview
import com.saldoclaro.assistant.AssistantImageScreen
import com.saldoclaro.assistant.rememberAssistantImageSelection
import com.saldoclaro.assistant.AssistantScreen
import com.saldoclaro.assistant.AssistantSettingsScreen
import com.saldoclaro.domain.assistant.AssistantResult
import com.saldoclaro.budgets.BudgetsScreen
import com.saldoclaro.backup.BackupMenu
import com.saldoclaro.backup.BackupScreen
import com.saldoclaro.backup.rememberBackupExport
import com.saldoclaro.domain.model.Category
import com.saldoclaro.categories.CategoriesScreen
import com.saldoclaro.reports.ReportsScreen
import com.saldoclaro.reports.ReportSectionsScreen
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.RecurringState
import com.saldoclaro.domain.model.PendingOccurrence
import com.saldoclaro.domain.model.SeriesOccurrence
import com.saldoclaro.domain.model.Movement
import com.saldoclaro.domain.model.MovementView
import com.saldoclaro.domain.model.SeriesScope
import com.saldoclaro.domain.model.today
import com.saldoclaro.domain.model.RecurrenceMode
import com.saldoclaro.domain.model.RepeatSettings
import com.saldoclaro.domain.rules.liquidityProjection
import com.saldoclaro.domain.rules.loanTransfer
import java.time.LocalDate
import java.time.LocalTime
import com.saldoclaro.recurring.PendingTransactions
import com.saldoclaro.recurring.RecurringScreen
import com.saldoclaro.home.HomeScreen
import com.saldoclaro.home.HomeSectionsScreen
import com.saldoclaro.movements.MovementEditor
import com.saldoclaro.movements.MovementTemplateActions
import com.saldoclaro.movements.MovementsScreen
import com.saldoclaro.domain.model.AppPreferences
import com.saldoclaro.settings.SettingsScreen
import com.saldoclaro.settings.SettingsSection
import com.saldoclaro.settings.SettingsSectionScreen
import com.saldoclaro.ui.DeleteDialog
import com.saldoclaro.ui.errorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.saldoclaro.app.navigation.Destination
import com.saldoclaro.app.navigation.mainTabs

@Composable
internal fun FinanceApp(
    container: AppContainer, data: FinanceSnapshot, preferences: AppPreferences, version: String,
    reminder: SeriesOccurrence?, onReminderOpened: () -> Unit,
    onAddQuickExpenseTile: ((String) -> Unit)?,
    onEnableAppLock: () -> Unit,
    onPreferences: (AppPreferences) -> Unit
) {
    val text = uiStrings()
    val context = LocalContext.current
    val finance = container.finance
    val assistant = rememberAssistantSession(container)
    val scope = rememberCoroutineScope()
    var assistantDraft by remember { mutableStateOf<AssistantResult.Draft?>(null) }
    var assistantCreatedCategory by remember { mutableStateOf<Category?>(null) }
    val notifications = rememberNotificationAccess(preferences.notifications)
    var reviewing by rememberSaveable { mutableStateOf<Long?>(null) }
    var reviewDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val loadedRecurrence by finance.recurrence.collectAsStateWithLifecycle(initialValue = null)
    val recurrence = loadedRecurrence ?: RecurringState()
    var screenLock by remember { mutableStateOf(context.hasScreenLock()) }
    var calendarDay by remember { mutableStateOf(LocalDate.now()) }
    val liquidity = remember(data, loadedRecurrence, preferences.monthCycle, calendarDay) {
        loadedRecurrence?.let { data.liquidityProjection(it, preferences.monthCycle, calendarDay) }
    }
    var suggestedMovementId by rememberSaveable { mutableStateOf<Long?>(null) }
    var suggestionFirstDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = Destination.entries.find { it.route == entry?.destination?.route } ?: Destination.HOME
    val secondary = current !in mainTabs
    var addingMovement by rememberSaveable { mutableStateOf(false) }
    var addingRecurrence by rememberSaveable { mutableStateOf(false) }
    var selectedMovementDay by rememberSaveable(preferences.movementView) { mutableStateOf<Long?>(null) }
    var newMovementAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var loanAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var loanLent by rememberSaveable { mutableStateOf(true) }
    var newMovementDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var savingMovement by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }

    // An import replaces the data, so a pending "undo" from before it must go away.
    fun showBackupStatus(status: String) {
        messages.currentSnackbarData?.dismiss()
        scope.launch { messages.showSnackbar(status) }
    }

    fun openPage(destination: Destination) {
        nav.navigate(destination.route) { launchSingleTop = true }
    }

    val images = rememberAssistantImageSelection()

    fun closeImageReview() {
        nav.popBackStack()
        images.clear()
    }

    fun goToTab(destination: Destination) {
        nav.navigate(destination.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun change(onSuccess: () -> Unit = {}, onFinished: () -> Unit = {}, operation: suspend () -> Unit) {
        scope.launch {
            try {
                operation()
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                messages.showSnackbar(text.errorMessage(invalid, text(Strings.string.copy_revisa_los_datos_e_intentalo_de_nuevo)))
            } catch (_: Exception) {
                messages.showSnackbar(text(Strings.string.copy_no_se_pudo_guardar_el_cambio_intentalo_de_nuevo))
            } finally {
                onFinished()
            }
        }
    }

    fun saveMovement(onSuccess: () -> Unit, operation: suspend () -> Unit) {
        if (savingMovement) return
        savingMovement = true
        change(onSuccess, onFinished = { savingMovement = false }, operation = operation)
    }

    fun offerUndo(movement: Movement) {
        scope.launch {
            val result = messages.showSnackbar(
                text(Strings.string.movement_deleted), text(Strings.string.movement_undo), duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) change { finance.movements.restoreDeleted(movement) }
        }
    }

    // Deleting a whole series also stops its schedule, so only a single movement can be undone.
    fun deleteMovement(movement: Movement, series: SeriesScope, onSuccess: () -> Unit) {
        saveMovement(onSuccess = {
            onSuccess()
            if (series == SeriesScope.SINGLE) offerUndo(movement)
        }) { finance.movements.delete(movement, series) }
    }

    fun addMovement(recurring: Boolean = false, day: Long? = null, accountId: Long? = null) {
        if (data.accounts.none { !it.archived }) {
            openPage(Destination.ACCOUNTS)
        } else if (recurring) {
            addingRecurrence = true
        } else {
            newMovementDay = day
            newMovementAccountId = accountId
            addingMovement = true
        }
    }

    fun addLoanMovement(accountId: Long, lent: Boolean) {
        loanAccountId = accountId
        loanLent = lent
    }

    fun review(pending: PendingOccurrence) {
        reviewing = pending.ruleId
        reviewDay = pending.template.day
    }

    LaunchedEffect(reminder) {
        if (reminder != null) {
            val pending = finance.recurrence.first().pending.find {
                it.ruleId == reminder.ruleId && it.template.day == reminder.scheduledDay && it.variableAmount
            }
            if (pending != null) {
                addingMovement = false
                addingRecurrence = false
                loanAccountId = null
                assistantDraft = null
                assistantCreatedCategory = null
                suggestedMovementId = null
                goToTab(Destination.HOME)
                review(pending)
            }
            onReminderOpened()
        }
    }

    fun discard(pending: PendingOccurrence) = change {
        finance.recurrences.resolve(pending.ruleId, pending.template.day)
    }

    fun remindLater(pending: PendingOccurrence) = change {
        finance.recurrences.remindLater(pending.ruleId, pending.template.day, today())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        calendarDay = LocalDate.now()
        screenLock = context.hasScreenLock()
        AutoBackupService.schedule(context, container.autoBackups.state.value.folder != null)
        notifications.refresh()
        change { RecurringReminders.refresh(context, finance, container.preferences) }
    }
    LaunchedEffect(data, loadedRecurrence, preferences.monthCycle, calendarDay, preferences.notifications,
        notifications.liquidityEnabled, notifications.budgetsEnabled, notifications.cardsEnabled) {
        if (loadedRecurrence == null) return@LaunchedEffect
        try {
            RecurringReminders.refreshAfterChange(context, finance, container.preferences)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("FinanceAlerts", "Could not refresh alerts", error)
        }
    }
    LaunchedEffect(recurrence, preferences.notifications, notifications.recurringEnabled, notifications.liquidityEnabled,
        notifications.budgetsEnabled, notifications.cardsEnabled) {
        try {
            RecurringReminders.sync(context, finance, container.preferences)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("RecurringReminders", "Could not schedule reminders", error)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(messages) },
        floatingActionButton = {
            if (current == Destination.HOME || current == Destination.MOVEMENTS) {
                var expanded by remember(current) { mutableStateOf(false) }
                Box {
                    FloatingActionButton(onClick = { expanded = true }) {
                        Icon(Icons.Default.Add, contentDescription = text(Strings.string.add_movement_menu))
                    }
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text(text(Strings.string.copy_registrar_movimiento)) }, onClick = {
                            expanded = false
                            addMovement(day = selectedMovementDay.takeIf {
                                current == Destination.MOVEMENTS && preferences.movementView == MovementView.CALENDAR
                            })
                        })
                        DropdownMenuItem(text = { Text(text(Strings.string.new_recurring_movement)) }, onClick = {
                            expanded = false
                            addMovement(recurring = true)
                        })
                        DropdownMenuItem(text = { Text(text(Strings.string.assistant_image_title)) }, onClick = {
                            expanded = false
                            images.openSources()
                        })
                    }
                }
            }
        },
        bottomBar = {
            if (!secondary) NavigationBar {
                mainTabs.forEach { destination ->
                    NavigationBarItem(
                        selected = entry?.destination?.route == destination.route,
                        onClick = { goToTab(destination) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(text(destination.title), maxLines = 1, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Destination.HOME.route, modifier = Modifier.padding(padding)) {
            composable(Destination.HOME.route) {
                var overviewAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
                var editingAccount by rememberSaveable { mutableStateOf(false) }
                val overviewAccount = data.accountById[overviewAccountId]
                if (overviewAccount != null && editingAccount) {
                    val projection = liquidity?.byAccount?.get(overviewAccount.id)
                    AccountEditor(
                        overviewAccount, projection?.currentMinor ?: data.balanceAt(overviewAccount, calendarDay.toEpochDay()),
                        preferences.currency, liquidity?.closingDay, projection,
                        notifications.enableLiquidity.takeIf { preferences.notifications.liquidityAlerts },
                        onClose = { editingAccount = false }, onSave = finance.accounts::save,
                        suggestAppearance = assistant.appearanceSuggester(),
                    )
                    return@composable
                }
                HomeScreen(
                    data, preferences.currency, preferences.homeLayout, preferences.monthCycle, loadedRecurrence, liquidity,
                    { openPage(Destination.ACCOUNTS) },
                    { overviewAccountId = it },
                    { openPage(Destination.BUDGETS) },
                    { budgetId -> nav.navigate("budgets/$budgetId") { launchSingleTop = true } },
                    { goToTab(Destination.REPORTS) },
                    { openPage(Destination.HOME_SECTIONS) },
                    pendingContent = {
                        PendingTransactions(data, recurrence.pending, ::review, ::discard, ::remindLater) {
                            openPage(Destination.RECURRING)
                        }
                    }
                ) {
                    Row {
                        BackupMenu(finance.backups) { status -> showBackupStatus(status) }
                        IconButton(onClick = { openPage(Destination.ASSISTANT) }) {
                            Icon(Icons.Default.Face, contentDescription = text(Strings.string.assistant_title))
                        }
                        IconButton(onClick = { openPage(Destination.SETTINGS) }) {
                            Icon(Icons.Default.Settings, contentDescription = text(Strings.string.settings_title))
                        }
                    }
                }
                if (overviewAccount != null) {
                    AccountOverview(data, overviewAccount, preferences.monthCycle, calendarDay,
                        onClose = { overviewAccountId = null },
                        onEdit = { editingAccount = true },
                        onAddMovement = {
                            overviewAccountId = null
                            addMovement(accountId = overviewAccount.id)
                        },
                        onAddLoanMovement = { lent ->
                            overviewAccountId = null
                            addLoanMovement(overviewAccount.id, lent)
                        },
                    )
                }
            }
            composable(Destination.HOME_SECTIONS.route) {
                HomeSectionsScreen(preferences.homeLayout, onBack = { nav.popBackStack() }) {
                    onPreferences(preferences.copy(homeLayout = it))
                    nav.popBackStack()
                }
            }
            composable(Destination.MOVEMENTS.route) {
                MovementsScreen(
                    data, preferences.monthCycle, preferences.movementView, preferences.currency,
                    selectedMovementDay, { selectedMovementDay = it },
                    onSave = { movement, close ->
                        saveMovement(onSuccess = close) { finance.movements.edit(movement, SeriesScope.SINGLE) }
                    },
                    onDelete = { movement, series, close -> deleteMovement(movement, series, close) },
                    onCreate = { movement, close ->
                        saveMovement(onSuccess = close) { finance.movements.save(movement) }
                    },
                    pendingCount = recurrence.pending.size,
                    onRecurrences = { openPage(Destination.RECURRING) },
                    onAdd = { addMovement(day = selectedMovementDay) },
                    saving = savingMovement
                )
            }
            composable(Destination.RECURRING.route) {
                var editing by rememberSaveable { mutableStateOf<Long?>(null) }
                RecurringScreen(data, recurrence,
                    onBack = { nav.popBackStack() },
                    onAdd = { addMovement(recurring = true) },
                    onEdit = { editing = it.id },
                    onDeleteRule = { rule -> change { finance.recurrences.delete(rule.id) } },
                    onPause = { rule, pause, resumeDay -> change {
                        finance.recurrences.pause(rule.id, pause, today(), resumeDay)
                        if (!pause) finance.recurrences.processDue()
                    } },
                    onSkip = { rule -> change { finance.recurrences.skip(rule.id, rule.template.day) } },
                    onReview = ::review,
                    onDiscard = ::discard,
                    onRemindLater = ::remindLater,
                    enableNotifications = notifications.enableRecurring.takeIf { preferences.notifications.recurringReminders }
                )
                recurrence.rules.find { it.id == editing }?.let { rule ->
                    MovementEditor(data, rule.template, onClose = { editing = null },
                        title = text(Strings.string.copy_editar_movimiento_recurrente), initialRepeat = rule.settings,
                        onSaveRepeating = { movement, settings ->
                            saveMovement(onSuccess = { editing = null }) {
                                finance.recurrences.update(rule.id, movement, settings)
                            }
                        },
                        saving = savingMovement,
                        onSave = {}
                    )
                }
            }
            composable(Destination.ACCOUNTS.route) {
                var correctingId by rememberSaveable { mutableStateOf<Long?>(null) }
                var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
                var movementAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
                var reconciliationDay by rememberSaveable { mutableStateOf<Long?>(null) }
                AccountsScreen(
                    data, preferences.currency, liquidity, preferences.monthCycle, { nav.popBackStack() },
                    onSave = finance.accounts::save,
                    onEnableLiquidityAlerts = notifications.enableLiquidity.takeIf { preferences.notifications.liquidityAlerts },
                    onArchive = { account, archived -> change { finance.accounts.setArchived(account.id, archived) } },
                    onReconcile = finance.accounts::reconcile,
                    onAddMovement = { accountId, day ->
                        movementAccountId = accountId
                        reconciliationDay = day
                    },
                    onEditMovement = { correctingId = it.id },
                    onDeleteMovement = { deletingId = it.id },
                    onAddLoanMovement = ::addLoanMovement,
                    suggestAppearance = assistant.appearanceSuggester(),
                )
                movementAccountId?.let { accountId ->
                    val close = { movementAccountId = null }
                    MovementEditor(data, onClose = close, initialDay = reconciliationDay,
                        initialAccountId = accountId, saving = savingMovement) { movement ->
                        saveMovement(onSuccess = close) { finance.movements.save(movement) }
                    }
                }
                data.movements.find { it.id == correctingId }?.let { original ->
                    val close = { correctingId = null }
                    MovementEditor(data, original, onClose = close, saving = savingMovement) { movement ->
                        saveMovement(onSuccess = close) { finance.movements.edit(movement, SeriesScope.SINGLE) }
                    }
                }
                data.movements.find { it.id == deletingId }?.let { movement ->
                    val close = { if (!savingMovement) deletingId = null }
                    DeleteDialog(text(Strings.string.copy_eliminar_este_movimiento), close) {
                        deleteMovement(movement, SeriesScope.SINGLE) { deletingId = null }
                    }
                }
            }
            composable(Destination.REPORTS.route) {
                ReportsScreen(data, preferences.currency, preferences.monthCycle, loadedRecurrence,
                    preferences.smallExpenseThresholds, preferences.reportLayout,
                    onEditSections = { openPage(Destination.REPORT_SECTIONS) }, onSuggest = { item ->
                        suggestedMovementId = item.template.id
                        suggestionFirstDay = item.settings.firstDay
                    })
            }
            composable(Destination.REPORT_SECTIONS.route) {
                ReportSectionsScreen(preferences.reportLayout, onBack = { nav.popBackStack() }) {
                    onPreferences(preferences.copy(reportLayout = it))
                    nav.popBackStack()
                }
            }
            composable(Destination.CATEGORIES.route) {
                CategoriesScreen(
                    data,
                    onSave = { change { finance.categories.save(it) } },
                    onDelete = { id, onDeleted -> change(onSuccess = onDeleted) { finance.categories.delete(id) } },
                    suggestAppearance = assistant.appearanceSuggester(),
                )
            }
            composable(Destination.SETTINGS.route) {
                SettingsScreen(preferences, version, onBack = { nav.popBackStack() }) { section ->
                    when (section) {
                        SettingsSection.ACCOUNTS -> openPage(Destination.ACCOUNTS)
                        SettingsSection.BUDGETS -> openPage(Destination.BUDGETS)
                        SettingsSection.ASSISTANT -> openPage(Destination.ASSISTANT_SETTINGS)
                        SettingsSection.BACKUP -> openPage(Destination.SETTINGS_BACKUP)
                        else -> nav.navigate("settings/${section.name}") { launchSingleTop = true }
                    }
                }
            }
            composable(
                Destination.SETTINGS_SECTION.route,
                arguments = listOf(navArgument("section") { type = NavType.StringType }),
            ) { entry ->
                val section = SettingsSection.entries.firstOrNull { it.name == entry.arguments?.getString("section") }
                if (section == null) {
                    LaunchedEffect(entry) { nav.popBackStack() }
                } else {
                    SettingsSectionScreen(
                        section, preferences, version,
                        onBack = { nav.popBackStack() },
                        onChange = onPreferences,
                        onAddQuickExpenseTile = onAddQuickExpenseTile?.let { add ->
                            { add(text(Strings.string.quick_expense)) }
                        },
                        enableRecurringInAndroid = notifications.enableRecurring,
                        enableLiquidityInAndroid = notifications.enableLiquidity,
                        enableBudgetsInAndroid = notifications.enableBudgets,
                        enableCardsInAndroid = notifications.enableCards,
                        enableAppLock = onEnableAppLock.takeIf { screenLock },
                        budgets = data.budgets,
                    )
                }
            }
            composable(Destination.SETTINGS_BACKUP.route) {
                BackupScreen(finance.backups, container.autoBackups,
                    onSchedule = { AutoBackupService.schedule(context, it) },
                    onBack = { nav.popBackStack() },
                ) { status ->
                    showBackupStatus(status)
                }
            }
            composable(Destination.ASSISTANT.route) {
                val export = rememberBackupExport(finance.backups) { status -> showBackupStatus(status) }
                AssistantScreen(data, preferences.monthCycle, assistant.provider, assistant.service, container.assistantConnection,
                    assistant.configured,
                    onBack = { nav.popBackStack() },
                    onSettings = { openPage(Destination.ASSISTANT_SETTINGS) },
                    exportBusy = export.busy,
                    onExport = export.open,
                    onImage = images::openSources,
                    onCreateCategory = finance.categories::createFromAssistant,
                    onDraft = { draft, category ->
                        assistantCreatedCategory = category
                        assistantDraft = draft
                    },
                )
            }
            composable(Destination.ASSISTANT_IMAGE.route) {
                BackHandler { closeImageReview() }
                images.uri?.let { uri ->
                    AssistantImageScreen(data, assistant.provider, assistant.service, container.assistantConnection, uri,
                        assistant.configured,
                        onBack = ::closeImageReview,
                        onSettings = { openPage(Destination.ASSISTANT_SETTINGS) },
                        onDraft = { draft, currency ->
                            assistantCreatedCategory = null
                            assistantDraft = AssistantResult.Draft(draft.movement, currency)
                            closeImageReview()
                        },
                    )
                }
            }
            composable(Destination.ASSISTANT_SETTINGS.route) {
                AssistantSettingsScreen(assistant.provider, container.assistantConnection, assistant.credentials,
                    assistant.configured,
                    service = assistant.service,
                    onService = assistant.onService,
                    onConfigured = assistant.onConfigured, onBack = { nav.popBackStack() })
            }
            val budgetScreen: @Composable (Long?) -> Unit = { budgetId ->
                BudgetsScreen(data, preferences.currency, preferences.monthCycle, loadedRecurrence,
                    onClose = { nav.popBackStack() },
                    onSave = { change { finance.budgets.save(it) } },
                    onDelete = { change { finance.budgets.delete(it) } },
                    initialBudgetId = budgetId,
                )
            }
            composable(Destination.BUDGETS.route) { budgetScreen(null) }
            composable(Destination.BUDGET_DETAIL.route, arguments = listOf(navArgument("budgetId") { type = NavType.LongType })) {
                budgetScreen(it.arguments?.getLong("budgetId"))
            }
        }
    }
    images.SourceSheet(
        onSelected = { openPage(Destination.ASSISTANT_IMAGE) },
        onFailure = { error -> scope.launch { messages.showSnackbar(text(error)) } },
    )
    val pending = recurrence.pending.find { it.ruleId == reviewing && it.template.day == reviewDay }
    if (pending != null) key(pending.ruleId, pending.template.day) {
        val close = {
            reviewing = null
            reviewDay = null
        }
        MovementEditor(data, pending.template, onClose = close,
            title = text(Strings.string.copy_confirmar_movimiento), saveLabel = text(Strings.string.copy_confirmar_movimiento),
            saving = savingMovement, focusAmount = pending.variableAmount
        ) { movement ->
            saveMovement(onSuccess = close) { finance.recurrences.resolve(pending.ruleId, pending.template.day, movement) }
        }
    }
    suggestedMovementId?.let { id -> data.movements.find { it.id == id } }?.let { template ->
        val settings = RepeatSettings(RecurrenceMode.MANUAL, firstDay = suggestionFirstDay)
        MovementEditor(data, original = template.copy(id = 0L), onClose = { suggestedMovementId = null },
            title = text(Strings.string.report_suggestion_form), initialRepeat = settings,
            saveLabel = text(Strings.string.report_suggestion_action), scheduleOnly = true,
            saving = savingMovement, onSave = {},
            onSaveRepeating = { movement, settings ->
                saveMovement(onSuccess = {
                    suggestedMovementId = null
                    scope.launch { messages.showSnackbar(text(Strings.string.report_suggestion_saved)) }
                }) { finance.recurrences.schedule(movement, settings) }
            }
        )
    }
    if (addingRecurrence) {
        val close = { addingRecurrence = false }
        val settings = remember { RepeatSettings(RecurrenceMode.MANUAL, firstDay = today() + 1) }
        MovementEditor(data, onClose = close,
            title = text(Strings.string.new_recurring_movement), initialRepeat = settings,
            saveLabel = text(Strings.string.save_recurring_movement), scheduleOnly = true,
            saving = savingMovement, onSave = {},
            onSaveRepeating = { movement, repeat ->
                saveMovement(onSuccess = {
                    close()
                    scope.launch { messages.showSnackbar(text(Strings.string.recurring_movement_saved)) }
                }) { finance.recurrences.schedule(movement, repeat) }
            },
        )
    }
    loanAccountId?.let(data.accountById::get)?.let { loan ->
        val close = { loanAccountId = null }
        val draft = remember(loan.id, loanLent) {
            val now = LocalTime.now()
            data.loanTransfer(loan, loanLent, today(), now.hour * 60 + now.minute)
        }
        MovementEditor(data, draft, onClose = close, title = text(Strings.string.copy_registrar_movimiento),
            saving = savingMovement) { movement ->
            saveMovement(onSuccess = close) { finance.movements.save(movement) }
        }
    }
    assistantDraft?.let { draft ->
        val close = { assistantDraft = null; assistantCreatedCategory = null }
        val added = assistantCreatedCategory?.takeUnless { data.categoryById.containsKey(it.id) }
        val draftData = if (added == null) data else data.copy(categories = data.categories + added)
        MovementEditor(draftData, draft.movement, onClose = close, sourceCurrency = draft.claimedCurrency,
            title = text(Strings.string.assistant_review_draft), saving = savingMovement) { movement ->
            saveMovement(onSuccess = close) { finance.movements.save(movement) }
        }
    }
    if (addingMovement) MovementEditor(data, onClose = { addingMovement = false }, initialDay = newMovementDay,
        initialAccountId = newMovementAccountId,
        templateActions = MovementTemplateActions(
            save = { template, close -> saveMovement(onSuccess = close) { finance.templates.save(template) } },
            delete = { id, close -> saveMovement(onSuccess = close) { finance.templates.delete(id) } },
        ),
        saving = savingMovement
    ) { movement ->
        saveMovement(onSuccess = { addingMovement = false }) { finance.movements.save(movement) }
    }
}
