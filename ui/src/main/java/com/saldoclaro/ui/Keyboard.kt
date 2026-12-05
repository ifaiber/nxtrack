package com.saldoclaro.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

@Composable
fun Modifier.dismissKeyboardOnBackgroundTap(onDismiss: () -> Unit = {}): Modifier {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val backgroundAction = rememberUpdatedState(onDismiss)
    return pointerInput(focus, keyboard) {
        awaitEachGesture {
            // Let fields, buttons and scroll containers handle the gesture first.
            awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Final)
            if (waitForUpOrCancellation(pass = PointerEventPass.Final) != null) {
                focus.clearFocus()
                keyboard?.hide()
                backgroundAction.value()
            }
        }
    }
}
