package com.impactflowlabs.cardkeeper.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.DisablePackDecision
import com.impactflowlabs.cardkeeper.pack.EnablePackResult
import com.impactflowlabs.cardkeeper.pack.PackDisablePurger
import com.impactflowlabs.cardkeeper.pack.PackHealthEntry
import com.impactflowlabs.cardkeeper.pack.PackHealthStatus
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pack.PackHealthTracker
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
import com.impactflowlabs.cardkeeper.pack.RegionPackManager
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.RegionPackPreview
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.pack.buildLayoutChangeIssueUrl
import com.impactflowlabs.cardkeeper.pack.buildRegionPackPreview
import com.impactflowlabs.cardkeeper.pack.loadBundledPackRegistry
import com.impactflowlabs.cardkeeper.util.AppLanguage
import com.impactflowlabs.cardkeeper.util.RegionDeviceHelper
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.findFragmentActivity
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel
import com.impactflowlabs.cardkeeper.util.purgeRecordImages
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android route hosting Region Pack toggles, SIM/locale first-launch suggestion,
 * destructive disable confirmation with biometric verification, and zero-PII Pack Health badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionPacksRoute(
    navigateBack: () -> Unit,
    onRequestBackupAndDisable: ((packId: String, onVerified: () -> Unit) -> Unit)? = null,
    onRequestProUpgrade: (ProTrigger) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val localeTag = remember(context) { AppLanguage.effectiveLocaleTag(context) }
    val prefs = remember(context) { SharedPrefsRegionPackPreferences(context) }
    val screenData by produceState(initialValue = RegionPacksScreenData(), context, prefs) {
        value = withContext(Dispatchers.IO) {
            val packs = runCatching {
                val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
                RegionPackParser.parseIndex(raw).packs
            }.getOrDefault(emptyList())
            val declaredTypeIds = packs.associate { pack ->
                pack.packId to loadDeclaredQualifiedTypeIds(context, pack)
            }
            val suggested = runCatching {
                RegionDeviceHelper.suggestDefaultPackId(context, packs.map { it.packId }.toSet())
            }.getOrNull()
            val enabled = runCatching { prefs.getEnabledPackIds() }
                .getOrDefault(setOf("global")) + "global"
            RegionPacksScreenData(
                packs = packs,
                packTypeIdsByPack = declaredTypeIds,
                suggestedPackId = suggested,
                enabledPackIds = enabled,
                isLoading = false
            )
        }
    }
    val packs = screenData.packs
    val packTypeIdsByPack = screenData.packTypeIdsByPack
    val suggestedPackId = screenData.suggestedPackId

    val healthStore = remember(context) { PackHealthStore(context) }
    var healthReloadTick by remember { mutableIntStateOf(0) }
    val healthTracker by produceState(
        initialValue = PackHealthTracker(),
        healthStore,
        healthReloadTick
    ) {
        value = withContext(Dispatchers.IO) { healthStore.loadTracker() }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                healthReloadTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val documentRepo = remember(context) {
        runCatching {
            (context.applicationContext as CardKeeperApplication).container.documentRecordRepository
        }.getOrNull()
    }
    val container = remember(context) {
        runCatching { (context.applicationContext as CardKeeperApplication).container }.getOrNull()
    }
    val featureGate = remember(container) { container?.entitlementManager ?: FeatureGate.AllowAll }
    // healthTracker is read through produceState, so the manager stays stable across resumes.
    val manager = remember(context, prefs, documentRepo, container, healthStore, featureGate) {
        RegionPackManager(
            preferences = prefs,
            purger = object : PackDisablePurger {
                override suspend fun purgeRecordsAndImages(packId: String) {
                    val repo = documentRepo ?: return
                    val imageDirectory = appCardImagesDirectory(context)
                    val purgeBlock: suspend () -> Unit = {
                        // Delete DB rows before files so interrupted cleanup can only leave
                        // orphaned files, never document records pointing at deleted images.
                        val records = repo.getByPackId(packId)
                        repo.deleteAllByPackId(packId)
                        val remaining = repo.getAll()
                        purgeRecordImages(records, imageDirectory, remaining)
                    }
                    val lock = container?.vaultWriteLock
                    if (lock != null) lock.runExclusively(purgeBlock) else purgeBlock()
                }

                override suspend fun cancelExpiryReminders(packId: String) {
                    ExpiryIndexStore(context).removeByPackId(packId)
                }

                override suspend fun resetPackHealth(packId: String) {
                    val tracker = healthStore.loadTracker()
                    tracker.resetPack(packId)
                    healthStore.saveTracker(tracker)
                }
            },
            recordsByPackProvider = { packId ->
                documentRepo?.getByPackId(packId).orEmpty()
            },
            featureGate = featureGate
        )
    }

    var enabledPackIdsOverride by remember(manager) { mutableStateOf<Set<String>?>(null) }
    val enabledPackIds = enabledPackIdsOverride ?: screenData.enabledPackIds
    var pendingDisable by remember { mutableStateOf<DisablePackDecision.RequiresConfirmation?>(null) }
    var previewingPack by remember { mutableStateOf<PackIndexEntry?>(null) }
    var isPackHealthExpanded by remember { mutableStateOf(false) }
    var expandedHealthRegions by remember { mutableStateOf<Set<String>>(emptySet()) }

    val previewState by produceState<RegionPackPreviewState>(
        initialValue = RegionPackPreviewState(),
        previewingPack,
        context,
        localeTag
    ) {
        val pack = previewingPack ?: run {
            value = RegionPackPreviewState()
            return@produceState
        }
        value = RegionPackPreviewState(isLoading = true)
        value = withContext(Dispatchers.IO) {
            val registry = loadBundledPackRegistry(context, setOf(pack.packId))
            RegionPackPreviewState(
                isLoading = false,
                preview = buildRegionPackPreview(pack, registry, localeTag)
            )
        }
    }

    val enablePackWithGate: (String) -> Unit = { packId ->
        scope.launch {
            when (withContext(Dispatchers.IO) { manager.enablePack(packId) }) {
                EnablePackResult.ENABLED -> {
                    enabledPackIdsOverride = withContext(Dispatchers.IO) { manager.enabledPackIds() }
                }
                EnablePackResult.PRO_REQUIRED -> {
                    onRequestProUpgrade(ProTrigger.SECOND_REGION_PACK)
                }
            }
        }
    }

    previewingPack?.let { pack ->
        val requiresPro = !featureGate.canEnableRegionPack(enabledPackIds, pack.packId)
        val localizedTitle = pack.localizedDisplayName(localeTag)
        val enableLabel = when {
            requiresPro -> stringResource(R.string.ui_unlock_with_pro)
            localizedTitle == pack.displayName && localizedTitle.endsWith(" Pack") ->
                stringResource(R.string.ui_enable_named, localizedTitle)
            else -> stringResource(R.string.ui_enable)
        }
        RegionPackPreviewSheet(
            title = localizedTitle,
            version = pack.version,
            countryCode = pack.countryCode,
            preview = previewState.preview,
            isLoading = previewState.isLoading,
            requiresPro = requiresPro,
            enableLabel = enableLabel,
            onEnable = {
                previewingPack = null
                enablePackWithGate(pack.packId)
            },
            onDismiss = { previewingPack = null }
        )
    }

    pendingDisable?.let { decision ->
        val displayName = packs.firstOrNull { it.packId == decision.packId }?.localizedDisplayName(localeTag)
            ?: decision.packId.uppercase()
        DisablePackConfirmationDialog(
            regionDisplayName = displayName,
            decision = decision,
            onBackupAndDisable = {
                if (onRequestBackupAndDisable != null) {
                    onRequestBackupAndDisable(decision.packId) {
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) {
                                manager.disableAfterBackup(decision.packId, backupVerifiedNonEmpty = true)
                                manager.enabledPackIds()
                            }
                            enabledPackIdsOverride = updated
                            healthReloadTick += 1
                        }
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.ui_export_backup_before_disable), Toast.LENGTH_SHORT).show()
                }
                pendingDisable = null
            },
            onDeleteWithoutBackup = {
                val activity = context.findFragmentActivity()
                if (activity == null) {
                    Toast.makeText(context, context.getString(R.string.ui_verify_identity_unavailable), Toast.LENGTH_SHORT).show()
                } else {
                    confirmDestructiveDisableWithBiometrics(
                        activity = activity,
                        regionDisplayName = displayName,
                        onConfirmed = {
                            scope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    manager.disableWithoutBackup(decision.packId, biometricConfirmed = true)
                                    manager.enabledPackIds()
                                }
                                enabledPackIdsOverride = updated
                                healthReloadTick += 1
                            }
                        },
                        onCancelled = { message ->
                            Toast.makeText(
                                context,
                                message ?: context.getString(R.string.ui_auth_required_delete_data, displayName),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
                pendingDisable = null
            },
            onCancel = { pendingDisable = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ui_region_packs)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                RegionSettingsSection(
                    packs = packs,
                    enabledPackIds = enabledPackIds,
                    localeTag = localeTag,
                    suggestedPackId = suggestedPackId,
                    onTogglePack = { packId, enable ->
                        if (enable) {
                            enablePackWithGate(packId)
                        } else {
                            scope.launch {
                                val decision = withContext(Dispatchers.IO) { manager.requestDisable(packId) }
                                when (decision) {
                                    DisablePackDecision.BlockedGlobalPack -> Unit
                                    DisablePackDecision.DisabledImmediately -> {
                                        enabledPackIdsOverride = withContext(Dispatchers.IO) { manager.enabledPackIds() }
                                        healthReloadTick += 1
                                    }
                                    is DisablePackDecision.RequiresConfirmation -> {
                                        pendingDisable = decision
                                    }
                                }
                            }
                        }
                    },
                    onPreviewPack = { packId ->
                        previewingPack = packs.firstOrNull {
                            it.packId == packId && it.packId != "global" && it.packId !in enabledPackIds
                        }
                    },
                    modifier = Modifier.padding(16.dp)
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                val enabledPacks = packs.filter { it.packId in enabledPackIds }
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isPackHealthExpanded = !isPackHealthExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.pack_health),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (screenData.isLoading) {
                                    "…"
                                } else {
                                    if (enabledPacks.size == 1) {
                                        stringResource(R.string.ui_region_count_one, enabledPacks.size)
                                    } else {
                                        stringResource(R.string.ui_region_count_other, enabledPacks.size)
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (isPackHealthExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = stringResource(
                                    if (isPackHealthExpanded) R.string.ui_collapse_pack_health else R.string.ui_expand_pack_health
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = isPackHealthExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            enabledPacks.forEach { pack ->
                                val declaredIds = packTypeIdsByPack[pack.packId].orEmpty()
                                val recordedIds = healthTracker.entriesForPack(pack.packId).map { it.qualifiedTypeId }
                                val allTypeIds = (declaredIds + recordedIds).distinct()
                                val entries = allTypeIds.map { healthTracker.getEntry(it) }
                                val aggregateStatus = aggregatePackHealthStatus(entries)
                                val isRegionExpanded = pack.packId in expandedHealthRegions

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedHealthRegions = if (isRegionExpanded) {
                                                    expandedHealthRegions - pack.packId
                                                } else {
                                                    expandedHealthRegions + pack.packId
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = pack.localizedDisplayName(localeTag),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = aggregateStatus.displayLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = statusColor(aggregateStatus)
                                            )
                                            Icon(
                                                imageVector = if (isRegionExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                                contentDescription = stringResource(
                                                    if (isRegionExpanded) R.string.ui_collapse_named else R.string.ui_expand_named,
                                                    pack.localizedDisplayName(localeTag)
                                                ),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    AnimatedVisibility(visible = isRegionExpanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            entries.forEach { entry ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = formatDocumentTypeLabel(entry.qualifiedTypeId),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = entry.status.displayLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = statusColor(entry.status)
                                                        )
                                                        if (entry.status == PackHealthStatus.NEEDS_UPDATE) {
                                                            TextButton(onClick = {
                                                                val url = buildLayoutChangeIssueUrl(
                                                                    packId = pack.packId,
                                                                    qualifiedTypeId = entry.qualifiedTypeId,
                                                                    packVersion = pack.version,
                                                                    failedStepNames = entry.lastFailedSteps
                                                                )
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                            }) {
                                                                Text(stringResource(R.string.report_layout_change))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.health_tracking_local),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class RegionPacksScreenData(
    val packs: List<PackIndexEntry> = emptyList(),
    val packTypeIdsByPack: Map<String, List<String>> = emptyMap(),
    val suggestedPackId: String? = null,
    val enabledPackIds: Set<String> = setOf("global"),
    val isLoading: Boolean = true
)

@Composable
private fun statusColor(status: PackHealthStatus) = when (status) {
    PackHealthStatus.VERIFIED -> MaterialTheme.colorScheme.primary
    PackHealthStatus.NEEDS_UPDATE -> MaterialTheme.colorScheme.error
    PackHealthStatus.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun aggregatePackHealthStatus(entries: List<PackHealthEntry>): PackHealthStatus = when {
    entries.any { it.status == PackHealthStatus.NEEDS_UPDATE } -> PackHealthStatus.NEEDS_UPDATE
    entries.any { it.status == PackHealthStatus.VERIFIED } -> PackHealthStatus.VERIFIED
    else -> PackHealthStatus.UNTESTED
}

private fun loadDeclaredQualifiedTypeIds(context: Context, pack: PackIndexEntry): List<String> =
    runCatching {
        val raw = context.assets.open("packs/${pack.file}").bufferedReader().use { it.readText() }
        val manifest = RegionPackParser.parseManifest(raw)
        val inlineIds = manifest.documentTypes.map { "${manifest.packId}:${it.typeId}" }
        val splitIds = manifest.documentTypeFiles.map { ref ->
            val fileName = ref.file.substringAfterLast('/').removeSuffix(".json")
            "${manifest.packId}:$fileName"
        }
        (inlineIds + splitIds).distinct()
    }.getOrDefault(emptyList())

private fun confirmDestructiveDisableWithBiometrics(
    activity: FragmentActivity,
    regionDisplayName: String,
    onConfirmed: () -> Unit,
    onCancelled: (String?) -> Unit
) {
    val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val status = BiometricManager.from(activity).canAuthenticate(allowed)
    if (status != BiometricManager.BIOMETRIC_SUCCESS) {
        onCancelled(activity.getString(R.string.ui_device_lock_unavailable))
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onConfirmed()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onCancelled(activity.getString(R.string.ui_deletion_cancelled))
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.ui_confirm_delete_region_data, regionDisplayName))
        .setSubtitle(activity.getString(R.string.ui_auth_disable_without_backup))
        .setAllowedAuthenticators(allowed)
        .build()
    prompt.authenticate(info)
}

private data class RegionPackPreviewState(
    val isLoading: Boolean = false,
    val preview: RegionPackPreview? = null
)
