package com.impactflowlabs.cardkeeper.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsRoute(
    navigateBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
    onExport: (String) -> Unit = {},
    onImport: (String) -> Unit = {},
    onPickImportFile: (() -> Unit)? = null,
    onOpenExpirations: () -> Unit = {},
    onOpenRegionPacks: () -> Unit = {}
) {
    val context = LocalContext.current
    var showFallbackPasswordDialog by remember { mutableStateOf(false) }

    if (showFallbackPasswordDialog) {
        FallbackPasswordDialog(onDismiss = { showFallbackPasswordDialog = false })
    }
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleNotifications(true)
        }
    }

    com.impactflowlabs.cardkeeper.ui.settings.SettingsScreen(
        navigateBack = navigateBack,
        viewModel = viewModel,
        appVersion = appVersion,
        onExport = onExport,
        onImport = onImport,
        onPickImportFile = onPickImportFile,
        onOpenExpirations = onOpenExpirations,
        onOpenRegionPacks = onOpenRegionPacks,
        onOpenFallbackPassword = { showFallbackPasswordDialog = true },
        onOpenPrivacy = {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.impactflowlabs.com/kards/privacy-policy")
                )
            )
        },
        onOpenTerms = {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.impactflowlabs.com/kards/terms")
                )
            )
        },
        onOpenLicenses = {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.impactflowlabs.com/kards/licenses")
                )
            )
        },
        onOpenCompanyWebsite = {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.impactflowlabs.com/")
                )
            )
        },
        onNotificationToggle = { enabled ->
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    viewModel.toggleNotifications(true)
                } else {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                viewModel.toggleNotifications(enabled)
            }
        }
    )
}
