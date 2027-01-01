package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.*
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupUseCasesTest {
    private class Folder : BackupFolder {
        val files = linkedMapOf<String, String>()
        var listError: AutoBackupError? = null
        var writeError: AutoBackupError? = null
        var failDelete = false

        override suspend fun list(): List<String> {
            listError?.let { throw AutoBackupException(it) }
            return files.keys.toList()
        }

        override suspend fun write(name: String, content: String) {
            writeError?.let { throw AutoBackupException(it) }
            check(name !in files)
            files[name] = content
        }

        override suspend fun delete(name: String) {
            if (failDelete) throw AutoBackupException(AutoBackupError.FOLDER_UNAVAILABLE)
            files.remove(name)
        }
    }

    private class Store : AutoBackupStore {
        override val state = MutableStateFlow(AutoBackupState())
        override fun update(value: AutoBackupState) {
            state.value = value
        }
    }

    private class Codec : BackupCodec {
        var broken = false
        var oversized = false
        override fun encode(data: FinanceSnapshot) =
            if (oversized) "x".repeat(MAX_BACKUP_BYTES + 1) else data.accounts.joinToString { it.name }
        override fun decode(content: String): FinanceSnapshot {
            require(!broken)
            return FinanceSnapshot()
        }
    }

    private val folder = Folder()
    private val store = Store()
    private val codec = Codec()
    private val finance = FinanceUseCases(FakeFinanceStore(), codec)
    private val autoBackups = AutoBackupUseCases(finance.backups, store, { folder }, { "App" })
    private val start = LocalDateTime.of(2026, 3, 1, 8, 30)

    private fun account(name: String) =
        Account(name = name, type = AccountType.BANK, currency = CurrencyCode.COP, openingMinor = 0)

    private suspend fun setUp() {
        finance.accounts.save(account("A"))
        autoBackups.choose("tree")
    }

    private fun copy(day: Int) = "App-auto-202603%02d-083000.json".format(day)

    /** Days 1 to 8, with different data each day. */
    private suspend fun eightDays() = (0L..7L).forEach {
        finance.accounts.save(account("N$it"))
        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.plusDays(it)))
    }

    @Test
    fun savesOnlyWhenTheDataChangesAndAtMostOnceADay() = runBlocking {
        setUp()
        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start))
        assertEquals(AutoBackupResult.UNCHANGED, autoBackups.run(start.plusDays(1)))

        finance.accounts.save(account("B"))
        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.plusDays(2)))
        finance.accounts.save(account("C"))
        assertEquals(AutoBackupResult.UNCHANGED, autoBackups.run(start.plusDays(2).plusHours(5)))
        assertEquals(listOf(copy(1), copy(3)), folder.files.keys.toList())
        assertEquals(start.plusDays(2), store.state.value.lastBackupAt)
    }

    @Test
    fun forceSavesEvenWithoutChangesAndADeletedCopyIsReplaced() = runBlocking {
        setUp()
        autoBackups.run(start)
        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.plusSeconds(1), force = true))

        folder.files.clear()
        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.plusDays(1)))
    }

    @Test
    fun keepsTheSevenNewestAndNeverTouchesOtherFiles() = runBlocking {
        setUp()
        val foreign = listOf(
            "notes.txt", "App-auto-20200101-000000 (1).json", "App-auto-20200101-000000.json.bak",
            "Other-auto-20200101-000000.json", "AppX-auto-20200101-000000.json", "App-respaldo-2020-01-01.json",
            "xApp-auto-20200101-000000.json",
        )
        foreign.forEach { folder.files[it] = "user" }

        eightDays()

        assertEquals(foreign + (2..8).map(::copy), folder.files.keys.toList())
    }

    @Test
    fun theNewCopySurvivesRotationWhenTheClockWentBack() = runBlocking {
        setUp()
        eightDays()
        finance.accounts.save(account("Z"))

        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.minusYears(1)))

        assertTrue("App-auto-20250301-083000.json" in folder.files)
        assertEquals(AUTO_BACKUPS_KEPT, folder.files.size)
    }

    @Test
    fun aFailedCopyDeletesNothing() = runBlocking {
        setUp()
        eightDays()
        val saved = folder.files.toMap()
        val last = store.state.value.lastBackupAt
        finance.accounts.save(account("Z"))

        folder.writeError = AutoBackupError.WRITE_FAILED
        assertEquals(AutoBackupResult.FAILED, autoBackups.run(start.plusDays(20)))
        assertEquals(saved, folder.files)
        assertEquals(AutoBackupError.WRITE_FAILED, store.state.value.error)
        assertEquals(last, store.state.value.lastBackupAt)

        folder.writeError = null
        codec.broken = true
        assertEquals(AutoBackupResult.FAILED, autoBackups.run(start.plusDays(21)))
        assertEquals(saved, folder.files)

        codec.broken = false
        // Too large to be imported again.
        codec.oversized = true
        assertEquals(AutoBackupResult.FAILED, autoBackups.run(start.plusDays(21)))
        assertEquals(saved, folder.files)

        codec.oversized = false
        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.plusDays(22)))
        assertEquals(null, store.state.value.error)
    }

    @Test
    fun aLostFolderIsReportedAndChoosingAnotherClearsIt() = runBlocking {
        setUp()
        autoBackups.run(start)
        folder.listError = AutoBackupError.FOLDER_UNAVAILABLE

        assertEquals(AutoBackupResult.FAILED, autoBackups.run(start.plusDays(1)))
        assertEquals(AutoBackupError.FOLDER_UNAVAILABLE, store.state.value.error)

        folder.listError = null
        autoBackups.choose("other")
        assertEquals(AutoBackupState("other"), store.state.value)
    }

    @Test
    fun failingToRemoveOldCopiesStillCountsAsSaved() = runBlocking {
        setUp()
        eightDays()
        folder.failDelete = true

        assertEquals(AutoBackupResult.SAVED, autoBackups.run(start.plusDays(30), force = true))
        assertEquals(AUTO_BACKUPS_KEPT + 1, folder.files.size)
        assertEquals(null, store.state.value.error)
    }

    @Test
    fun doesNothingWithoutAccountsOrFolder() = runBlocking {
        assertEquals(AutoBackupResult.DISABLED, autoBackups.run(start, force = true))

        autoBackups.choose("tree")
        folder.files[copy(1)] = "good"
        assertEquals(AutoBackupResult.NO_DATA, autoBackups.run(start, force = true))
        assertEquals(mapOf(copy(1) to "good"), folder.files)

        autoBackups.disable()
        assertEquals(mapOf(copy(1) to "good"), folder.files)
        assertEquals(AutoBackupState(), store.state.value)
    }
}
