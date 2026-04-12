package com.kishan.trackeasy.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Indication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

// Single-use debounced click handler — prevents double-tap
@Composable
fun rememberDebouncedClick(
    debounceMs: Long = 500L,
    onClick: () -> Unit
): () -> Unit {
    var lastClickTime by remember { mutableStateOf(0L) }
    return remember(onClick) {
        {
            val now = System.currentTimeMillis()
            if (now - lastClickTime > debounceMs) {
                lastClickTime = now
                onClick()
            }
        }
    }
}

// Simple Modifier extension
fun Modifier.debouncedClickable(
    debounceMs: Long = 500L,
    onClick: () -> Unit
): Modifier = composed {
    val debouncedClick = rememberDebouncedClick(debounceMs, onClick)
    this.clickable(onClick = debouncedClick)
}

// Advanced Modifier extension with interaction source
fun Modifier.debouncedClickable(
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    debounceMs: Long = 500L,
    onClick: () -> Unit
): Modifier = composed {
    val debouncedClick = rememberDebouncedClick(debounceMs, onClick)
    this.clickable(
        interactionSource = interactionSource,
        indication = indication,
        onClick = debouncedClick
    )
}
