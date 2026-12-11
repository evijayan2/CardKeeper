package com.vijay.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vijay.cardkeeper.ui.viewmodel.DocumentExpiryItem
import com.vijay.cardkeeper.ui.viewmodel.ExpiryStatus
import com.vijay.cardkeeper.ui.viewmodel.ExpirationsViewModel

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
        "VALID" -> expirations.filter { it.status == ExpiryStatus.VALID }
        else -> expirations
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Expirations & Renewals") },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                    label = { Text("All (${expirations.size})") }
                )
                FilterChip(
                    selected = selectedFilter == "EXPIRED",
                    onClick = { selectedFilter = "EXPIRED" },
                    label = { Text("Expired") }
                )
                FilterChip(
                    selected = selectedFilter == "SOON",
                    onClick = { selectedFilter = "SOON" },
                    label = { Text("Soon") }
                )
                FilterChip(
                    selected = selectedFilter == "LATER",
                    onClick = { selectedFilter = "LATER" },
                    label = { Text("Later") }
                )
                FilterChip(
                    selected = selectedFilter == "VALID",
                    onClick = { selectedFilter = "VALID" },
                    label = { Text("Valid") }
                )
            }

            if (filteredList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No documents found for this filter.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val badgeColor = when (item.status) {
        ExpiryStatus.EXPIRED -> Color(0xFFD32F2F)
        ExpiryStatus.EXPIRING_SOON -> Color(0xFFF57C00)
        ExpiryStatus.EXPIRING_LATER -> Color(0xFFFBC02D)
        ExpiryStatus.VALID -> Color(0xFF388E3C)
    }

    val statusText = when (item.status) {
        ExpiryStatus.EXPIRED -> "Expired ${-item.daysRemaining} days ago"
        ExpiryStatus.EXPIRING_SOON -> "Expires in ${item.daysRemaining} days"
        ExpiryStatus.EXPIRING_LATER -> "Expires in ${item.daysRemaining} days"
        ExpiryStatus.VALID -> "Valid (${item.daysRemaining} days left)"
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = item.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "Expiry: ${item.expiryDateStr}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(
                color = badgeColor.copy(alpha = 0.2f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = statusText,
                    color = badgeColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
