package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.security.PasswordPolicy
import com.impactflowlabs.cardkeeper.security.PasswordTier
import com.impactflowlabs.cardkeeper.ui.components.HardenedPasswordField
import com.impactflowlabs.cardkeeper.ui.components.PasswordStrengthMeter

internal fun formatAboutRowVersion(appVersion: String?): String =
    appVersion?.trim()?.takeIf { it.isNotEmpty() }?.let { "v$it" } ?: "Version —"

internal fun formatAboutDialogVersion(appVersion: String?): String =
    appVersion?.trim()?.takeIf { it.isNotEmpty() }?.let { "Version $it" } ?: "Version —"

@Composable
fun AboutDialog(
    appVersion: String,
    onDismiss: () -> Unit,
    onOpenCompanyWebsite: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About Kards") },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text("Kards: Secure Vault for your Cards and Documents.")
                Text("Developed by Impact Flow Labs LLC.")
                Text(formatAboutDialogVersion(appVersion))
                Text("All your data is encrypted with AES-256 GCM using your biometric-secured master key.")
                onOpenCompanyWebsite?.let { openWebsite ->
                    TextButton(onClick = openWebsite) {
                        Text("Visit impactflowlabs.com")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

@Composable
fun PasswordDialog(
    isExport: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    externalError: String? = null
) {
    val password = remember { mutableStateOf("") }
    val confirmPassword = remember { mutableStateOf("") }
    val showPassword = remember { mutableStateOf(false) }
    val error = remember { mutableStateOf<String?>(null) }
    val validation = remember(password.value) {
        PasswordPolicy.validate(password.value, PasswordTier.BACKUP)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isExport) "Set Backup Password" else "Enter Backup Password") },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isExport)
                        "Enter a password to encrypt your backup archive."
                    else
                        "Enter the password to decrypt the backup file."
                )
                Spacer(modifier = Modifier.height(4.dp))
                val textFieldColors = settingsTextFieldColors()
                HardenedPasswordField(
                    value = password.value,
                    onValueChange = {
                        password.value = it
                        error.value = null
                    },
                    label = "Password",
                    showPassword = showPassword.value,
                    onToggleVisibility = { showPassword.value = !showPassword.value },
                    colors = textFieldColors
                )
                if (isExport && password.value.isNotEmpty()) {
                    PasswordStrengthMeter(
                        strength = validation.strength,
                        hint = if (!validation.isValid) validation.errorMessage else null
                    )
                }
                if (isExport) {
                    HardenedPasswordField(
                        value = confirmPassword.value,
                        onValueChange = {
                            confirmPassword.value = it
                            error.value = null
                        },
                        label = "Confirm Password",
                        showPassword = showPassword.value,
                        colors = textFieldColors
                    )
                }
                (error.value ?: externalError)?.let {
                    Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (isExport) {
                        val check = PasswordPolicy.validateConfirmation(
                            password.value,
                            confirmPassword.value,
                            PasswordTier.BACKUP
                        )
                        if (!check.isValid) {
                            error.value = check.errorMessage
                            return@TextButton
                        }
                    } else if (password.value.isEmpty()) {
                        error.value = "Password cannot be empty"
                        return@TextButton
                    }
                    onConfirm(password.value)
                }
            ) {
                Text(if (isExport) "Backup" else "Restore")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * High-contrast colors for outlined text fields inside Settings cards and dialogs,
 * compensating for hairline theme `outline` colors in light and dark modes.
 */
@Composable
fun settingsTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    errorBorderColor = MaterialTheme.colorScheme.error,
    errorLabelColor = MaterialTheme.colorScheme.error
)
