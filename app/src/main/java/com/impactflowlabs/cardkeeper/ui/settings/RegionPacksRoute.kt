package com.impactflowlabs.cardkeeper.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.pack.DisablePackDecision
import com.impactflowlabs.cardkeeper.pack.PackDisablePurger
import com.impactflowlabs.cardkeeper.pack.PackHealthStatus
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
import com.impactflowlabs.cardkeeper.pack.RegionPackManager
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.RegionPackPreferences
import com.impactflowlabs.cardkeeper.pack.buildLayoutChangeIssueUrl
import com.impactflowlabs.cardkeeper.util.RegionDeviceHelper
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import java.util.Locale

private const val REGION_PREFS_NAME = "kards_region_packs"
private const val KEY_ENABLED_PACKS = "enabled_pack_ids"

/**
 * Android route hosting Region Pack toggles, SIM/locale first-launch suggestion,
 * destructive disable confirmation, and zero-PII Pack Health badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionPacksRoute(
    navigateBack: () -> Unit,
    onRequestBackupAndDisable: ((packId: String, onVerified: () -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val localeTag = remember { Locale.getDefault().toLanguageTag() }
    val packIndex = remember(context) {
        runCatching {
            val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
            RegionPackParser.parseIndex(raw)
        }.getOrNull()
    }
    val packs: List<PackIndexEntry> = packIndex?.packs.orEmpty()
    val suggestedPackId = remember(context, packs) {
        RegionDeviceHelper.suggestDefaultPackId(context, packs.map { it.packId }.toSet())
    }

    val prefs = remember(context) { SharedPrefsRegionPackPreferences(context) }
    val healthStore = remember(context) { PackHealthStore(context) }
    val healthTracker = remember(healthStore) { healthStore.loadTracker() }
    val documentRepo = remember(context) {
        runCatching {
            (context.applicationContext as CardKeeperApplication).container.documentRecordRepository
        }.getOrNull()
    }
    val manager = remember(context, documentRepo, healthStore, healthTracker) {
        RegionPackManager(
            preferences = prefs,
            purger = object : PackDisablePurger {
                override fun purgeRecordsAndImages(packId: String) {
                    val repo = documentRepo ?: return
                    val records = repo.getByPackId(packId)
                    records.forEach { rec ->
                        rec.frontImageRef?.let { ref -> runCatching { java.io.File(ref).delete() } }
                        rec.backImageRef?.let { ref -> runCatching { java.io.File(ref).delete() } }
                    }
                    repo.deleteAllByPackId(packId)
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
            }
        )
    }

    var enabledPackIds by remember { mutableStateOf(manager.enabledPackIds()) }
    var pendingDisable by remember { mutableStateOf<DisablePackDecision.RequiresConfirmation?>(null) }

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
                    }
                } else {
                    Toast.makeText(context, "Export a backup from Settings before disabling.", Toast.LENGTH_SHORT).show()
                }
                pendingDisable = null
            },
            onDeleteWithoutBackup = {
                manager.disableWithoutBackup(decision.packId, biometricConfirmed = true)
                enabledPackIds = manager.enabledPackIds()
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
                            manager.enablePack(packId)
                            enabledPackIds = manager.enabledPackIds()
                        } else {
                            when (val decision = manager.requestDisable(packId)) {
                                DisablePackDecision.BlockedGlobalPack -> Unit
                                DisablePackDecision.DisabledImmediately -> {
                                    enabledPackIds = manager.enabledPackIds()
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
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Pack Health",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    packs.filter { it.packId in enabledPackIds }.forEach { pack ->
                        val entry = healthTracker.getEntry("${pack.packId}:default")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(pack.localizedDisplayName(localeTag), style = MaterialTheme.typography.bodyMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = entry.status.displayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (entry.status) {
                                        PackHealthStatus.VERIFIED -> MaterialTheme.colorScheme.primary
                                        PackHealthStatus.NEEDS_UPDATE -> MaterialTheme.colorScheme.error
                                        PackHealthStatus.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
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

private class SharedPrefsRegionPackPreferences(context: Context) : RegionPackPreferences {
    private val prefs = context.applicationContext.getSharedPreferences(REGION_PREFS_NAME, Context.MODE_PRIVATE)

    override fun getEnabledPackIds(): Set<String> =
        (prefs.getStringSet(KEY_ENABLED_PACKS, setOf("global")) ?: setOf("global")) + "global"

    override fun setPackEnabled(packId: String, enabled: Boolean) {
        val updated = getEnabledPackIds().toMutableSet()
        if (enabled) updated.add(packId) else if (packId != "global") updated.remove(packId)
        prefs.edit().putStringSet(KEY_ENABLED_PACKS, updated).apply()
    }
}
