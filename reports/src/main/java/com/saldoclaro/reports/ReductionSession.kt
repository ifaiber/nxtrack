package com.saldoclaro.reports

import androidx.compose.runtime.mutableStateMapOf
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.DateWindow
import com.saldoclaro.domain.rules.ReductionAdvice
import com.saldoclaro.domain.rules.ReductionSummary
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface ReductionResult {
    data class Success(val advice: List<ReductionAdvice>) : ReductionResult
    data class Failure(val message: Int) : ReductionResult
}

internal data class ReductionKey(val period: DateWindow, val currency: CurrencyCode, val language: String)

internal data class ReductionEntry(
    val summary: ReductionSummary,
    val result: ReductionResult? = null,
    val loading: Boolean = true,
)

class ReductionSession(
    private val scope: CoroutineScope,
    private val analyze: suspend (ReductionSummary, String) -> ReductionResult,
) {
    private val entries = mutableStateMapOf<ReductionKey, ReductionEntry>()
    private val completed = linkedSetOf<ReductionKey>()

    internal operator fun get(key: ReductionKey): ReductionEntry? = entries[key]

    internal fun load(key: ReductionKey, summary: ReductionSummary, refresh: Boolean = false) {
        val previous = entries[key]
        if (previous?.loading == true || previous != null && !refresh) return
        entries[key] = ReductionEntry(summary)
        scope.launch {
            try {
                val result = try {
                    analyze(summary, key.language)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ReductionResult.Failure(Strings.string.assistant_unavailable)
                }
                entries[key] = ReductionEntry(summary, result, loading = false)
                completed.remove(key)
                completed.add(key)
                while (completed.size > 16) {
                    val oldest = completed.first()
                    completed.remove(oldest)
                    if (entries[oldest]?.loading == false) entries.remove(oldest)
                }
            } catch (cancelled: CancellationException) {
                if (previous == null) entries.remove(key) else entries[key] = previous
                throw cancelled
            }
        }
    }
}
