package com.saldoclaro.domain.repository

import java.time.LocalDateTime
import kotlinx.coroutines.flow.StateFlow

enum class AutoBackupError { FOLDER_UNAVAILABLE, WRITE_FAILED }

class AutoBackupException(val error: AutoBackupError, cause: Throwable? = null) : Exception(error.name, cause)

/** The folder the user chose for automatic copies. Failures throw [AutoBackupException]. */
interface BackupFolder {
    suspend fun list(): List<String>

    /** Creates a new file, never replacing one, and returns only once its content is confirmed. */
    suspend fun write(name: String, content: String)
    suspend fun delete(name: String)
}

/** A null [folder] means automatic copies are off. */
data class AutoBackupState(
    val folder: String? = null,
    val lastBackupAt: LocalDateTime? = null,
    val fingerprint: String? = null,
    val error: AutoBackupError? = null,
)

interface AutoBackupStore {
    val state: StateFlow<AutoBackupState>
    fun update(value: AutoBackupState)
}
