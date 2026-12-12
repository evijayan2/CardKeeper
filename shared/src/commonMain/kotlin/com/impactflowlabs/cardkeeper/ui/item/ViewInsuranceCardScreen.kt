package com.impactflowlabs.cardkeeper.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.MaskedFieldRow
import com.impactflowlabs.cardkeeper.ui.common.formatMaskedValue
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewInsuranceCardScreen(
    card: InsuranceCard,
    onBackClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCopyContent: (String, String) -> Unit,
    onShareClick: (() -> Unit)? = null,
    viewModel: ViewItemViewModel,
    snackbarHostState: SnackbarHostState
) {
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Insurance Details") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (onShareClick != null) {
                        IconButton(onClick = onShareClick) {
                            Icon(Icons.Default.Share, contentDescription = "Share as PDF")
                        }
                    }
                    IconButton(onClick = onEditClick) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { showDeleteConfirmation = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text("Delete Insurance Card") },
                text = { Text("Are you sure you want to delete this insurance card?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteClick()
                            showDeleteConfirmation = false
                        }
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") }
                }
            )
        }

        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header Icon (Using Edit as placeholder if medical icon not available)
                    Icon(
                        imageVector = Icons.Default.Edit, 
                        contentDescription = "Insurance",
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = card.providerName,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    
                    if (!card.planName.isNullOrBlank()) {
                        Text(
                            text = card.planName!!,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Masked Policy Number in Header
                    Text(
                        text = formatMaskedValue(card.policyNumber),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            // Images Side-by-Side
            CardImagePair(
                frontImagePath = card.frontImagePath,
                backImagePath = card.backImagePath,
                onImageClick = { viewModel.setFullScreenImage(it) }
            )

            // Card Details
            SectionHeader("Card Details")
            DetailRow(label = "Type", value = card.type.name)
            if (card.policyNumber.isNotBlank()) {
                MaskedFieldRow(
                    label = "Policy Number",
                    value = card.policyNumber,
                    onCopy = { raw -> onCopyContent(raw, "Policy Number") }
                )
            }
            if (!card.groupNumber.isNullOrBlank()) {
                MaskedFieldRow(
                    label = "Group Number",
                    value = card.groupNumber!!,
                    onCopy = { raw -> onCopyContent(raw, "Group Number") }
                )
            }
            if (!card.memberId.isNullOrBlank()) {
                MaskedFieldRow(
                    label = "Member ID",
                    value = card.memberId!!,
                    onCopy = { raw -> onCopyContent(raw, "Member ID") }
                )
            }
            if (!card.policyHolderName.isNullOrBlank()) {
                DetailRow(label = "Policy Holder", value = card.policyHolderName!!, isCopyable = true, onCopy = { onCopyContent(card.policyHolderName!!, "Policy Holder") })
            }
            if (!card.expiryDate.isNullOrBlank()) {
                DetailRow(label = "Expiry Date", value = card.expiryDate!!)
            }

            // Contact Info
            if (!card.customerServiceNumber.isNullOrBlank() || !card.website.isNullOrBlank()) {
                HorizontalDivider()
                SectionHeader("Contact Info")
                if (!card.customerServiceNumber.isNullOrBlank()) {
                    DetailRow(label = "Customer Service", value = card.customerServiceNumber!!, isCopyable = true, onCopy = { onCopyContent(card.customerServiceNumber!!, "Customer Service Number") })
                }
                if (!card.website.isNullOrBlank()) {
                    DetailRow(label = "Website", value = card.website!!, isCopyable = true, onCopy = { onCopyContent(card.website!!, "Website") })
                }
            }

            // Notes
            if (!card.notes.isNullOrBlank()) {
                HorizontalDivider()
                SectionHeader("Notes")
                Text(card.notes!!, style = MaterialTheme.typography.bodyMedium)
            }
        }
        
        // Full Screen Image Dialog
        val fullScreenImage by viewModel.fullScreenImage.collectAsState()
        if (fullScreenImage != null) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { viewModel.setFullScreenImage(null) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable {
                            viewModel.setFullScreenImage(null)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(platformContext).data(fullScreenImage).build(),
                        contentDescription = "Full Screen",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
fun InsuranceCardImage(path: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val platformContext = LocalPlatformContext.current
    Column(modifier = modifier) {
        AsyncImage(
            model = ImageRequest.Builder(platformContext)
                .data(path)
                .crossfade(true)
                .build(),
            contentDescription = label,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.5f)
                .clickable { onClick() },
            contentScale = ContentScale.Crop
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
