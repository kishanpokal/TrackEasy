package com.kishan.trackeasy.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Inline validation error message shown below form fields.
 * Appears with a smooth expand animation when [errorMessage] is non-null.
 */
@Composable
fun InlineValidationError(
    errorMessage: String?,
    modifier: Modifier = Modifier,
    errorColor: Color = MaterialTheme.colorScheme.error
) {
    AnimatedVisibility(
        visible = errorMessage != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Validation error",
                tint = errorColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = errorMessage ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = errorColor,
                maxLines = 2
            )
        }
    }
}

/**
 * Validates a currency/amount input string.
 * Returns null if valid, or an error message string if invalid.
 */
fun validateAmount(input: String): String? {
    if (input.isBlank()) return "Amount is required"
    val cleaned = input.replace(",", "")
    val amount = cleaned.toDoubleOrNull() ?: return "Enter a valid number"
    if (amount <= 0) return "Amount must be greater than zero"
    if (amount > 99_99_99_999.0) return "Amount exceeds maximum limit"
    return null
}

/**
 * Validates a text field input.
 * Returns null if valid, or an error message string if invalid.
 */
fun validateRequired(input: String, fieldName: String = "Field"): String? {
    if (input.isBlank()) return "$fieldName is required"
    if (input.length > 100) return "$fieldName is too long"
    return null
}
