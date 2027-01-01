package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

internal fun Movement.hasValidTransferDestination(source: Account, destination: Account?, variable: Boolean = false): Boolean {
    if (isExternalTransfer) {
        return receivedMinor == null && (externalRecipient?.length ?: 0) <= MAX_EXTERNAL_RECIPIENT_LENGTH
    }
    return destination != null && source.id != destination.id && externalRecipient == null &&
        if (variable) receivedMinor == null
        else receivedMinor != null && receivedMinor in 1..MAX_MINOR &&
            (source.currency != destination.currency || amountMinor == receivedMinor)
}
