package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.repository.AutoBackupError
import com.saldoclaro.domain.repository.AutoBackupException
import com.saldoclaro.domain.repository.AutoBackupState
import com.saldoclaro.domain.repository.AutoBackupStore
import com.saldoclaro.domain.repository.BackupFolder
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val AUTO_BACKUPS_KEPT = 7
/** Largest backup that can be imported. */
const val MAX_BACKUP_BYTES = 32 * 1024 * 1024

enum class AutoBackupResult { SAVED, UNCHANGED, NO_DATA, DISABLED, FAILED }

/** One instance per process: its lock keeps the scheduled job and the user from working on the folder at once. */
class AutoBackupUseCases(
    private val backups: BackupUseCases,
    private val store: AutoBackupStore,
    private val folders: (String) -> BackupFolder,
    private val prefix: () -> String,
) {
    private val mutex = Mutex()
    val state get() = store.state

    suspend fun choose(folder: String) = mutex.withLock { store.update(AutoBackupState(folder)) }

    /** Keeps the files already saved. */
    suspend fun disable() = mutex.withLock { store.update(AutoBackupState()) }

    /**
     * Saves a new copy if the data changed, at most once a day; [force] saves it regardless. Older copies are removed
     * only after the new one is safely written.
     */
    suspend fun run(now: LocalDateTime, force: Boolean = false): AutoBackupResult = mutex.withLock {
        // Encoding and checking a long history is slow; the callers are on the main thread.
        withContext(Dispatchers.Default) { save(now, force) }
    }

    private suspend fun save(now: LocalDateTime, force: Boolean): AutoBackupResult {
        val current = store.state.value
        val folder = current.folder ?: return AutoBackupResult.DISABLED
        return try {
            val data = backups.snapshot()
            // A freshly installed app must not rotate good copies away.
            if (data.accounts.isEmpty()) return AutoBackupResult.NO_DATA
            val target = folders(folder)
            val own = ownNames()
            // Listing also reveals a lost folder when there is nothing new to save.
            val hasCopy = target.list().any(own::matches)
            if (!force && hasCopy && current.error == null && current.lastBackupAt?.toLocalDate() == now.toLocalDate()) {
                return AutoBackupResult.UNCHANGED
            }
            val content = backups.encode(data)
            val fingerprint = sha256(content)
            if (!force && hasCopy && fingerprint == current.fingerprint) {
                store.update(current.copy(error = null))
                return AutoBackupResult.UNCHANGED
            }
            // A copy that could not be imported must never replace one that can.
            if (content.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
                throw AutoBackupException(AutoBackupError.WRITE_FAILED)
            }
            backups.decode(content)
            val name = "${prefix()}-auto-${now.format(STAMP)}.json"
            // A stopped job must not leave a finished copy unrecorded.
            withContext(NonCancellable) {
                target.write(name, content)
                store.update(current.copy(lastBackupAt = now, fingerprint = fingerprint, error = null))
            }
            rotate(target, own, name)
            AutoBackupResult.SAVED
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: AutoBackupException) {
            store.update(current.copy(error = failure.error))
            AutoBackupResult.FAILED
        } catch (_: Exception) {
            store.update(current.copy(error = AutoBackupError.WRITE_FAILED))
            AutoBackupResult.FAILED
        }
    }

    /** Only the exact names this app generates; anything else in the folder belongs to the user. */
    private fun ownNames() = Regex("${Regex.escape(prefix())}-auto-[0-9]{8}-[0-9]{6}\\.json")

    /** The copy just written is always kept, even if the phone's clock makes it look old. */
    private suspend fun rotate(target: BackupFolder, own: Regex, written: String) {
        try {
            target.list().filter { it != written && own.matches(it) }.sortedDescending()
                .drop(AUTO_BACKUPS_KEPT - 1).forEach { target.delete(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The new copy is saved; the extra ones are retried after the next one.
        }
    }

    private fun sha256(content: String): String = MessageDigest.getInstance("SHA-256")
        .digest(content.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private companion object {
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
    }
}
