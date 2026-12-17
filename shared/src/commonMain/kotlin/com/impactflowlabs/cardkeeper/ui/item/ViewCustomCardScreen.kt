package com.impactflowlabs.cardkeeper.ui.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewer
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewCustomCardScreen(
    customCardId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    onCopyContent: (String, String) -> Unit,
    onShareClick: (() -> Unit)? = null,
    viewModel: ViewItemViewModel,
    organizationFolder: String? = null,
    organizationTags: List<String> = emptyList(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val customCard by viewModel.selectedCustomCard.collectAsState()
    val fullScreenImage by viewModel.fullScreenImage.collectAsState()
    val fullScreenImagePaths by viewModel.fullScreenImagePaths.collectAsState()
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    LaunchedEffect(customCardId) {
        viewModel.loadCustomCard(customCardId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(customCard?.title ?: "Custom Card") },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    customCard?.let { card ->
                        if (onShareClick != null) {
                            IconButton(onClick = onShareClick) {
                                Icon(Icons.Filled.Share, "Share Card")
                            }
                        }
                        IconButton(onClick = { onEditClick(card.id) }) {
                            Icon(Icons.Filled.Edit, "Edit Card")
                        }
                        IconButton(onClick = { showDeleteConfirmation = true }) {
                            Icon(Icons.Filled.Delete, "Delete Card")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text("Delete Custom Card") },
                text = { Text("Are you sure you want to delete this card?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            customCard?.let { viewModel.deleteCustomCard(it) }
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

        val card = customCard
        if (card == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Card not found", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CardImagePair(
                    frontImagePath = card.frontImagePath,
                    backImagePath = card.backImagePath,
                    onImageClick = { path ->
                        viewModel.setFullScreenImage(
                            path,
                            listOfNotNull(card.frontImagePath, card.backImagePath) + card.extraImagePaths
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (CustomCardCategories.normalize(card.category) == CustomCardCategories.TRAVEL && card.extraImagePaths.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Additional pages (${card.extraImagePaths.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        val allImagePaths = listOfNotNull(card.frontImagePath, card.backImagePath) + card.extraImagePaths
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(120.dp)) {
                            itemsIndexed(card.extraImagePaths) { index, path ->
                                AsyncImage(
                                    model = ImageRequest.Builder(platformContext).data(path).crossfade(true).build(),
                                    contentDescription = "Travel page ${index + 1}",
                                    modifier = Modifier.size(90.dp, 120.dp).clickable {
                                        viewModel.setFullScreenImage(path, allImagePaths)
                                    },
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            card.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )

                        HorizontalDivider()

                        DetailRow("Category", card.category)
                        if (!card.name.isNullOrBlank()) {
                            DetailRow("Name", card.name)
                        }
                        if (card.cardNumber.isNotBlank()) {
                            DetailRow(
                                "Card / Document Number",
                                card.cardNumber,
                                isCopyable = true,
                                onCopy = { onCopyContent(card.cardNumber, "Card Number") }
                            )
                        }
                        if (!card.contactNumber.isNullOrBlank()) {
                            DetailRow(
                                "Phone Number",
                                card.contactNumber,
                                isCopyable = true,
                                onCopy = { onCopyContent(card.contactNumber, "Phone Number") }
                            )
                        }
                        if (!card.expiryDate.isNullOrBlank()) {
                            DetailRow("Expiry Date", card.expiryDate)
                        }
                        if (!card.barcode.isNullOrBlank()) {
                            DetailRow(
                                if (card.qrCode != null) "QR Code Content" else "Barcode",
                                card.barcode,
                                isCopyable = true,
                                onCopy = { onCopyContent(card.barcode.orEmpty(), "Barcode") }
                            )
                        }
                        if (!card.notes.isNullOrBlank()) {
                            DetailRow("Notes", card.notes)
                        }
                        if (!organizationFolder.isNullOrBlank()) {
                            DetailRow("Folder", organizationFolder)
                        }
                        if (organizationTags.isNotEmpty()) {
                            DetailRow("Tags", organizationTags.joinToString(", "))
                        }
                    }
                }
            }
        }

        if (fullScreenImage != null && fullScreenImagePaths.isNotEmpty()) {
            FullScreenImageViewer(
                images = fullScreenImagePaths,
                initialImage = fullScreenImage,
                onDismiss = { viewModel.setFullScreenImage(null) }
            )
        }
    }
}
