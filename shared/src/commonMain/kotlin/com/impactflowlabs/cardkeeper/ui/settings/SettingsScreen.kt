package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.monetization.EntitlementPolicy
import com.impactflowlabs.cardkeeper.monetization.EntitlementState
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.ui.export.ExportRegionOption
import com.impactflowlabs.cardkeeper.ui.export.RegionExportPickerDialog
import com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.set_back
import kards.shared.generated.resources.set_title
import org.jetbrains.compose.resources.stringResource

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
    onRequestProUpgrade: ((ProTrigger) -> Unit)? = null,
    languageTag: String = "system",
    onSelectLanguage: ((String) -> Unit)? = null,
    supportedLanguageTags: List<String> = listOf("en", "hi", "ta")
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val dateFormat by viewModel.dateFormat.collectAsState()

    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    val reminder1Days by viewModel.reminder1Days.collectAsState()
    val reminder2Days by viewModel.reminder2Days.collectAsState()
    val reminder3Days by viewModel.reminder3Days.collectAsState()
    val autoLockTimeout by viewModel.autoLockTimeout.collectAsState()
    val scrollState = rememberScrollState()

    // Save dialog flags across rotation so an open dialog does not vanish.
    var showPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var isExportOperation by rememberSaveable { mutableStateOf(true) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showRegionExportDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRegionExport by rememberSaveable { mutableStateOf<Set<String>?>(null) }

    if (showAboutDialog) {
        AboutDialog(
            appVersion = appVersion,
            onDismiss = { showAboutDialog = false },
            onOpenCompanyWebsite = onOpenCompanyWebsite
        )
    }

    if (showRegionExportDialog && exportRegions.isNotEmpty()) {
        RegionExportPickerDialog(
            regions = exportRegions,
            isProUser = isProUser,
            onDismiss = { showRegionExportDialog = false },
            onRequestProUpgrade = {
                showRegionExportDialog = false
                onRequestProUpgrade?.invoke(ProTrigger.MULTI_REGION_EXPORT)
            },
            onConfirm = { selected ->
                showRegionExportDialog = false
                if (!EntitlementPolicy.canExportRegions(isProUser, selected)) {
                    onRequestProUpgrade?.invoke(ProTrigger.MULTI_REGION_EXPORT)
                } else {
                    pendingRegionExport = selected
                }
            }
        )
    }

    pendingRegionExport?.let { selectedPackIds ->
        PasswordDialog(
            isExport = true,
            onDismiss = { pendingRegionExport = null },
            onConfirm = { password ->
                pendingRegionExport = null
                onExportSelectedRegions?.invoke(password, selectedPackIds)
            }
        )
    }

    if (showPasswordDialog) {
        PasswordDialog(
            isExport = isExportOperation,
            onDismiss = { showPasswordDialog = false },
            onConfirm = { password ->
                showPasswordDialog = false
                if (isExportOperation) {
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
                title = { Text(stringResource(Res.string.set_title)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.set_back))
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
            if (onOpenExpirations != null) {
                ExpirationsSettingsSection(onOpenExpirations)
            }

            // Kards Pro Section (KARDS-303). Billing stays in :app; this renders state only.
            if (proState != null) {
                KardsProSection(
                    proState = proState,
                    onBuyPro = onBuyPro,
                    onRestorePurchases = onRestorePurchases
                )
            }

            AppearanceSettingsSection(
                themeMode = themeMode,
                onSelectTheme = viewModel::selectTheme,
                languageTag = languageTag,
                onSelectLanguage = { tag -> onSelectLanguage?.invoke(tag) },
                supportedLanguageTags = supportedLanguageTags
            )
            SecuritySettingsSection(
                autoLockTimeout = autoLockTimeout,
                onSelectAutoLock = viewModel::updateAutoLockTimeout,
                onOpenFallbackPassword = onOpenFallbackPassword,
                onOpenRegionPacks = onOpenRegionPacks
            )
            GeneralSettingsSection(
                dateFormat = dateFormat,
                onSelectDateFormat = viewModel::selectDateFormat
            )
            NotificationsSettingsSection(
                notificationsEnabled = notificationsEnabled,
                reminder1Days = reminder1Days,
                reminder2Days = reminder2Days,
                reminder3Days = reminder3Days,
                onToggleNotifications = { enabled ->
                    if (onNotificationToggle != null) {
                        onNotificationToggle(enabled)
                    } else {
                        viewModel.toggleNotifications(enabled)
                    }
                },
                onReminder1Change = viewModel::updateReminder1Days,
                onReminder2Change = viewModel::updateReminder2Days,
                onReminder3Change = viewModel::updateReminder3Days
            )
            val canPickRegions = onExportSelectedRegions != null && exportRegions.isNotEmpty()
            DataBackupSettingsSection(
                onExportClick = {
                    if (canPickRegions) {
                        showRegionExportDialog = true
                    } else {
                        isExportOperation = true
                        showPasswordDialog = true
                    }
                },
                onImportClick = {
                    if (onPickImportFile != null) {
                        onPickImportFile()
                    } else {
                        isExportOperation = false
                        showPasswordDialog = true
                    }
                }
            )
            AboutSettingsSection(
                appVersion = appVersion,
                onShowAbout = { showAboutDialog = true },
                onOpenPrivacy = onOpenPrivacy,
                onOpenTerms = onOpenTerms,
                onOpenLicenses = onOpenLicenses
            )
        }
    }
}
