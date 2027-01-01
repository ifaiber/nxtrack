package com.saldoclaro.app

import androidx.compose.runtime.*
import com.saldoclaro.data.assistant.RemoteAssistantProvider
import com.saldoclaro.domain.assistant.AssistantCredentials
import com.saldoclaro.domain.assistant.AssistantService
import com.saldoclaro.domain.model.IconSuggestion

/** Assistant dependencies of the current screen tree, following the selected service. */
internal class AssistantSession(
    val service: AssistantService,
    val credentials: AssistantCredentials,
    val provider: RemoteAssistantProvider,
    val configured: Boolean,
    private val geminiCredentials: AssistantCredentials,
    private val iconProvider: RemoteAssistantProvider,
    val onService: (AssistantService) -> Unit,
    val onConfigured: (Boolean) -> Unit,
) {
    /** Icon suggestions always use Gemini, so they are offered only when its key is saved. */
    fun appearanceSuggester(): (suspend (String) -> List<IconSuggestion>)? =
        if (geminiCredentials.configured()) iconProvider::suggestAppearance else null
}

@Composable
internal fun rememberAssistantSession(container: AppContainer): AssistantSession {
    var service by remember(container) { mutableStateOf(container.assistantServices.selected()) }
    val geminiCredentials = remember(container) { container.credentials(AssistantService.GEMINI) }
    val credentials = remember(container, service) { container.credentials(service) }
    val provider = remember(container, service) { container.assistantProvider(service) }
    val iconProvider = remember(container) { container.assistantProvider(AssistantService.GEMINI) }
    var configured by remember(credentials) { mutableStateOf(credentials.configured()) }
    return AssistantSession(
        service, credentials, provider, configured, geminiCredentials, iconProvider,
        onService = {
            service = it
            container.assistantServices.select(it)
        },
        onConfigured = { configured = it },
    )
}
