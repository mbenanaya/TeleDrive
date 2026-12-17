package com.drdisagree.teledrive.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/** Focuses the field once when it first appears, so the keyboard/caret shows without a second tap. */
@Composable
fun Modifier.autoFocus(enabled: Boolean = true): Modifier {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (enabled) runCatching { requester.requestFocus() } }
    return focusRequester(requester)
}
