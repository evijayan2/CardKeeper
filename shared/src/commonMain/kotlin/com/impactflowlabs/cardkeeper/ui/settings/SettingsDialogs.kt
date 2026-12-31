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
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.set_about_developer
import kards.shared.generated.resources.set_about_encryption
import kards.shared.generated.resources.set_about_kards_title
import kards.shared.generated.resources.set_about_tagline
import kards.shared.generated.resources.set_backup
import kards.shared.generated.resources.set_cancel
import kards.shared.generated.resources.set_confirm_password
import kards.shared.generated.resources.set_enter_backup_password
import kards.shared.generated.resources.set_enter_decrypt_pw
import kards.shared.generated.resources.set_enter_encrypt_pw
import kards.shared.generated.resources.set_ok
import kards.shared.generated.resources.set_password
import kards.shared.generated.resources.set_password_empty
import kards.shared.generated.resources.set_restore
import kards.shared.generated.resources.set_set_backup_password
import kards.shared.generated.resources.set_visit_website
import org.jetbrains.compose.resources.stringResource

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
        title = { Text(stringResource(Res.string.set_about_kards_title)) },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.set_about_tagline))
                Text(stringResource(Res.string.set_about_developer))
                Text(formatAboutDialogVersion(appVersion))
                Text(stringResource(Res.string.set_about_encryption))
                onOpenCompanyWebsite?.let { openWebsite ->
                    TextButton(onClick = openWebsite) {
                        Text(stringResource(Res.string.set_visit_website))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.set_ok))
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
    val passwordEmptyMessage = stringResource(Res.string.set_password_empty)
    val validation = remember(password.value) {
        PasswordPolicy.validate(password.value, PasswordTier.BACKUP)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isExport) Res.string.set_set_backup_password else Res.string.set_enter_backup_password)) },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        if (isExport) Res.string.set_enter_encrypt_pw else Res.string.set_enter_decrypt_pw
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                val textFieldColors = settingsTextFieldColors()
                HardenedPasswordField(
                    value = password.value,
                    onValueChange = {
                        password.value = it
                        error.value = null
                    },
                    label = stringResource(Res.string.set_password),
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
                        label = stringResource(Res.string.set_confirm_password),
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
                        error.value = passwordEmptyMessage
                        return@TextButton
                    }
                    onConfirm(password.value)
                }
            ) {
                Text(stringResource(if (isExport) Res.string.set_backup else Res.string.set_restore))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.set_cancel))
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
