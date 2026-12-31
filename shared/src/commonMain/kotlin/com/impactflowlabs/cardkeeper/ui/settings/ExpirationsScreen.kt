package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.ui.viewmodel.DocumentExpiryItem
import com.impactflowlabs.cardkeeper.ui.viewmodel.ExpirationsViewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.ExpiryStatus
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.set_back
import kards.shared.generated.resources.set_expired
import kards.shared.generated.resources.set_expired_days_ago
import kards.shared.generated.resources.set_expires_in_days
import kards.shared.generated.resources.set_expirations_title
import kards.shared.generated.resources.set_expiry_label
import kards.shared.generated.resources.set_filter_all
import kards.shared.generated.resources.set_later
import kards.shared.generated.resources.set_no_expiring
import kards.shared.generated.resources.set_soon
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpirationsScreen(
    navigateBack: () -> Unit,
    onItemClick: (String) -> Unit,
    viewModel: ExpirationsViewModel
) {
    val expirations by viewModel.allExpirations.collectAsState()
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filteredList = when (selectedFilter) {
        "EXPIRED" -> expirations.filter { it.status == ExpiryStatus.EXPIRED }
        "SOON" -> expirations.filter { it.status == ExpiryStatus.EXPIRING_SOON }
        "LATER" -> expirations.filter { it.status == ExpiryStatus.EXPIRING_LATER }
        else -> expirations
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.set_expirations_title)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.set_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == "ALL",
                    onClick = { selectedFilter = "ALL" },
                    label = { Text(stringResource(Res.string.set_filter_all, expirations.size)) }
                )
                FilterChip(
                    selected = selectedFilter == "EXPIRED",
                    onClick = { selectedFilter = "EXPIRED" },
                    label = { Text(stringResource(Res.string.set_expired)) }
                )
                FilterChip(
                    selected = selectedFilter == "SOON",
                    onClick = { selectedFilter = "SOON" },
                    label = { Text(stringResource(Res.string.set_soon)) }
                )
                FilterChip(
                    selected = selectedFilter == "LATER",
                    onClick = { selectedFilter = "LATER" },
                    label = { Text(stringResource(Res.string.set_later)) }
                )
            }

            if (filteredList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.set_no_expiring), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredList) { item ->
                        ExpiryCard(item = item, onClick = { onItemClick(item.navigationRoute) })
                    }
                }
            }
        }
    }
}

@Composable
fun ExpiryCard(item: DocumentExpiryItem, onClick: () -> Unit) {
    val (badgeContainerColor, badgeContentColor) = when (item.status) {
        ExpiryStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        ExpiryStatus.EXPIRING_SOON -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ExpiryStatus.EXPIRING_LATER -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val statusText = when (item.status) {
        ExpiryStatus.EXPIRED -> stringResource(Res.string.set_expired_days_ago, -item.daysRemaining)
        ExpiryStatus.EXPIRING_SOON -> stringResource(Res.string.set_expires_in_days, item.daysRemaining)
        ExpiryStatus.EXPIRING_LATER -> stringResource(Res.string.set_expires_in_days, item.daysRemaining)
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!item.titleAccessory.isNullOrBlank()) {
                        Text(
                            text = item.titleAccessory,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = stringResource(Res.string.set_expiry_label, item.expiryDateStr), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(
                color = badgeContainerColor,
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = statusText,
                    color = badgeContentColor,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
