package com.impactflowlabs.cardkeeper.ui.item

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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewer
import com.impactflowlabs.cardkeeper.ui.common.MaskedFieldRow
import com.impactflowlabs.cardkeeper.ui.common.shouldShowCardImagePair
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel
import com.impactflowlabs.cardkeeper.util.LogoUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewGiftCardScreen(
    giftCardId: Int,
    navigateBack: () -> Unit,
    onEdit: (Int) -> Unit,
    onCopyContent: (String, String) -> Unit, // content, label for message
    qrCodeContent: @Composable (String) -> Unit,
    barcodeContent: @Composable (String, Int?) -> Unit, // content, format
    onShareClick: (() -> Unit)? = null,
    viewModel: ViewItemViewModel,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val giftCard by viewModel.selectedGiftCard.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    LaunchedEffect(giftCardId) {
        viewModel.loadGiftCard(giftCardId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(giftCard?.providerName ?: "Gift Card") },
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
                    IconButton(onClick = { onEdit(giftCardId) }) {
                        Icon(Icons.Default.Edit, "Edit")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, "Delete")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            giftCard?.let { card ->
                
                // 1. Header Card (Logo + Name)
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Shop Logo
                        if (card.logoImagePath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(platformContext)
                                    .data(card.logoImagePath)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Logo",
                                modifier = Modifier.height(80.dp).fillMaxWidth(),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        } else {
                            // Dynamic Logo Fallback
                            val dynamicLogoUrl = LogoUtils.getInstitutionLogoUrl(card.providerName)
                            if (dynamicLogoUrl != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(platformContext)
                                        .data(dynamicLogoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Logo",
                                    modifier = Modifier.height(80.dp).fillMaxWidth(),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }

                        Text(
                            text = card.providerName,
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Gift Card",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // 2. Barcode / QR Section - Prominent
                if (!card.barcode.isNullOrEmpty() || !card.qrCode.isNullOrEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (!card.qrCode.isNullOrEmpty()) {
                                viewModel.setFullScreenImage("QR:${card.qrCode}")
                            } else {
                                viewModel.setFullScreenImage("BARCODE:${card.barcode}")
                            }
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (!card.qrCode.isNullOrEmpty()) "QR Code" else "Barcode", 
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            if (!card.qrCode.isNullOrEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    qrCodeContent(card.qrCode!!)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                
                                MaskedFieldRow(
                                    label = "QR Code",
                                    value = card.qrCode!!.trim(),
                                    onCopy = { raw -> onCopyContent(raw.trim(), "QR Code") }
                                )

                            } else if (!card.barcode.isNullOrEmpty()) {
                                barcodeContent(card.barcode!!, card.barcodeFormat)
                                Spacer(modifier = Modifier.height(8.dp))

                                MaskedFieldRow(
                                    label = "Barcode",
                                    value = card.barcode!!.trim(),
                                    onCopy = { raw -> onCopyContent(raw.trim(), "Barcode") }
                                )
                            }
                        }
                    }
                }

                // 3. Details Card
                if (card.cardNumber.isNotBlank() || !card.pin.isNullOrEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Card details", style = MaterialTheme.typography.titleSmall)
                            if (card.cardNumber.isNotBlank()) {
                                MaskedFieldRow(
                                    label = "Gift Card Code",
                                    value = card.cardNumber,
                                    onCopy = { raw -> onCopyContent(raw, "Gift Card Code") }
                                )
                            }
                            if (!card.pin.isNullOrEmpty()) {
                                MaskedFieldRow(
                                    label = "PIN",
                                    value = card.pin!!,
                                    onCopy = { raw -> onCopyContent(raw, "PIN") }
                                )
                            }
                        }
                    }
                }

                // 4. Notes
                if (!card.notes.isNullOrEmpty()) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Notes", style = MaterialTheme.typography.titleSmall)
                            Text(text = card.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                // 5. Images Thumbnail Row
                if (shouldShowCardImagePair(card.frontImagePath, card.backImagePath)) {
                    Text("Card images", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    CardImagePair(
                        frontImagePath = card.frontImagePath,
                        backImagePath = card.backImagePath,
                        onImageClick = { clicked ->
                            viewModel.setFullScreenImage(
                                clicked,
                                listOf(card.frontImagePath, card.backImagePath).filterNotNull()
                            )
                        }
                    )
                }

                // Full Screen Image Dialog
                val fullScreenImage by viewModel.fullScreenImage.collectAsState()
                val fullScreenImagePaths by viewModel.fullScreenImagePaths.collectAsState()
                if (fullScreenImage != null && fullScreenImagePaths.isNotEmpty()) {
                    FullScreenImageViewer(
                        images = fullScreenImagePaths,
                        initialImage = fullScreenImage,
                        onDismiss = { viewModel.setFullScreenImage(null) }
                    )
                } else if (fullScreenImage != null) {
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
                            when {
                                fullScreenImage!!.startsWith("QR:") -> {
                                    val code = fullScreenImage!!.substring(3)
                                    Box(modifier = Modifier.fillMaxWidth().height(300.dp).background(Color.White).padding(16.dp)) {
                                        qrCodeContent(code)
                                    }
                                }
                                fullScreenImage!!.startsWith("BARCODE:") -> {
                                    val code = fullScreenImage!!.substring(8)
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(modifier = Modifier.fillMaxWidth().height(300.dp).background(Color.White).padding(16.dp)) {
                                            barcodeContent(code, card.barcodeFormat)
                                        }
                                        Spacer(modifier = Modifier.height(32.dp))
                                        Text(
                                            text = code.trim(),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = Color.White,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }

            } ?: run {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Loading...")
                }
            }
        }

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text("Delete Gift Card?") },
                text = { Text("Are you sure you want to delete this gift card? This action cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.deleteGiftCard(giftCard!!)
                        showDeleteDialog = false
                        navigateBack()
                    }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
