package com.saldoclaro.data.preferences

import android.content.Context
import com.saldoclaro.domain.repository.AutoBackupError
import com.saldoclaro.domain.repository.AutoBackupState
import com.saldoclaro.domain.repository.AutoBackupStore
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SharedPreferencesAutoBackupStore(context: Context) : AutoBackupStore {
    private val storage = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(
        AutoBackupState(
            folder = storage.getString("folder", null),
            lastBackupAt = storage.getString("lastBackupAt", null)
                ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
            fingerprint = storage.getString("fingerprint", null),
            error = AutoBackupError.entries.find { it.name == storage.getString("error", null) },
        )
    )
    override val state = current.asStateFlow()

    override fun update(value: AutoBackupState) {
        storage.edit()
            .putString("folder", value.folder)
            .putString("lastBackupAt", value.lastBackupAt?.toString())
            .putString("fingerprint", value.fingerprint)
            .putString("error", value.error?.name)
            .apply()
        current.value = value
    }
}
