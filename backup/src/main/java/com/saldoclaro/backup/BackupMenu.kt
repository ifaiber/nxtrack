package com.saldoclaro.backup

import com.saldoclaro.domain.usecase.AutoBackupUseCases
import com.saldoclaro.domain.usecase.BackupUseCases
import com.saldoclaro.domain.usecase.MAX_BACKUP_BYTES
import com.saldoclaro.domain.rules.MovementCsvLabels
import com.saldoclaro.domain.rules.movementsCsv
import com.saldoclaro.ui.label
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.UiStrings
import com.saldoclaro.ui.errorMessage

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.ui.FormHeader
import com.saldoclaro.ui.Page
import com.saldoclaro.ui.Panel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate


/** A file problem whose message is already localized. */
private class BackupFileException(message: String) : Exception(message)

@Composable
fun BackupMenu(backups: BackupUseCases, onStatus: (String) -> Unit) {
    val text = uiStrings()
    var expanded by remember { mutableStateOf(false) }
    BackupActions(backups, onStatus) { busy, open, export ->
        Box {
            IconButton(onClick = { expanded = true }, enabled = !busy) {
                Icon(painterResource(Strings.drawable.ic_backup_cloud),
                    contentDescription = text(Strings.string.copy_importar_o_exportar_respaldo))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text(text(Strings.string.copy_importar_respaldo)) }, onClick = {
                    expanded = false
                    open()
                })
                DropdownMenuItem(text = { Text(text(Strings.string.copy_exportar_respaldo)) }, onClick = {
                    expanded = false
                    export()
                })
            }
        }
    }
}

@Composable
fun BackupScreen(
    backups: BackupUseCases, autoBackups: AutoBackupUseCases, onSchedule: (enabled: Boolean) -> Unit,
    onBack: () -> Unit, onStatus: (String) -> Unit,
) {
    val text = uiStrings()
    val csv = rememberCsvExport(backups, onStatus)
    val automatic = rememberAutoBackupActions(autoBackups, onSchedule, onStatus)
    BackupActions(backups, onStatus) { backupBusy, open, export ->
        val busy = backupBusy || csv.busy || automatic.busy
        BackHandler(enabled = busy) {}
        Page(text(Strings.string.settings_backup), onBack = { if (!busy) onBack() }) {
            Panel {
                Text(text(Strings.string.settings_backup_hint), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = export, enabled = !busy) { Text(text(Strings.string.copy_exportar_respaldo)) }
                OutlinedButton(onClick = open, enabled = !busy) { Text(text(Strings.string.copy_importar_respaldo)) }
            }
            Panel {
                Text(text(Strings.string.csv_export_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = csv.open, enabled = !busy) { Text(text(Strings.string.csv_export)) }
            }
            AutoBackupPanel(automatic, enabled = !busy)
        }
    }
}

@Composable
private fun BackupActions(
    backups: BackupUseCases, onStatus: (String) -> Unit,
    content: @Composable (busy: Boolean, open: () -> Unit, export: () -> Unit) -> Unit,
) {
    val text = uiStrings()
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<FinanceSnapshot?>(null) }

    fun runBackupOperation(error: String, operation: suspend () -> Unit) {
        scope.launch {
            busy = true
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: BackupFileException) {
                onStatus(failure.message.orEmpty())
            } catch (invalid: IllegalArgumentException) {
                onStatus(text.errorMessage(invalid, error))
            } catch (_: Exception) {
                onStatus(error)
            } finally {
                busy = false
            }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runBackupOperation(text(Strings.string.copy_no_se_pudo_leer_el_archivo)) {
            pending = withContext(Dispatchers.IO) {
                (resolver.openInputStream(uri)
                    ?: throw BackupFileException(text(Strings.string.copy_no_se_pudo_abrir_el_archivo))).use { stream ->
                    backups.decode(stream.readBackup(text))
                }
            }
        }
    }
    val export = rememberBackupExport(backups, onStatus)

    content(busy || export.busy, { if (!busy && !export.busy) open.launch(arrayOf("*/*")) }, export.open)

    pending?.let { data ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { FormHeader(text(Strings.string.copy_importar_este_respaldo), { pending = null }, backLabel = text(Strings.string.copy_cancelar)) },
            text = {
                Text(text(Strings.string.backup_counts_first, data.accounts.size, data.movements.size) +
                    text(Strings.string.backup_counts_second, data.categories.size, data.budgets.size) +
                    text(Strings.string.copy_al_importar_se_reemplazan_los_datos_actuales_de_saldo_claro_puedes_exportarlos_primero))
            },
            confirmButton = {
                Button(onClick = {
                    pending = null
                    runBackupOperation(text(Strings.string.copy_no_se_pudo_importar_el_respaldo_se_conservaron_tus_datos)) {
                        backups.restore(data)
                        onStatus(text(Strings.string.backup_imported_count, data.movements.size))
                    }
                }) { Text(text(Strings.string.copy_reemplazar_e_importar)) }
            }
        )
    }
}

data class BackupExportAction(val busy: Boolean, val open: () -> Unit)

@Composable
fun rememberBackupExport(backups: BackupUseCases, onStatus: (String) -> Unit): BackupExportAction {
    val text = uiStrings()
    return rememberDocumentExport(
        mimeType = "application/json",
        fileName = { "SaldoClaro-respaldo-${LocalDate.now()}.json" },
        success = text(Strings.string.copy_respaldo_exportado),
        error = text(Strings.string.copy_no_se_pudo_guardar_el_respaldo),
        onStatus = onStatus,
    ) {
        val bytes = backups.encode(backups.snapshot()).toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_BACKUP_BYTES) {
            throw BackupFileException(text(Strings.string.copy_el_respaldo_supera_el_tamano_maximo_de_32_mb))
        }
        bytes
    }
}

@Composable
private fun rememberCsvExport(backups: BackupUseCases, onStatus: (String) -> Unit): BackupExportAction {
    val text = uiStrings()
    return rememberDocumentExport(
        mimeType = "text/csv",
        fileName = { "movimientos-${LocalDate.now()}.csv" },
        success = text(Strings.string.csv_exported),
        error = text(Strings.string.csv_export_error),
        onStatus = onStatus,
    ) {
        val labels = MovementCsvLabels(
            listOf(
                Strings.string.csv_date, Strings.string.csv_time, Strings.string.csv_type, Strings.string.csv_account,
                Strings.string.csv_currency, Strings.string.csv_amount, Strings.string.csv_category,
                Strings.string.csv_subcategory, Strings.string.csv_destination, Strings.string.csv_received_amount,
                Strings.string.csv_received_currency, Strings.string.csv_note, Strings.string.csv_installments,
            ).map { text(it) },
        ) { text.label(it) }
        val decimal = if (text.locale.language == "es") ',' else '.'
        // The byte order mark makes spreadsheets read the file as UTF-8.
        ("\uFEFF" + backups.snapshot().movementsCsv(labels, decimal)).toByteArray(Charsets.UTF_8)
    }
}

/** Asks where to create a file and writes [content] to it, reporting the outcome through [onStatus]. */
@Composable
private fun rememberDocumentExport(
    mimeType: String, fileName: () -> String, success: String, error: String,
    onStatus: (String) -> Unit, content: suspend () -> ByteArray,
): BackupExportAction {
    val text = uiStrings()
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    val bytes = content()
                    (resolver.openOutputStream(uri, "wt")
                        ?: throw BackupFileException(text(Strings.string.copy_no_se_pudo_abrir_el_destino))).use {
                        it.write(bytes)
                    }
                }
                onStatus(success)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: BackupFileException) {
                onStatus(failure.message.orEmpty())
            } catch (invalid: IllegalArgumentException) {
                onStatus(text.errorMessage(invalid, error))
            } catch (_: Exception) {
                onStatus(error)
            } finally {
                busy = false
            }
        }
    }
    return BackupExportAction(busy) { if (!busy) create.launch(fileName()) }
}

private fun InputStream.readBackup(text: UiStrings): String {
    val data = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count == -1) break
        if (data.size() + count > MAX_BACKUP_BYTES) {
            throw BackupFileException(text(Strings.string.copy_el_archivo_supera_el_tamano_maximo_de_32_mb))
        }
        data.write(buffer, 0, count)
    }
    return data.toString(Charsets.UTF_8.name()).removePrefix("\uFEFF")
}
