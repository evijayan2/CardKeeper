package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.app_decides
import kards.shared.generated.resources.custom_ddmmyyyy
import kards.shared.generated.resources.dark
import kards.shared.generated.resources.fifteen_minutes
import kards.shared.generated.resources.five_minutes
import kards.shared.generated.resources.get_notified
import kards.shared.generated.resources.immediately
import kards.shared.generated.resources.item_expiration
import kards.shared.generated.resources.light
import kards.shared.generated.resources.never
import kards.shared.generated.resources.one_minute
import kards.shared.generated.resources.privacy_policy
import kards.shared.generated.resources.set_about
import kards.shared.generated.resources.set_appearance
import kards.shared.generated.resources.set_auto_lock_timeout
import kards.shared.generated.resources.set_data_backup
import kards.shared.generated.resources.set_date_format
import kards.shared.generated.resources.set_expirations_desc
import kards.shared.generated.resources.set_expirations_renewals
import kards.shared.generated.resources.set_export_encrypted_backup
import kards.shared.generated.resources.set_fallback_master_password
import kards.shared.generated.resources.set_general
import kards.shared.generated.resources.set_import_restore
import kards.shared.generated.resources.set_language
import kards.shared.generated.resources.set_language_english
import kards.shared.generated.resources.set_language_hindi
import kards.shared.generated.resources.set_language_tamil
import kards.shared.generated.resources.set_notifications
import kards.shared.generated.resources.set_region_packs_health
import kards.shared.generated.resources.set_reminder_1st
import kards.shared.generated.resources.set_reminder_2nd
import kards.shared.generated.resources.set_reminder_3rd
import kards.shared.generated.resources.set_reminder_schedule
import kards.shared.generated.resources.set_security_autolock
import kards.shared.generated.resources.set_theme
import kards.shared.generated.resources.set_version_label
import kards.shared.generated.resources.set_view_dashboard
import kards.shared.generated.resources.system_default
import kards.shared.generated.resources.terms_of_use
import kards.shared.generated.resources.third_party_notices
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ExpirationsSettingsSection(onOpenExpirations: () -> Unit) {
    SettingsSection(title = stringResource(Res.string.set_expirations_renewals)) {
        Text(
            stringResource(Res.string.set_expirations_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onOpenExpirations,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(Res.string.set_view_dashboard), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun AppearanceSettingsSection(
    themeMode: String,
    onSelectTheme: (String) -> Unit,
    languageTag: String = "system",
    onSelectLanguage: (String) -> Unit = {}
) {
    SettingsSection(title = stringResource(Res.string.set_appearance)) {
        Text(
            stringResource(Res.string.set_theme),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingsRadioOption(
            selected = themeMode == "SYSTEM",
            onClick = { onSelectTheme("SYSTEM") },
            text = stringResource(Res.string.system_default)
        )
        SettingsRadioOption(
            selected = themeMode == "LIGHT",
            onClick = { onSelectTheme("LIGHT") },
            text = stringResource(Res.string.light)
        )
        SettingsRadioOption(
            selected = themeMode == "DARK",
            onClick = { onSelectTheme("DARK") },
            text = stringResource(Res.string.dark)
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            stringResource(Res.string.set_language),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        val languageOptions = listOf(
            "system" to stringResource(Res.string.system_default),
            "en" to stringResource(Res.string.set_language_english),
            "hi" to stringResource(Res.string.set_language_hindi),
            "ta" to stringResource(Res.string.set_language_tamil)
        )
        val selectedLanguageText = languageOptions.firstOrNull { it.first == languageTag }?.second
            ?: stringResource(Res.string.system_default)
        var languageExpanded by remember { mutableStateOf(false) }
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { languageExpanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = selectedLanguageText,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = languageExpanded,
                onDismissRequest = { languageExpanded = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                languageOptions.forEach { (tag, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            languageExpanded = false
                            onSelectLanguage(tag)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SecuritySettingsSection(
    autoLockTimeout: Int,
    onSelectAutoLock: (Int) -> Unit,
    onOpenFallbackPassword: (() -> Unit)?,
    onOpenRegionPacks: (() -> Unit)?
) {
    SettingsSection(title = stringResource(Res.string.set_security_autolock)) {
        Text(
            stringResource(Res.string.set_auto_lock_timeout),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingsRadioOption(
            selected = autoLockTimeout == 0,
            onClick = { onSelectAutoLock(0) },
            text = stringResource(Res.string.immediately)
        )
        SettingsRadioOption(
            selected = autoLockTimeout == 1,
            onClick = { onSelectAutoLock(1) },
            text = stringResource(Res.string.one_minute)
        )
        SettingsRadioOption(
            selected = autoLockTimeout == 5,
            onClick = { onSelectAutoLock(5) },
            text = stringResource(Res.string.five_minutes)
        )
        SettingsRadioOption(
            selected = autoLockTimeout == 15,
            onClick = { onSelectAutoLock(15) },
            text = stringResource(Res.string.fifteen_minutes)
        )
        SettingsRadioOption(
            selected = autoLockTimeout == -1,
            onClick = { onSelectAutoLock(-1) },
            text = stringResource(Res.string.never)
        )
        if (onOpenFallbackPassword != null) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onOpenFallbackPassword,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.set_fallback_master_password))
            }
        }
        if (onOpenRegionPacks != null) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenRegionPacks,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.set_region_packs_health))
            }
        }
    }
}

@Composable
internal fun GeneralSettingsSection(dateFormat: String, onSelectDateFormat: (String) -> Unit) {
    SettingsSection(title = stringResource(Res.string.set_general)) {
        Text(
            stringResource(Res.string.set_date_format),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingsRadioOption(
            selected = dateFormat == "DEFAULT",
            onClick = { onSelectDateFormat("DEFAULT") },
            text = stringResource(Res.string.app_decides)
        )
        SettingsRadioOption(
            selected = dateFormat == "SYSTEM",
            onClick = { onSelectDateFormat("SYSTEM") },
            text = stringResource(Res.string.system_default)
        )
        SettingsRadioOption(
            selected = dateFormat == "CUSTOM",
            onClick = { onSelectDateFormat("CUSTOM") },
            text = stringResource(Res.string.custom_ddmmyyyy)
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
    SettingsSection(title = stringResource(Res.string.set_notifications)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.item_expiration),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(Res.string.get_notified),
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
            Text(
                stringResource(Res.string.set_reminder_schedule),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            val textFieldColors = settingsTextFieldColors()
            val reminderField: @Composable (String, Int, (String) -> Unit, Modifier) -> Unit =
                { label, days, onChange, modifier ->
                    OutlinedTextField(
                        value = days.toString(),
                        onValueChange = onChange,
                        label = { Text(label) },
                        modifier = modifier,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = textFieldColors
                    )
                }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                reminderField(stringResource(Res.string.set_reminder_1st), reminder1Days, onReminder1Change, Modifier.weight(1f))
                reminderField(stringResource(Res.string.set_reminder_2nd), reminder2Days, onReminder2Change, Modifier.weight(1f))
                reminderField(stringResource(Res.string.set_reminder_3rd), reminder3Days, onReminder3Change, Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun DataBackupSettingsSection(
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    SettingsSection(title = stringResource(Res.string.set_data_backup)) {
        Button(
            onClick = onExportClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(Res.string.set_export_encrypted_backup))
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onImportClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(Res.string.set_import_restore))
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
    SettingsSection(title = stringResource(Res.string.set_about)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onShowAbout)
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(Res.string.set_version_label), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = formatAboutRowVersion(appVersion),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LegalRow(text = stringResource(Res.string.privacy_policy), onClick = onOpenPrivacy)
        LegalRow(text = stringResource(Res.string.terms_of_use), onClick = onOpenTerms)
        LegalRow(text = stringResource(Res.string.third_party_notices), onClick = onOpenLicenses)
    }
}
