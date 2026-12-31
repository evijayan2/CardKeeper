package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.ui.theme.CardNumberTextStyle
import com.impactflowlabs.cardkeeper.ui.theme.LightInkPrimary
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_copy_field
import kards.shared.generated.resources.home_hide_field
import kards.shared.generated.resources.home_reveal_field
import org.jetbrains.compose.resources.stringResource

/**
 * Masks sensitive numbers by default while preserving the last 4 characters for long values
 * (e.g. `"4111222233334444"` -> `"•••• •••• •••• 4444"`). Short secrets (<= 4 chars) are
 * masked completely (`"123"` -> `"•••"`). Blank values return `""`.
 */
fun formatMaskedValue(value: String): String {
    val cleaned = value.filterNot { it.isWhitespace() }
    if (cleaned.isEmpty()) return ""
    if (cleaned.length <= 4) return "•".repeat(cleaned.length)

    val lastFour = cleaned.takeLast(4)
    val maskedPrefix = "•".repeat(cleaned.length - 4)
        .chunked(4)
        .joinToString(" ")
    return "$maskedPrefix $lastFour"
}

/**
 * Selects high-contrast foreground ink (`#0F172A` or `#FFFFFF`) from [background] luminance.
 * Falls back to `#0F172A` when [background] is unset or transparent.
 */
fun selectContrastInk(background: Color): Color {
    if (background == Color.Unspecified || background.alpha < 0.1f) {
        return LightInkPrimary
    }
    return if (background.luminance() > 0.5f) LightInkPrimary else Color.White
}

/**
 * Displays a sensitive value masked by default with per-field Reveal/Hide and raw-value Copy
 * actions in a sunken container.
 */
@Composable
fun MaskedFieldRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    displayFormatter: (String) -> String = { it },
    onCopy: ((String) -> Unit)? = null
) {
    var revealed by remember(value) { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { revealed = false }
    }

    val displayedText = if (revealed) displayFormatter(value) else formatMaskedValue(value)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayedText,
                style = CardNumberTextStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { revealed = !revealed },
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (revealed) {
                        stringResource(Res.string.home_hide_field, label)
                    } else {
                        stringResource(Res.string.home_reveal_field, label)
                    },
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (onCopy != null) {
                IconButton(
                    onClick = { onCopy(value) },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(Res.string.home_copy_field, label),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
