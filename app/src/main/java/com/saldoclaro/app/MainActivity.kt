package com.saldoclaro.app

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.core.view.WindowCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.saldoclaro.app.assistant.AssistantConnection
import com.saldoclaro.app.assistant.AssistantCredentials
import com.saldoclaro.app.assistant.AssistantImageScreen
import com.saldoclaro.app.assistant.rememberAssistantImageSelection
import com.saldoclaro.app.assistant.AssistantScreen
import com.saldoclaro.app.assistant.AssistantSettingsScreen
import com.saldoclaro.app.assistant.AssistantService
import com.saldoclaro.app.assistant.AssistantTransport
import com.saldoclaro.app.assistant.RemoteAssistantProvider
import com.saldoclaro.core.AssistantResult
import com.saldoclaro.budgets.BudgetsScreen
import com.saldoclaro.backup.BackupMenu
import com.saldoclaro.backup.BackupScreen
import com.saldoclaro.backup.rememberBackupExport
import com.saldoclaro.core.Category
import com.saldoclaro.categories.CategoriesScreen
import com.saldoclaro.reports.ReportsScreen
import com.saldoclaro.reports.ReportSectionsScreen
import com.saldoclaro.reports.ReductionResult
import com.saldoclaro.reports.ReductionSession
import com.saldoclaro.app.assistant.AssistantException
import com.saldoclaro.app.assistant.message
import com.saldoclaro.core.FinanceRepository
import com.saldoclaro.core.FinanceSnapshot
import com.saldoclaro.core.RecurringState
import com.saldoclaro.core.PendingOccurrence
import com.saldoclaro.core.SeriesOccurrence
import com.saldoclaro.core.MovementView
import com.saldoclaro.core.SeriesScope
import com.saldoclaro.core.SmartFeature
import com.saldoclaro.core.today
import com.saldoclaro.core.ReportSection
import com.saldoclaro.core.RecurrenceMode
import com.saldoclaro.core.RepeatSettings
import com.saldoclaro.core.liquidityProjection
import java.time.LocalDate
import com.saldoclaro.recurring.PendingTransactions
import com.saldoclaro.recurring.RecurringScreen
import com.saldoclaro.core.localFinanceRepository
import com.saldoclaro.home.HomeScreen
import com.saldoclaro.home.HomeSectionsScreen
import com.saldoclaro.movements.MovementEditor
import com.saldoclaro.movements.MovementTemplateActions
import com.saldoclaro.movements.MovementsScreen
import com.saldoclaro.settings.AppPreferences
import com.saldoclaro.settings.SettingsScreen
import com.saldoclaro.settings.SettingsSection
import com.saldoclaro.settings.SettingsSectionScreen
import com.saldoclaro.ui.DeleteDialog
import com.saldoclaro.ui.errorMessage
import com.saldoclaro.settings.PreferencesStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SaldoClaroApplication : Application() {
    val finance by lazy { localFinanceRepository(this) }
    val options by lazy { PreferencesStore(this) }
}

class MainActivity : ComponentActivity() {
    private var reminder by mutableStateOf<SeriesOccurrence?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminder = RecurringReminders.reviewTarget(intent)
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(localizedContext(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) reminder = RecurringReminders.reviewTarget(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val app = application as SaldoClaroApplication
            val preferences by app.options.preferences.collectAsStateWithLifecycle()
            val version = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
            LaunchedEffect(preferences.logoBackground) { updateLauncherIcon(preferences.logoBackground) }
            AppAppearance(this, preferences) { dark ->
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides this@MainActivity) {
                    FinanceStartup(app.finance, preferences.logoBackground) { data ->
                        FinanceApp(app.finance, data, preferences, version, reminder, { reminder = null },
                            if (android.os.Build.VERSION.SDK_INT >= 33) { label -> requestQuickExpenseTile(label) } else null,
                        ) { updated ->
                            val languageChanged = updated.language != preferences.language
                            app.options.update(updated)
                            if (languageChanged) recreate()
                        }
                    }
                }
            }
        }
    }
}

private enum class Destination(val route: String, val title: Int, val icon: ImageVector) {
    HOME("home", Strings.string.copy_inicio, Icons.Default.Home),
    MOVEMENTS("movements", Strings.string.copy_movimientos, Icons.AutoMirrored.Filled.List),
    REPORTS("reports", Strings.string.copy_analisis, Icons.Default.CheckCircle),
    CATEGORIES("categories", Strings.string.copy_categorias, Icons.Default.Star),
    RECURRING("recurring", Strings.string.copy_recurrentes, Icons.Default.CheckCircle),
    ACCOUNTS("accounts", Strings.string.copy_cuentas, Icons.Default.Star),
    BUDGETS("budgets", Strings.string.copy_presupuestos, Icons.Default.CheckCircle),
    BUDGET_DETAIL("budgets/{budgetId}", Strings.string.copy_presupuestos, Icons.Default.CheckCircle),
    SETTINGS("settings", Strings.string.settings_title, Icons.Default.Settings),
    SETTINGS_SECTION("settings/{section}", Strings.string.settings_title, Icons.Default.Settings),
    SETTINGS_BACKUP("settings-backup", Strings.string.settings_backup, Icons.Default.Settings),
    HOME_SECTIONS("home-sections", Strings.string.copy_editar_secciones, Icons.Default.Star),
    REPORT_SECTIONS("report-sections", Strings.string.copy_editar_secciones, Icons.Default.Star),
    ASSISTANT("assistant", Strings.string.assistant_title, Icons.Default.Face),
    ASSISTANT_SETTINGS("assistant-settings", Strings.string.assistant_title, Icons.Default.Face),
    ASSISTANT_IMAGE("assistant-image", Strings.string.assistant_image_title, Icons.Default.Face)
}

private val mainTabs = listOf(Destination.HOME, Destination.MOVEMENTS, Destination.REPORTS, Destination.CATEGORIES)

@Composable
private fun FinanceApp(
    repository: FinanceRepository, data: FinanceSnapshot, preferences: AppPreferences, version: String,
    reminder: SeriesOccurrence?, onReminderOpened: () -> Unit,
    onAddQuickExpenseTile: ((String) -> Unit)?,
    onPreferences: (AppPreferences) -> Unit
) {
    val text = uiStrings()
    val context = LocalContext.current
    val assistantSettings = remember(context) { context.getSharedPreferences("assistant", Context.MODE_PRIVATE) }
    var assistantService by remember(assistantSettings) {
        val selectedId = assistantSettings.getString("provider", null)
        mutableStateOf(AssistantService.entries.find { it.storageId == selectedId } ?: AssistantService.GROQ)
    }
    val geminiCredentials = remember(context) { AssistantCredentials(context.applicationContext, AssistantService.GEMINI) }
    val groqCredentials = remember(context) { AssistantCredentials(context.applicationContext, AssistantService.GROQ) }
    val assistantCredentials = if (assistantService == AssistantService.GEMINI) geminiCredentials else groqCredentials
    val assistantConnection = remember(context) { AssistantConnection(context.applicationContext) }
    val assistantProvider = remember(assistantService, assistantConnection, assistantCredentials) {
        RemoteAssistantProvider(AssistantTransport(assistantService, assistantConnection, assistantCredentials::read))
    }
    val iconProvider = remember(assistantConnection, geminiCredentials) {
        RemoteAssistantProvider(AssistantTransport(AssistantService.GEMINI, assistantConnection, geminiCredentials::read))
    }
    val scope = rememberCoroutineScope()
    val reductionSession = remember(scope, assistantProvider) {
        ReductionSession(scope) { summary, language ->
            try {
                ReductionResult.Success(assistantProvider.analyzeReduction(summary, language))
            } catch (error: AssistantException) {
                ReductionResult.Failure(error.reason.message())
            }
        }
    }
    var assistantConfigured by remember(assistantCredentials) { mutableStateOf(assistantCredentials.configured()) }
    var assistantDraft by remember { mutableStateOf<AssistantResult.Draft?>(null) }
    var assistantCreatedCategory by remember { mutableStateOf<Category?>(null) }
    var notificationsEnabled by remember { mutableStateOf(RecurringReminders.enabled(context)) }
    var liquidityNotificationsEnabled by remember { mutableStateOf(LiquidityNotifications.enabled(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsEnabled = RecurringReminders.enabled(context)
        liquidityNotificationsEnabled = LiquidityNotifications.enabled(context)
    }
    LaunchedEffect(context) {
        val permissions = context.getSharedPreferences("notification_permissions", Context.MODE_PRIVATE)
        if (!permissions.getBoolean("requested_on_start", false) && RecurringReminders.needsPermission(context) &&
            (preferences.notifications.recurringReminders || preferences.notifications.liquidityAlerts)
        ) {
            permissions.edit().putBoolean("requested_on_start", true).apply()
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val enableNotifications: (() -> Unit)? = if (notificationsEnabled) null else {
        {
            if (RecurringReminders.needsPermission(context)) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                RecurringReminders.openSettings(context)
            }
        }
    }
    val enableLiquidityAlerts: (() -> Unit)? = if (liquidityNotificationsEnabled) null else {
        {
            if (RecurringReminders.needsPermission(context)) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                LiquidityNotifications.openSettings(context)
            }
        }
    }
    var reviewing by rememberSaveable { mutableStateOf<Long?>(null) }
    var reviewDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val loadedRecurrence by repository.recurrence.collectAsStateWithLifecycle(initialValue = null)
    val recurrence = loadedRecurrence ?: RecurringState()
    var calendarDay by remember { mutableStateOf(LocalDate.now()) }
    val liquidity = if (SmartFeature.BALANCE_PROJECTION in preferences.smartFeatures) {
        remember(data, loadedRecurrence, preferences.monthCycle, calendarDay) {
            loadedRecurrence?.let { data.liquidityProjection(it, preferences.monthCycle, calendarDay) }
        }
    } else null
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
    var newMovementDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var savingMovement by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }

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
                messages.showSnackbar(text.errorMessage(invalid.message, text(Strings.string.copy_revisa_los_datos_e_intentalo_de_nuevo)))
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

    fun review(pending: PendingOccurrence) {
        reviewing = pending.ruleId
        reviewDay = pending.template.day
    }

    LaunchedEffect(reminder) {
        if (reminder != null) {
            val pending = repository.recurrence.first().pending.find {
                it.ruleId == reminder.ruleId && it.template.day == reminder.scheduledDay && it.variableAmount
            }
            if (pending != null) {
                addingMovement = false
                addingRecurrence = false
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
        repository.resolveOccurrence(pending.ruleId, pending.template.day)
    }

    fun remindLater(pending: PendingOccurrence) = change {
        repository.remindOccurrenceLater(pending.ruleId, pending.template.day, today())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        calendarDay = LocalDate.now()
        notificationsEnabled = RecurringReminders.enabled(context)
        liquidityNotificationsEnabled = LiquidityNotifications.enabled(context)
        change { RecurringReminders.refresh(context, repository) }
    }
    LaunchedEffect(data, loadedRecurrence, preferences.monthCycle, calendarDay,
        preferences.notifications.liquidityAlerts, liquidityNotificationsEnabled) {
        if (loadedRecurrence == null) return@LaunchedEffect
        try {
            RecurringReminders.syncLiquidity(context, repository)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("LiquidityNotifications", "Could not refresh liquidity alerts", error)
        }
    }
    LaunchedEffect(recurrence, preferences.notifications, notificationsEnabled, liquidityNotificationsEnabled) {
        try {
            RecurringReminders.sync(context, repository)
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
                        enableLiquidityAlerts.takeIf { preferences.notifications.liquidityAlerts },
                        onClose = { editingAccount = false }, onSave = repository::saveAccount,
                        suggestAppearance = if (geminiCredentials.configured()) iconProvider::suggestAppearance else null,
                    )
                    return@composable
                }
                HomeScreen(
                    data, preferences.currency, preferences.homeLayout, preferences.monthCycle, loadedRecurrence, liquidity,
                    preferences.smartFeatures,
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
                        BackupMenu(repository) { status -> scope.launch { messages.showSnackbar(status) } }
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
                        saveMovement(onSuccess = close) { repository.editMovement(movement, SeriesScope.SINGLE) }
                    },
                    onDelete = { movement, scope, close ->
                        saveMovement(onSuccess = close) { repository.deleteMovement(movement, scope) }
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
                    onDeleteRule = { rule -> change { repository.deleteRecurrence(rule.id) } },
                    onPause = { rule, pause, resumeDay -> change {
                        repository.pauseRecurrence(rule.id, pause, today(), resumeDay)
                        if (!pause) repository.processRecurrences()
                    } },
                    onSkip = { rule -> change { repository.skipRecurrence(rule.id, rule.template.day) } },
                    onReview = ::review,
                    onDiscard = ::discard,
                    onRemindLater = ::remindLater,
                    enableNotifications = enableNotifications.takeIf { preferences.notifications.recurringReminders }
                )
                recurrence.rules.find { it.id == editing }?.let { rule ->
                    MovementEditor(data, rule.template, onClose = { editing = null },
                        title = text(Strings.string.copy_editar_movimiento_recurrente), initialRepeat = rule.settings,
                        onSaveRepeating = { movement, settings ->
                            saveMovement(onSuccess = { editing = null }) {
                                repository.updateRecurrence(rule.id, movement, settings)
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
                    onSave = repository::saveAccount,
                    onEnableLiquidityAlerts = enableLiquidityAlerts.takeIf { preferences.notifications.liquidityAlerts },
                    onArchive = { account, archived -> change { repository.archiveAccount(account, archived) } },
                    onReconcile = repository::reconcileAccount,
                    onAddMovement = { accountId, day ->
                        movementAccountId = accountId
                        reconciliationDay = day
                    },
                    onEditMovement = { correctingId = it.id },
                    onDeleteMovement = { deletingId = it.id },
                    suggestAppearance = if (geminiCredentials.configured()) iconProvider::suggestAppearance else null,
                )
                movementAccountId?.let { accountId ->
                    val close = { movementAccountId = null }
                    MovementEditor(data, onClose = close, initialDay = reconciliationDay,
                        initialAccountId = accountId, saving = savingMovement) { movement ->
                        saveMovement(onSuccess = close) { repository.saveMovement(movement) }
                    }
                }
                data.movements.find { it.id == correctingId }?.let { original ->
                    val close = { correctingId = null }
                    MovementEditor(data, original, onClose = close, saving = savingMovement) { movement ->
                        saveMovement(onSuccess = close) { repository.editMovement(movement, SeriesScope.SINGLE) }
                    }
                }
                data.movements.find { it.id == deletingId }?.let { movement ->
                    val close = { if (!savingMovement) deletingId = null }
                    DeleteDialog(text(Strings.string.copy_eliminar_este_movimiento), close) {
                        saveMovement(onSuccess = { deletingId = null }) { repository.deleteMovement(movement, SeriesScope.SINGLE) }
                    }
                }
            }
            composable(Destination.REPORTS.route) {
                val online = if (ReportSection.SPENDING_REDUCTION in preferences.reportLayout.visible) {
                    assistantConnection.updates.collectAsStateWithLifecycle(initialValue = assistantConnection.available()).value
                } else false
                ReportsScreen(data, preferences.currency, preferences.monthCycle, loadedRecurrence,
                    preferences.smallExpenseThresholds, preferences.smartFeatures, preferences.reportLayout,
                    onEditSections = { openPage(Destination.REPORT_SECTIONS) }, onSuggest = { item ->
                        suggestedMovementId = item.template.id
                        suggestionFirstDay = item.settings.firstDay
                    }, reductionSession = reductionSession, assistantConfigured = assistantConfigured, online = online,
                    onConfigureAssistant = { openPage(Destination.ASSISTANT_SETTINGS) })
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
                    onSave = { change { repository.saveCategory(it) } },
                    onDelete = { id, onDeleted -> change(onSuccess = onDeleted) { repository.deleteCategory(id) } },
                    suggestAppearance = if (geminiCredentials.configured()) iconProvider::suggestAppearance else null,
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
                        enableRecurringInAndroid = enableNotifications,
                        enableLiquidityInAndroid = enableLiquidityAlerts,
                    )
                }
            }
            composable(Destination.SETTINGS_BACKUP.route) {
                BackupScreen(repository, onBack = { nav.popBackStack() }) { status ->
                    scope.launch { messages.showSnackbar(status) }
                }
            }
            composable(Destination.ASSISTANT.route) {
                val export = rememberBackupExport(repository) { status -> scope.launch { messages.showSnackbar(status) } }
                AssistantScreen(data, preferences.monthCycle, assistantProvider, assistantService, assistantConnection, assistantConfigured,
                    onBack = { nav.popBackStack() },
                    onSettings = { openPage(Destination.ASSISTANT_SETTINGS) },
                    export = export,
                    onImage = images::openSources,
                    onCreateCategory = repository::createAssistantCategory,
                    onDraft = { draft, category ->
                        assistantCreatedCategory = category
                        assistantDraft = draft
                    },
                )
            }
            composable(Destination.ASSISTANT_IMAGE.route) {
                BackHandler { closeImageReview() }
                images.uri?.let { uri ->
                    AssistantImageScreen(data, assistantProvider, assistantService, assistantConnection, uri, assistantConfigured,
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
                AssistantSettingsScreen(assistantProvider, assistantConnection, assistantCredentials, assistantConfigured,
                    service = assistantService,
                    onService = { service ->
                        assistantService = service
                        assistantSettings.edit().putString("provider", service.storageId).apply()
                    },
                    onConfigured = { assistantConfigured = it }, onBack = { nav.popBackStack() })
            }
            val budgetScreen: @Composable (Long?) -> Unit = { budgetId ->
                BudgetsScreen(data, preferences.currency, preferences.monthCycle, loadedRecurrence, preferences.smartFeatures,
                    onClose = { nav.popBackStack() },
                    onSave = { change { repository.saveBudget(it) } },
                    onDelete = { change { repository.deleteBudget(it) } },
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
            saveMovement(onSuccess = close) { repository.resolveOccurrence(pending.ruleId, pending.template.day, movement) }
        }
    }
    suggestedMovementId?.takeIf { SmartFeature.RECURRENCE_SUGGESTIONS in preferences.smartFeatures }
        ?.let { id -> data.movements.find { it.id == id } }?.let { template ->
        val settings = RepeatSettings(RecurrenceMode.MANUAL, firstDay = suggestionFirstDay)
        MovementEditor(data, original = template.copy(id = 0L), onClose = { suggestedMovementId = null },
            title = text(Strings.string.report_suggestion_form), initialRepeat = settings,
            saveLabel = text(Strings.string.report_suggestion_action), scheduleOnly = true,
            saving = savingMovement, onSave = {},
            onSaveRepeating = { movement, settings ->
                saveMovement(onSuccess = {
                    suggestedMovementId = null
                    scope.launch { messages.showSnackbar(text(Strings.string.report_suggestion_saved)) }
                }) { repository.scheduleRecurrence(movement, settings) }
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
                }) { repository.scheduleRecurrence(movement, repeat) }
            },
        )
    }
    assistantDraft?.let { draft ->
        val close = { assistantDraft = null; assistantCreatedCategory = null }
        val added = assistantCreatedCategory?.takeUnless { data.categoryById.containsKey(it.id) }
        val draftData = if (added == null) data else data.copy(categories = data.categories + added)
        MovementEditor(draftData, draft.movement, onClose = close, sourceCurrency = draft.claimedCurrency,
            title = text(Strings.string.assistant_review_draft), saving = savingMovement) { movement ->
            saveMovement(onSuccess = close) { repository.saveMovement(movement) }
        }
    }
    if (addingMovement) MovementEditor(data, onClose = { addingMovement = false }, initialDay = newMovementDay,
        initialAccountId = newMovementAccountId,
        templateActions = MovementTemplateActions(
            save = { template, close -> saveMovement(onSuccess = close) { repository.saveMovementTemplate(template) } },
            delete = { id, close -> saveMovement(onSuccess = close) { repository.deleteMovementTemplate(id) } },
        ),
        saving = savingMovement
    ) { movement ->
        saveMovement(onSuccess = { addingMovement = false }) { repository.saveMovement(movement) }
    }
}
