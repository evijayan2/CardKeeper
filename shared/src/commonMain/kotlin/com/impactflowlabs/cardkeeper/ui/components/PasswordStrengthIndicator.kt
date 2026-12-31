package com.impactflowlabs.cardkeeper.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.security.PasswordStrength
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.set_fair
import kards.shared.generated.resources.set_good
import kards.shared.generated.resources.set_hide_password
import kards.shared.generated.resources.set_show_password
import kards.shared.generated.resources.set_strength
import kards.shared.generated.resources.set_strong
import kards.shared.generated.resources.set_weak
import org.jetbrains.compose.resources.stringResource

/**
 * Shared password input field with visibility toggle and keyboard hardening
 * (`KeyboardType.Password` and `autoCorrectEnabled = false`).
 */
@Composable
fun HardenedPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    showPassword: Boolean,
    modifier: Modifier = Modifier,
    onToggleVisibility: (() -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors()
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false
        ),
        trailingIcon = onToggleVisibility?.let { toggle ->
            {
                IconButton(onClick = toggle, enabled = enabled) {
                    Icon(
                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = stringResource(
                            if (showPassword) Res.string.set_hide_password else Res.string.set_show_password
                        )
                    )
                }
            }
        },
        colors = colors,
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * Displays a compact password strength bar, label, and optional guidance tip.
 */
@Composable
fun PasswordStrengthMeter(
    strength: PasswordStrength,
    modifier: Modifier = Modifier,
    hint: String? = null
) {
    val barColor = when (strength) {
        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
        PasswordStrength.FAIR -> Color(0xFFD97706)
        PasswordStrength.GOOD -> Color(0xFF0284C7)
        PasswordStrength.STRONG -> Color(0xFF16A34A)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(Res.string.set_strength),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    when (strength) {
                        PasswordStrength.WEAK -> Res.string.set_weak
                        PasswordStrength.FAIR -> Res.string.set_fair
                        PasswordStrength.GOOD -> Res.string.set_good
                        PasswordStrength.STRONG -> Res.string.set_strong
                    }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = barColor
            )
        }
        LinearProgressIndicator(
            progress = { strength.progress },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().height(6.dp)
        )
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
