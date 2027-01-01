package com.impactflowlabs.cardkeeper.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.ui.export.ExportRegionOption
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.SettingsViewModel
import com.impactflowlabs.cardkeeper.util.AppLanguage
import com.impactflowlabs.cardkeeper.util.findFragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsRoute(
    navigateBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
    onExport: (String) -> Unit = {},
    onImport: (String) -> Unit = {},
    onPickImportFile: (() -> Unit)? = null,
    onOpenExpirations: () -> Unit = {},
    onOpenRegionPacks: () -> Unit = {},
    onExportSelectedRegions: ((String, Set<String>) -> Unit)? = null,
    onRequestProUpgrade: ((ProTrigger) -> Unit)? = null
) {
    val context = LocalContext.current
    var showFallbackPasswordDialog by remember { mutableStateOf(false) }
    var languageTag by remember { mutableStateOf(AppLanguage.currentTag(context)) }
    val supportedLanguageTags = remember(context) { AppLanguage.supportedTags(context) }
    val app = context.applicationContext as CardKeeperApplication
    val billingRepository = remember(app) { app.container.billingRepository }
    val proState by billingRepository.state.collectAsState()
    LaunchedEffect(billingRepository) {
        billingRepository.reconcile()
    }
    val isProUser by viewModel.isPro.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var exportRegionsReloadTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exportRegionsReloadTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val activeLocaleTag = AppLanguage.effectiveLocaleTag(context)
    val exportRegions by produceState(
        initialValue = emptyList<ExportRegionOption>(),
        app,
        context,
        exportRegionsReloadTick,
        activeLocaleTag
    ) {
        value = withContext(Dispatchers.IO) {
            buildExportRegionOptions(context, app, activeLocaleTag)
        }
    }
    val coroutineScope = rememberCoroutineScope()
    val hostActivity = remember(context) { context.findFragmentActivity() }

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
        proState = proState,
        onBuyPro = {
            hostActivity?.let { activity ->
                coroutineScope.launch { billingRepository.startPurchase(activity) }
            }
        },
        onRestorePurchases = {
            coroutineScope.launch { billingRepository.restorePurchases() }
        },
        isProUser = isProUser,
        exportRegions = exportRegions,
        onExportSelectedRegions = onExportSelectedRegions,
        onRequestProUpgrade = onRequestProUpgrade,
        languageTag = languageTag,
        supportedLanguageTags = supportedLanguageTags,
        onSelectLanguage = { tag ->
            val normalized = AppLanguage.normalize(context, tag)
            AppLanguage.apply(context, normalized)
            languageTag = normalized
        },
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

internal data class ExportRegionPack(
    val packId: String,
    val label: String
)

/** Counts standalone saved cards per region; excludes derived legacy `legacy:*` mirrors. */
internal fun countCardsByPack(records: List<DocumentRecord>): Map<String, Int> =
    records.filter { it.isStandaloneRecord() }.groupingBy { it.packId }.eachCount()

internal fun mergeExportRegionOptions(
    installedPacks: List<ExportRegionPack>,
    countsByPackId: Map<String, Int>
): List<ExportRegionOption> {
    val indexed = installedPacks.map { pack ->
        ExportRegionOption(
            packId = pack.packId,
            label = pack.label,
            documentCount = countsByPackId[pack.packId] ?: 0
        )
    }
    val known = indexed.mapTo(mutableSetOf()) { it.packId }
    val extras = countsByPackId.keys.filterNot { it in known }.sorted().map { packId ->
        ExportRegionOption(
            packId = packId,
            label = packId.uppercase(),
            documentCount = countsByPackId[packId] ?: 0
        )
    }
    return indexed + extras
}

internal fun buildExportRegionLabels(
    packs: List<PackIndexEntry>,
    localeTag: String
): List<ExportRegionPack> =
    packs.map { pack -> ExportRegionPack(pack.packId, pack.localizedDisplayName(localeTag)) }

private fun buildExportRegionOptions(
    context: Context,
    app: CardKeeperApplication,
    localeTag: String
): List<ExportRegionOption> {
    val packs = runCatching {
        val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
        RegionPackParser.parseIndex(raw).packs
    }.getOrDefault(emptyList())
    val counts = runCatching {
        countCardsByPack(app.container.documentRecordRepository.getAll())
    }.getOrDefault(emptyMap())
    return mergeExportRegionOptions(buildExportRegionLabels(packs, localeTag), counts)
}

