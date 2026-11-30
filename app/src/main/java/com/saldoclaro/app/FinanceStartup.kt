package com.saldoclaro.app

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.core.FinanceRepository
import com.saldoclaro.core.FinanceSnapshot
import com.saldoclaro.core.today
import com.saldoclaro.ui.LogoBackground
import com.saldoclaro.ui.SaldoLogo
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.CancellationException

private sealed interface StartupState {
    data object Loading : StartupState
    data object Failed : StartupState
    data class Ready(val data: FinanceSnapshot) : StartupState
}

@Composable
internal fun FinanceStartup(
    repository: FinanceRepository, background: LogoBackground,
    content: @Composable (FinanceSnapshot) -> Unit
) {
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<StartupState>(StartupState.Loading, repository, attempt) {
        value = StartupState.Loading
        try {
            repository.processRecurrences(today())
            repository.snapshot.collect { value = StartupState.Ready(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("FinanceStartup", "Unable to load the local database", error)
            value = StartupState.Failed
        }
    }

    when (val current = state) {
        is StartupState.Ready -> content(current.data)
        else -> {
            val text = uiStrings()
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SaldoLogo(background, 84.dp)
                Text(text(Strings.string.copy_saldo_claro), style = MaterialTheme.typography.headlineSmall)
                if (current == StartupState.Failed) {
                    Text(text(Strings.string.load_failed))
                    Button(onClick = { attempt++ }) { Text(text(Strings.string.retry)) }
                } else {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(text(Strings.string.loading_data))
                }
            }
        }
    }
}
