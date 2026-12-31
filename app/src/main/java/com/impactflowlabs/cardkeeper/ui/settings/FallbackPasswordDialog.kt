package com.impactflowlabs.cardkeeper.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.security.PasswordPolicy
import com.impactflowlabs.cardkeeper.security.PasswordTier
import com.impactflowlabs.cardkeeper.ui.components.HardenedPasswordField
import com.impactflowlabs.cardkeeper.ui.components.PasswordStrengthMeter
import com.impactflowlabs.cardkeeper.util.KeyManager
import kotlinx.coroutines.launch

/**
 * Dialog for configuring or updating the App Fallback Master Password
 * wrapping the vault's 32-byte VMK (independent of `.kards` backup passphrases).
 * Runs PBKDF2 derivation off the main thread.
 */
@Composable
fun FallbackPasswordDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit = onDismiss,
    dismissLabel: String? = null,
    allowOutsideDismiss: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isAlreadyConfigured = remember(context) { KeyManager.hasFallbackPassword(context) }
    val validation = remember(password) {
        PasswordPolicy.validate(password, PasswordTier.FALLBACK_MASTER)
    }

    AlertDialog(
        onDismissRequest = { if (allowOutsideDismiss && !isSaving) onDismiss() },
        title = {
            Text(
                if (isAlreadyConfigured) {
                    stringResource(R.string.ui_update_fallback_password)
                } else {
                    stringResource(R.string.ui_set_fallback_password)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = PasswordPolicy.ZERO_SERVER_WARNING,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val textFieldColors = settingsTextFieldColors()
                HardenedPasswordField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.ui_fallback_password_label),
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    enabled = !isSaving,
                    colors = textFieldColors
                )
                if (password.isNotEmpty()) {
                    PasswordStrengthMeter(
                        strength = validation.strength,
                        hint = if (!validation.isValid) validation.errorMessage else null
                    )
                }
                HardenedPasswordField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.ui_confirm_password),
                    showPassword = showPassword,
                    enabled = !isSaving,
                    colors = textFieldColors
                )
                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val check = PasswordPolicy.validateConfirmation(
                        password,
                        confirmPassword,
                        PasswordTier.FALLBACK_MASTER
                    )
                    if (!check.isValid) {
                        errorMessage = check.errorMessage
                        return@Button
                    }
                    isSaving = true
                    errorMessage = null
                    val candidate = password
                    scope.launch {
                        val result = KeyManager.setupOrUpdateFallbackPasswordAsync(context, candidate)
                        isSaving = false
                        if (result.isValid) {
                            password = ""
                            confirmPassword = ""
                            Toast.makeText(context, context.getString(R.string.ui_fallback_password_saved), Toast.LENGTH_SHORT).show()
                            onSaved()
                        } else {
                            errorMessage = result.errorMessage
                        }
                    }
                }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.ui_save))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text(dismissLabel ?: stringResource(R.string.ui_cancel))
            }
        }
    )
}

/**
 * Dialog shown when Android Keystore invalidation requires unlocking via the
 * App Fallback Master Password. Runs PBKDF2 derivation off the main thread.
 */
@Composable
fun FallbackRecoveryDialog(
    onRecovered: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isRecovering by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.ui_vault_recovery_required)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.fallback_master_password),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HardenedPasswordField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.ui_fallback_master_password_label),
                    showPassword = showPassword,
                    onToggleVisibility = { showPassword = !showPassword },
                    enabled = !isRecovering,
                    colors = settingsTextFieldColors()
                )
                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isRecovering && password.isNotEmpty(),
                onClick = {
                    isRecovering = true
                    errorMessage = null
                    val candidate = password
                    scope.launch {
                        val result = KeyManager.recoverAndRewrapKeystoreAsync(context, candidate)
                        isRecovering = false
                        if (result.isSuccess) {
                            password = ""
                            Toast.makeText(context, context.getString(R.string.ui_vault_recovered), Toast.LENGTH_SHORT).show()
                            onRecovered()
                        } else {
                            errorMessage = result.exceptionOrNull()?.message
                                ?: context.getString(R.string.ui_incorrect_fallback_password)
                        }
                    }
                }
            ) {
                if (isRecovering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.ui_recover_vault))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isRecovering, onClick = onExit) {
                Text(stringResource(R.string.ui_exit))
            }
        }
    )
}
