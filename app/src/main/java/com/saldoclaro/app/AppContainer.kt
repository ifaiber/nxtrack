package com.saldoclaro.app

import android.content.Context
import com.saldoclaro.data.assistant.AndroidAssistantConnection
import com.saldoclaro.data.assistant.KeystoreAssistantCredentials
import com.saldoclaro.data.assistant.RemoteAssistantProvider
import com.saldoclaro.data.backup.JsonBackupCodec
import com.saldoclaro.data.backup.SafBackupFolder
import com.saldoclaro.data.preferences.SharedPreferencesAutoBackupStore
import com.saldoclaro.domain.usecase.AutoBackupUseCases
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.data.local.openFinanceStore
import com.saldoclaro.data.preferences.SharedPreferencesAssistantServiceStore
import com.saldoclaro.data.preferences.SharedPreferencesRepository
import com.saldoclaro.domain.assistant.AssistantConnection
import com.saldoclaro.domain.assistant.AssistantCredentials
import com.saldoclaro.domain.assistant.AssistantService
import com.saldoclaro.domain.assistant.AssistantServiceStore
import com.saldoclaro.domain.repository.PreferencesRepository
import com.saldoclaro.domain.usecase.FinanceUseCases
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Composition root: the only place that knows which implementation backs each domain port. */
internal class AppContainer(private val context: Context) {
    /** For work that must outlive the screen that starts it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val appLock = AppLockState()
    val preferences: PreferencesRepository by lazy { SharedPreferencesRepository(context) }
    val finance by lazy { FinanceUseCases(openFinanceStore(context), JsonBackupCodec()) }
    val assistantConnection: AssistantConnection by lazy { AndroidAssistantConnection(context) }
    val assistantServices: AssistantServiceStore by lazy { SharedPreferencesAssistantServiceStore(context) }
    val autoBackups by lazy {
        AutoBackupUseCases(
            finance.backups, SharedPreferencesAutoBackupStore(context), { SafBackupFolder(context, it) },
            // Named after the app, so that the production and preview copies never rotate each other.
            { context.getString(Strings.string.copy_saldo_claro).filterNot(Char::isWhitespace) },
        )
    }
    private val credentialsByService = mutableMapOf<AssistantService, AssistantCredentials>()

    fun credentials(service: AssistantService): AssistantCredentials =
        credentialsByService.getOrPut(service) { KeystoreAssistantCredentials(context, service) }

    fun assistantProvider(service: AssistantService) =
        RemoteAssistantProvider(service, assistantConnection, credentials(service)::read)
}
