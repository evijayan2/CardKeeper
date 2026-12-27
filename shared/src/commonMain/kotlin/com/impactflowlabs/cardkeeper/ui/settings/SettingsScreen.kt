package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import com.impactflowlabs.cardkeeper.monetization.EntitlementState
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.security.PasswordPolicy
import com.impactflowlabs.cardkeeper.security.PasswordTier
import com.impactflowlabs.cardkeeper.ui.components.HardenedPasswordField
import com.impactflowlabs.cardkeeper.ui.components.PasswordStrengthMeter
import com.impactflowlabs.cardkeeper.ui.export.ExportRegionOption
import com.impactflowlabs.cardkeeper.ui.export.RegionExportPickerDialog
import com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navigateBack: () -> Unit,
    viewModel: SettingsViewModel,
    appVersion: String = "",
    onNotificationToggle: ((Boolean) -> Unit)? = null,
    onExport: ((String) -> Unit)? = null,
    onImport: ((String) -> Unit)? = null,
    onPickImportFile: (() -> Unit)? = null,
    onOpenExpirations: (() -> Unit)? = null,
    onOpenRegionPacks: (() -> Unit)? = null,
    onOpenFallbackPassword: (() -> Unit)? = null,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
    onOpenLicenses: (() -> Unit)? = null,
    onOpenCompanyWebsite: (() -> Unit)? = null,
    proState: EntitlementState? = null,
    onBuyPro: (() -> Unit)? = null,
    onRestorePurchases: (() -> Unit)? = null,
    isProUser: Boolean = false,
    exportRegions: List<ExportRegionOption> = emptyList(),
    onExportSelectedRegions: ((String, Set<String>) -> Unit)? = null,
    onRequestProUpgrade: ((ProTrigger) -> Unit)? = null
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val dateFormat by viewModel.dateFormat.collectAsState()

    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val reminder1Days by viewModel.reminder1Days.collectAsState()
    val reminder2Days by viewModel.reminder2Days.collectAsState()
    val reminder3Days by viewModel.reminder3Days.collectAsState()
    val autoLockTimeout by viewModel.autoLockTimeout.collectAsState()
    val scrollState = rememberScrollState()

    val showPasswordDialog = remember { mutableStateOf(false) }
    val isExportOperation = remember { mutableStateOf(true) }
    val showAboutDialog = remember { mutableStateOf(false) }
    val showRegionExportDialog = remember { mutableStateOf(false) }
    val pendingRegionExport = remember { mutableStateOf<Set<String>?>(null) }

    if (showAboutDialog.value) {
        AboutDialog(
            appVersion = appVersion,
            onDismiss = { showAboutDialog.value = false },
            onOpenCompanyWebsite = onOpenCompanyWebsite
        )
    }

    if (showRegionExportDialog.value && exportRegions.isNotEmpty()) {
        RegionExportPickerDialog(
            regions = exportRegions,
            isProUser = isProUser,
            onDismiss = { showRegionExportDialog.value = false },
            onRequestProUpgrade = {
                showRegionExportDialog.value = false
                onRequestProUpgrade?.invoke(ProTrigger.MULTI_REGION_EXPORT)
            },
            onConfirm = { selected ->
                showRegionExportDialog.value = false
                if (!EntitlementPolicy.canExportRegions(isProUser, selected)) {
                    onRequestProUpgrade?.invoke(ProTrigger.MULTI_REGION_EXPORT)
                } else {
                    pendingRegionExport.value = selected
                }
            }
        )
    }

    pendingRegionExport.value?.let { selectedPackIds ->
        PasswordDialog(
            isExport = true,
            onDismiss = { pendingRegionExport.value = null },
            onConfirm = { password ->
                pendingRegionExport.value = null
                onExportSelectedRegions?.invoke(password, selectedPackIds)
            }
        )
    }

    if (showPasswordDialog.value) {
        PasswordDialog(
            isExport = isExportOperation.value,
            onDismiss = { showPasswordDialog.value = false },
            onConfirm = { password ->
                showPasswordDialog.value = false
                if (isExportOperation.value) {
                     onExport?.invoke(password)
                } else {
                     onImport?.invoke(password)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Expirations Dashboard Button Section
            if (onOpenExpirations != null) {
                SettingsSection(title = "Expirations & renewals") {
                    Text(
                        "Review documents that are expiring or need renewal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenExpirations,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("View dashboard", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Kards Pro Section (KARDS-303). Billing stays in :app; this renders state only.
            if (proState != null) {
                KardsProSection(
                    proState = proState,
                    onBuyPro = onBuyPro,
                    onRestorePurchases = onRestorePurchases
                )
            }

            // Appearance Section
            SettingsSection(title = "Appearance") {
                Text("Theme", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                ThemeOption(
                    selected = themeMode == "SYSTEM",
                    onClick = { viewModel.selectTheme("SYSTEM") },
                    text = "System Default"
                )
                ThemeOption(
                    selected = themeMode == "LIGHT",
                    onClick = { viewModel.selectTheme("LIGHT") },
                    text = "Light"
                )
                ThemeOption(
                    selected = themeMode == "DARK",
                    onClick = { viewModel.selectTheme("DARK") },
                    text = "Dark"
                )
            }

            // Security & Auto-Lock Section
            SettingsSection(title = "Security & Auto-Lock") {
                Text("Auto-Lock timeout", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                AutoLockOption(
                    selected = autoLockTimeout == 0,
                    onClick = { viewModel.updateAutoLockTimeout(0) },
                    text = "Immediately (on background)"
                )
                AutoLockOption(
                    selected = autoLockTimeout == 1,
                    onClick = { viewModel.updateAutoLockTimeout(1) },
                    text = "1 Minute"
                )
                AutoLockOption(
                    selected = autoLockTimeout == 5,
                    onClick = { viewModel.updateAutoLockTimeout(5) },
                    text = "5 Minutes"
                )
                AutoLockOption(
                    selected = autoLockTimeout == 15,
                    onClick = { viewModel.updateAutoLockTimeout(15) },
                    text = "15 Minutes"
                )
                AutoLockOption(
                    selected = autoLockTimeout == -1,
                    onClick = { viewModel.updateAutoLockTimeout(-1) },
                    text = "Never"
                )
                if (onOpenFallbackPassword != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onOpenFallbackPassword,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Fallback Master Password")
                    }
                }
                if (onOpenRegionPacks != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenRegionPacks,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Region Packs & Health")
                    }
                }
            }

            // General Section
            SettingsSection(title = "General") {
                Text("Date format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                DateFormatOption(
                    selected = dateFormat == "DEFAULT",
                    onClick = { viewModel.selectDateFormat("DEFAULT") },
                    text = "App Decides (Country Spec.)"
                )
                DateFormatOption(
                    selected = dateFormat == "SYSTEM",
                    onClick = { viewModel.selectDateFormat("SYSTEM") },
                    text = "System Default"
                )
                DateFormatOption(
                    selected = dateFormat == "CUSTOM",
                    onClick = { viewModel.selectDateFormat("CUSTOM") },
                    text = "Custom (DD/MM/YYYY)"
                )
            }

            // Notifications Section
            SettingsSection(title = "Notifications") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Item Expiration",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Get notified when items are expiring",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { 
                            if (onNotificationToggle != null) {
                                onNotificationToggle(it)
                            } else {
                                viewModel.toggleNotifications(it)
                            }
                        }
                    )
                }
                
                if (notificationsEnabled) {
                     Spacer(modifier = Modifier.height(16.dp))
                     Text("Reminder schedule (days before)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                     Spacer(modifier = Modifier.height(8.dp))
                     val textFieldColors = settingsTextFieldColors()
                     Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                         OutlinedTextField(
                             value = reminder1Days.toString(),
                             onValueChange = { viewModel.updateReminder1Days(it) },
                             label = { Text("1st") },
                             modifier = Modifier.weight(1f),
                             keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                             singleLine = true,
                             colors = textFieldColors
                         )
                         OutlinedTextField(
                             value = reminder2Days.toString(),
                             onValueChange = { viewModel.updateReminder2Days(it) },
                             label = { Text("2nd") },
                             modifier = Modifier.weight(1f),
                             keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                             singleLine = true,
                             colors = textFieldColors
                         )
                         OutlinedTextField(
                             value = reminder3Days.toString(),
                             onValueChange = { viewModel.updateReminder3Days(it) },
                             label = { Text("3rd") },
                             modifier = Modifier.weight(1f),
                             keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                             singleLine = true,
                             colors = textFieldColors
                         )
                     }
                }
            }

            // Data & Backup Section
            SettingsSection(title = "Data & Backup") {
                Button(
                    onClick = {
                        isExportOperation.value = true
                        showPasswordDialog.value = true
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Export Encrypted Backup")
                }
                if (onExportSelectedRegions != null && exportRegions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showRegionExportDialog.value = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Export Selected Regions (.kards)")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (onPickImportFile != null) {
                            onPickImportFile()
                        } else {
                            isExportOperation.value = false
                            showPasswordDialog.value = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Import & Restore Backup")
                }
            }

            // About Section
            SettingsSection(title = "About") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAboutDialog.value = true }
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Version", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = appVersion.ifEmpty { "1.0.0" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LegalRow(text = "Privacy Policy", onClick = onOpenPrivacy)
                LegalRow(text = "Terms of Use", onClick = onOpenTerms)
                LegalRow(text = "Third-Party Notices", onClick = onOpenLicenses)
            }
        }
    }
}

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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kards: Secure Vault for your Cards and Documents.")
                Text("Developed by Impact Flow Labs LLC.")
                Text("Version: ${appVersion.ifEmpty { "1.0.0" }}")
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun KardsProSection(
    proState: EntitlementState,
    onBuyPro: (() -> Unit)?,
    onRestorePurchases: (() -> Unit)?
) {
    SettingsSection(title = "Kards Pro") {
        if (proState.isPro) {
            Text(
                text = "Pro is active on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        } else {
            if (proState.isPending) {
                Text(
                    text = "Payment pending — Pro will unlock automatically once Google Play confirms.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Text(
                    text = "Free includes 10 cards, global plus 1 region pack, and basic PDF export. " +
                        "Pro unlocks every feature with a one-time purchase.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            val priceLine = when {
                proState.priceText != null ->
                    "One-time purchase · ${proState.priceText}"
                proState.storeAvailable == false -> "Store unavailable"
                proState.storeAvailable == null -> "Checking Google Play…"
                else -> "Price unavailable right now"
            }
            Text(
                text = priceLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (proState.storeAvailable == false && proState.priceText != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Store unavailable. Buying is disabled until Google Play is reachable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        proState.message?.let { status ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!proState.isPro) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { onBuyPro?.invoke() },
                enabled = proState.canBuy && !proState.isBusy && onBuyPro != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (proState.isBusy) "Please wait…" else "Unlock Pro")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = { onRestorePurchases?.invoke() },
            enabled = onRestorePurchases != null && !proState.isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Restore Purchases")
        }
    }
}

@Composable
private fun LegalRow(text: String, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun ThemeOption(selected: Boolean, onClick: () -> Unit, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun AutoLockOption(selected: Boolean, onClick: () -> Unit, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun DateFormatOption(selected: Boolean, onClick: () -> Unit, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}
