package com.kishan.trackeasy.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

/**
 * Standardized haptic feedback utility for TrackEasy.
 * Provides light, medium, and heavy tactile feedback for user interactions.
 */
class TrackEasyHaptics(private val view: View, private val hapticFeedback: HapticFeedback) {

    /** Light haptic — use for taps, toggles, selections */
    fun tick() {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    /** Standard click haptic — use for button presses, navigation */
    fun click() {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** Heavy haptic — use for destructive actions, confirmations */
    fun heavyClick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    /** Error haptic — use for validation failures, error states */
    fun error() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }
}

/**
 * Remember a [TrackEasyHaptics] instance scoped to the current composition.
 */
@Composable
fun rememberHaptics(): TrackEasyHaptics {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    return remember(view, haptic) { TrackEasyHaptics(view, haptic) }
}
