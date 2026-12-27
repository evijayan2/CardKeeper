package com.impactflowlabs.cardkeeper.ui.settings

import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.pack.DisablePackDecision
import com.impactflowlabs.cardkeeper.pack.EnablePackResult
import com.impactflowlabs.cardkeeper.pack.PackDisablePurger
import com.impactflowlabs.cardkeeper.pack.PackHealthEntry
import com.impactflowlabs.cardkeeper.pack.PackHealthStatus
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
import com.impactflowlabs.cardkeeper.pack.RegionPackManager
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.pack.buildLayoutChangeIssueUrl
import com.impactflowlabs.cardkeeper.util.RegionDeviceHelper
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.purgeRecordImages
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.Locale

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
    val localeTag = remember { Locale.getDefault().toLanguageTag() }
    val packIndex = remember(context) {
        runCatching {
            val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
            RegionPackParser.parseIndex(raw)
        }.getOrNull()
    }
    val packs: List<PackIndexEntry> = packIndex?.packs.orEmpty()
    val packTypeIdsByPack = remember(context, packs) {
        packs.associate { pack ->
            pack.packId to loadDeclaredQualifiedTypeIds(context, pack)
        }
    }
    val suggestedPackId = remember(context, packs) {
        RegionDeviceHelper.suggestDefaultPackId(context, packs.map { it.packId }.toSet())
    }

    val prefs = remember(context) { SharedPrefsRegionPackPreferences(context) }
    val healthStore = remember(context) { PackHealthStore(context) }
    var healthReloadTick by remember { mutableIntStateOf(0) }
    val healthTracker = remember(healthStore, healthReloadTick) { healthStore.loadTracker() }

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
    val manager = remember(context, documentRepo, container, healthStore, healthTracker, featureGate) {
        RegionPackManager(
            preferences = prefs,
            purger = object : PackDisablePurger {
                override fun purgeRecordsAndImages(packId: String) {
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
                    runBlocking(Dispatchers.IO) {
                        if (lock != null) lock.runExclusively(purgeBlock) else purgeBlock()
                    }
                }

                override fun cancelExpiryReminders(packId: String) {
                    ExpiryIndexStore(context).removeByPackId(packId)
                }

                override fun resetPackHealth(packId: String) {
                    healthTracker.resetPack(packId)
                    healthStore.saveTracker(healthTracker)
                }
            },
            recordsByPackProvider = { packId ->
                documentRepo?.getByPackId(packId).orEmpty()
            },
            featureGate = featureGate
        )
    }

    var enabledPackIds by remember { mutableStateOf(manager.enabledPackIds()) }
    var pendingDisable by remember { mutableStateOf<DisablePackDecision.RequiresConfirmation?>(null) }
    var isPackHealthExpanded by remember { mutableStateOf(false) }
    var expandedHealthRegions by remember { mutableStateOf<Set<String>>(emptySet()) }

    pendingDisable?.let { decision ->
        val displayName = packs.firstOrNull { it.packId == decision.packId }?.localizedDisplayName(localeTag)
            ?: decision.packId.uppercase()
        DisablePackConfirmationDialog(
            regionDisplayName = displayName,
            decision = decision,
            onBackupAndDisable = {
                if (onRequestBackupAndDisable != null) {
                    onRequestBackupAndDisable(decision.packId) {
                        manager.disableAfterBackup(decision.packId, backupVerifiedNonEmpty = true)
                        enabledPackIds = manager.enabledPackIds()
                        healthReloadTick += 1
                    }
                } else {
                    Toast.makeText(context, "Export a backup from Settings before disabling.", Toast.LENGTH_SHORT).show()
                }
                pendingDisable = null
            },
            onDeleteWithoutBackup = {
                val activity = context.findFragmentActivity()
                if (activity == null) {
                    Toast.makeText(context, "Unable to verify identity on this screen.", Toast.LENGTH_SHORT).show()
                } else {
                    confirmDestructiveDisableWithBiometrics(
                        activity = activity,
                        regionDisplayName = displayName,
                        onConfirmed = {
                            manager.disableWithoutBackup(decision.packId, biometricConfirmed = true)
                            enabledPackIds = manager.enabledPackIds()
                            healthReloadTick += 1
                        },
                        onCancelled = { message ->
                            Toast.makeText(
                                context,
                                message ?: "Authentication required to delete $displayName data.",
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
                title = { Text("Region Packs") },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                            when (manager.enablePack(packId)) {
                                EnablePackResult.ENABLED -> {
                                    enabledPackIds = manager.enabledPackIds()
                                }
                                EnablePackResult.PRO_REQUIRED -> {
                                    onRequestProUpgrade(ProTrigger.SECOND_REGION_PACK)
                                }
                            }
                        } else {
                            when (val decision = manager.requestDisable(packId)) {
                                DisablePackDecision.BlockedGlobalPack -> Unit
                                DisablePackDecision.DisabledImmediately -> {
                                    enabledPackIds = manager.enabledPackIds()
                                    healthReloadTick += 1
                                }
                                is DisablePackDecision.RequiresConfirmation -> {
                                    pendingDisable = decision
                                }
                            }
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
                            text = "Pack Health",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${enabledPacks.size} ${if (enabledPacks.size == 1) "region" else "regions"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (isPackHealthExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isPackHealthExpanded) "Collapse Pack Health" else "Expand Pack Health",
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
                                                contentDescription = if (isRegionExpanded) "Collapse ${pack.localizedDisplayName(localeTag)}" else "Expand ${pack.localizedDisplayName(localeTag)}",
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
                                                        text = formatQualifiedTypeLabel(entry.qualifiedTypeId),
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
                                                                Text("Report Layout Change")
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
                                text = "Health tracking stays strictly local and contains zero personal data.",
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

internal fun formatQualifiedTypeLabel(qualifiedTypeId: String): String =
    qualifiedTypeId.substringAfter(':')
        .split('_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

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

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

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
        onCancelled("Device lock screen authentication is unavailable.")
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
                onCancelled("Deletion cancelled.")
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Confirm Deleting $regionDisplayName Data")
        .setSubtitle("Authenticate to disable without backup")
        .setAllowedAuthenticators(allowed)
        .build()
    prompt.authenticate(info)
}
