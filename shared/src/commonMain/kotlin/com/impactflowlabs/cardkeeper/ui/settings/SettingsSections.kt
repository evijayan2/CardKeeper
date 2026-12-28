package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun ExpirationsSettingsSection(onOpenExpirations: () -> Unit) {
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

@Composable
internal fun AppearanceSettingsSection(themeMode: String, onSelectTheme: (String) -> Unit) {
    SettingsSection(title = "Appearance") {
        Text("Theme", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(8.dp))
        SettingsRadioOption(
            selected = themeMode == "SYSTEM",
            onClick = { onSelectTheme("SYSTEM") },
            text = "System Default"
        )
        SettingsRadioOption(
            selected = themeMode == "LIGHT",
            onClick = { onSelectTheme("LIGHT") },
            text = "Light"
        )
        SettingsRadioOption(
            selected = themeMode == "DARK",
            onClick = { onSelectTheme("DARK") },
            text = "Dark"
        )
    }
}

@Composable
internal fun SecuritySettingsSection(
    autoLockTimeout: Int,
    onSelectAutoLock: (Int) -> Unit,
    onOpenFallbackPassword: (() -> Unit)?,
    onOpenRegionPacks: (() -> Unit)?
) {
    SettingsSection(title = "Security & Auto-Lock") {
        Text("Auto-Lock timeout", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(8.dp))
        SettingsRadioOption(
            selected = autoLockTimeout == 0,
            onClick = { onSelectAutoLock(0) },
            text = "Immediately (on background)"
        )
        SettingsRadioOption(
            selected = autoLockTimeout == 1,
            onClick = { onSelectAutoLock(1) },
            text = "1 Minute"
        )
        SettingsRadioOption(
            selected = autoLockTimeout == 5,
            onClick = { onSelectAutoLock(5) },
            text = "5 Minutes"
        )
        SettingsRadioOption(
            selected = autoLockTimeout == 15,
            onClick = { onSelectAutoLock(15) },
            text = "15 Minutes"
        )
        SettingsRadioOption(
            selected = autoLockTimeout == -1,
            onClick = { onSelectAutoLock(-1) },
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
}

@Composable
internal fun GeneralSettingsSection(dateFormat: String, onSelectDateFormat: (String) -> Unit) {
    SettingsSection(title = "General") {
        Text("Date format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(8.dp))
        SettingsRadioOption(
            selected = dateFormat == "DEFAULT",
            onClick = { onSelectDateFormat("DEFAULT") },
            text = "App Decides (Country Spec.)"
        )
        SettingsRadioOption(
            selected = dateFormat == "SYSTEM",
            onClick = { onSelectDateFormat("SYSTEM") },
            text = "System Default"
        )
        SettingsRadioOption(
            selected = dateFormat == "CUSTOM",
            onClick = { onSelectDateFormat("CUSTOM") },
            text = "Custom (DD/MM/YYYY)"
        )
    }
}

@Composable
internal fun NotificationsSettingsSection(
    notificationsEnabled: Boolean,
    reminder1Days: Int,
    reminder2Days: Int,
    reminder3Days: Int,
    onToggleNotifications: (Boolean) -> Unit,
    onReminder1Change: (String) -> Unit,
    onReminder2Change: (String) -> Unit,
    onReminder3Change: (String) -> Unit
) {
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
                onCheckedChange = onToggleNotifications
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
                    onValueChange = onReminder1Change,
                    label = { Text("1st") },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = textFieldColors
                )
                OutlinedTextField(
                    value = reminder2Days.toString(),
                    onValueChange = onReminder2Change,
                    label = { Text("2nd") },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = textFieldColors
                )
                OutlinedTextField(
                    value = reminder3Days.toString(),
                    onValueChange = onReminder3Change,
                    label = { Text("3rd") },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = textFieldColors
                )
            }
        }
    }
}

@Composable
internal fun DataBackupSettingsSection(
    showRegionExport: Boolean,
    onExportClick: () -> Unit,
    onExportSelectedRegionsClick: () -> Unit,
    onImportClick: () -> Unit
) {
    SettingsSection(title = "Data & Backup") {
        Button(
            onClick = onExportClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Export Encrypted Backup")
        }
        if (showRegionExport) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onExportSelectedRegionsClick,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Export Selected Regions (.kards)")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onImportClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Import & Restore Backup")
        }
    }
}

@Composable
internal fun AboutSettingsSection(
    appVersion: String,
    onShowAbout: () -> Unit,
    onOpenPrivacy: (() -> Unit)?,
    onOpenTerms: (() -> Unit)?,
    onOpenLicenses: (() -> Unit)?
) {
    SettingsSection(title = "About") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onShowAbout)
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Version", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = formatAboutRowVersion(appVersion),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LegalRow(text = "Privacy Policy", onClick = onOpenPrivacy)
        LegalRow(text = "Terms of Use", onClick = onOpenTerms)
        LegalRow(text = "Third-Party Notices", onClick = onOpenLicenses)
    }
}
