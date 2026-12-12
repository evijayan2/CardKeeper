package com.impactflowlabs.cardkeeper.ui.item

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.MaskedFieldRow
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.ic_flag_india
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewAadharCardScreen(
    aadharCardId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    onCopyContent: (String, String) -> Unit,
    onDecodeBase64: (String) -> ImageBitmap?,
    onGenerateQrCode: (String) -> ImageBitmap?,
    onShareClick: (() -> Unit)? = null,
    viewModel: ViewItemViewModel
) {
    val aadharCard by viewModel.selectedAadharCard.collectAsState()
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    LaunchedEffect(aadharCardId) { 
        viewModel.loadAadharCard(aadharCardId) 
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Aadhaar Card Details") },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (onShareClick != null) {
                        IconButton(onClick = onShareClick) {
                            Icon(Icons.Default.Share, contentDescription = "Share as PDF")
                        }
                    }
                    IconButton(onClick = { showQrDialog = true }) {
                        Icon(Icons.Default.QrCode, "Show QR")
                    }
                    IconButton(onClick = { onEditClick(aadharCardId) }) {
                        Icon(Icons.Default.Edit, "Edit")
                    }
                    IconButton(onClick = { showDeleteConfirmation = true }) {
                        Icon(Icons.Default.Delete, "Delete")
                    }
                }
            )
        }
    ) { padding ->
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text("Delete Aadhaar Card") },
                text = { Text("Are you sure you want to delete this Aadhaar card?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            aadharCard?.let { viewModel.deleteAadharCard(it) }
                            showDeleteConfirmation = false
                            navigateBack()
                        }
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") }
                }
            )
        }

        aadharCard?.let { card ->
            // QR Code Dialog
            if (showQrDialog && card.qrData != null) {
                AlertDialog(
                    onDismissRequest = { showQrDialog = false },
                    title = { Text("Aadhaar QR Code") },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val qrBitmap = remember(card.qrData) { onGenerateQrCode(card.qrData!!) }
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "Aadhaar QR Code",
                                    modifier = Modifier.size(256.dp)
                                )
                            } else {
                                Text("Unable to generate QR code")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Scan this QR for verification",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showQrDialog = false }) { Text("Close") }
                    }
                )
            } else if (showQrDialog) {
                AlertDialog(
                    onDismissRequest = { showQrDialog = false },
                    title = { Text("No QR Data") },
                    text = { Text("QR data was not scanned for this Aadhaar card.") },
                    confirmButton = {
                        TextButton(onClick = { showQrDialog = false }) { Text("OK") }
                    }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // India Flag Background
                AsyncImage(
                    model = ImageRequest.Builder(platformContext)
                        .data("https://flagcdn.com/w320/in.png")
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.1f,
                    modifier = Modifier.matchParentSize()
                )

                Column(
                    modifier = Modifier.padding(padding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header Card with Aadhaar styling
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                // India Flag
                                Icon(
                                    painter = painterResource(Res.drawable.ic_flag_india),
                                    contentDescription = "India Flag",
                                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(2.dp)),
                                    tint = Color.Unspecified
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Aadhaar",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Unique Identification Authority of India",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            // Aadhaar Number
                            val realNumber = card.uid?.takeIf { it.isNotBlank() } ?: card.maskedAadhaarNumber
                            MaskedFieldRow(
                                label = "Aadhaar Number",
                                value = realNumber,
                                displayFormatter = { raw ->
                                    if (!card.uid.isNullOrBlank()) formatAadhaarNumber(raw) else raw
                                },
                                onCopy = { raw -> onCopyContent(raw, "Aadhaar Number") }
                            )

                            // VID if available
                            if (!card.vid.isNullOrEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                MaskedFieldRow(
                                    label = "VID",
                                    value = card.vid!!,
                                    displayFormatter = { raw -> raw.chunked(4).joinToString(" ") },
                                    onCopy = { raw -> onCopyContent(raw, "VID") }
                                )
                            }
                        }
                    }

                    // Photo and Details Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Photo from QR (Base64)
                        if (card.photoBase64 != null) {
                            val photoBitmap = remember(card.photoBase64) { onDecodeBase64(card.photoBase64!!) }
                            if (photoBitmap != null) {
                                Image(
                                    bitmap = photoBitmap,
                                    contentDescription = "Aadhaar Photo",
                                    modifier = Modifier.size(100.dp).clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }

                        // Name and basic details
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = card.holderName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "DOB: ${card.dob}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Gender: ${card.gender}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    // Scanned Images
                    CardImagePair(
                        frontImagePath = card.frontImagePath,
                        backImagePath = card.backImagePath,
                        onImageClick = { viewModel.setFullScreenImage(it) }
                    )

                    // Address Section
                    SectionHeader("Address")
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = card.address, style = MaterialTheme.typography.bodyMedium)
                            if (!card.pincode.isNullOrEmpty()) {
                                Text(
                                    text = "Pincode: ${card.pincode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Contact Details
                    if (card.email != null || card.mobile != null) {
                        SectionHeader("Contact Details")
                        if (card.mobile != null) {
                            DetailRow("Mobile", card.mobile!!)
                        }
                        if (card.email != null) {
                            DetailRow("Email", card.email!!)
                        }
                    }
                }
            }
        } ?: run {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        
        // Full Screen Image Dialog
        val fullScreenImage by viewModel.fullScreenImage.collectAsState()
        if (fullScreenImage != null) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { viewModel.setFullScreenImage(null) },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black).clickable {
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

private fun formatAadhaarNumber(number: String): String {
    val cleaned = number.replace(" ", "").replace("-", "")
    return cleaned.chunked(4).joinToString(" ")
}
