package com.saldoclaro.backup

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.saldoclaro.domain.repository.AutoBackupError
import com.saldoclaro.domain.repository.AutoBackupState
import com.saldoclaro.domain.usecase.AutoBackupResult
import com.saldoclaro.domain.usecase.AutoBackupUseCases
import com.saldoclaro.ui.Panel
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

internal class AutoBackupActions(
    val state: AutoBackupState,
    val busy: Boolean,
    val chooseFolder: () -> Unit,
    val copyNow: () -> Unit,
    val disable: () -> Unit,
)

@Composable
internal fun rememberAutoBackupActions(
    autoBackups: AutoBackupUseCases, onSchedule: (Boolean) -> Unit, onStatus: (String) -> Unit,
): AutoBackupActions {
    val text = uiStrings()
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val state by autoBackups.state.collectAsState()
    var busy by remember { mutableStateOf(false) }

    fun perform(operation: suspend () -> Unit) {
        scope.launch {
            busy = true
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onStatus(text(Strings.string.auto_backup_folder_failed))
            } finally {
                busy = false
            }
        }
    }

    suspend fun copy(force: Boolean) {
        when (autoBackups.run(LocalDateTime.now(), force)) {
            AutoBackupResult.SAVED -> onStatus(text(Strings.string.auto_backup_saved))
            AutoBackupResult.NO_DATA -> onStatus(text(Strings.string.auto_backup_no_data))
            // A failure stays visible in the panel.
            AutoBackupResult.FAILED, AutoBackupResult.UNCHANGED, AutoBackupResult.DISABLED -> Unit
        }
    }

    fun release(folder: String) {
        // The grant may already be gone, for instance when the folder was deleted.
        runCatching { resolver.releasePersistableUriPermission(Uri.parse(folder), FOLDER_ACCESS) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) perform {
            resolver.takePersistableUriPermission(uri, FOLDER_ACCESS)
            val previous = autoBackups.state.value.folder
            autoBackups.choose(uri.toString())
            if (previous != null && previous != uri.toString()) release(previous)
            onSchedule(true)
            copy(force = false)
        }
    }

    return AutoBackupActions(
        state, busy,
        chooseFolder = { if (!busy) picker.launch(null) },
        copyNow = { if (!busy) perform { copy(force = true) } },
        disable = {
            if (!busy) perform {
                val folder = autoBackups.state.value.folder
                autoBackups.disable()
                onSchedule(false)
                folder?.let(::release)
            }
        },
    )
}

@Composable
internal fun AutoBackupPanel(actions: AutoBackupActions, enabled: Boolean) {
    val text = uiStrings()
    val state = actions.state
    Panel {
        Text(text(Strings.string.auto_backup_title), style = MaterialTheme.typography.titleMedium)
        Text(text(Strings.string.auto_backup_hint), style = MaterialTheme.typography.bodyMedium)
        val folder = state.folder
        if (folder == null) {
            Button(onClick = actions.chooseFolder, enabled = enabled) {
                Text(text(Strings.string.auto_backup_choose))
            }
        } else {
            val name = Uri.parse(folder).lastPathSegment?.substringAfterLast(':').orEmpty()
            if (name.isNotBlank()) Text(text(Strings.string.auto_backup_folder, name))
            val date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(text.locale)
            Text(state.lastBackupAt?.let { text(Strings.string.auto_backup_last, it.format(date)) }
                ?: text(Strings.string.auto_backup_none))
            state.error?.let {
                Text(text(when (it) {
                    AutoBackupError.FOLDER_UNAVAILABLE -> Strings.string.auto_backup_folder_failed
                    AutoBackupError.WRITE_FAILED -> Strings.string.auto_backup_write_failed
                }), color = MaterialTheme.colorScheme.error)
            }
            Button(onClick = actions.copyNow, enabled = enabled) { Text(text(Strings.string.auto_backup_now)) }
            OutlinedButton(onClick = actions.chooseFolder, enabled = enabled) {
                Text(text(Strings.string.auto_backup_change))
            }
            TextButton(onClick = actions.disable, enabled = enabled) { Text(text(Strings.string.auto_backup_disable)) }
        }
    }
}
