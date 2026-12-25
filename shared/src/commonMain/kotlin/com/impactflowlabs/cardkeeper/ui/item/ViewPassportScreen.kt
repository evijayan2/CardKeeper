package com.impactflowlabs.cardkeeper.ui.item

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewer
import com.impactflowlabs.cardkeeper.ui.common.MaskedFieldRow
import com.impactflowlabs.cardkeeper.ui.common.formatMaskedValue
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.ic_flag_india
import kards.shared.generated.resources.ic_flag_usa
import org.jetbrains.compose.resources.painterResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewPassportScreen(
    passportId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    onCopyContent: (String, String) -> Unit,
    onShareClick: (() -> Unit)? = null,
    viewModel: ViewItemViewModel
) {
    val passport by viewModel.selectedPassport.collectAsState()
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    LaunchedEffect(passportId) { 
        viewModel.loadPassport(passportId) 
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    com.impactflowlabs.cardkeeper.ui.common.RegionTaggedTitle(
                        title = "Passport Details",
                        regionTag = com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag(passport?.countryCode)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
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
                    IconButton(onClick = { onEditClick(passportId) }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { showDeleteConfirmation = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                    }
                }
            )
        }
    ) { padding ->
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text("Delete Passport") },
                text = { Text("Are you sure you want to delete this passport?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            passport?.let { viewModel.deletePassport(it) }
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
        
        Column(
            modifier = Modifier.padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            passport?.let { pass ->
                // Header Card with Flag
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
                        // Flag (Online via FlagCDN)
                        val countryCode = pass.countryCode.lowercase()
                        val flagUrl = when (countryCode) {
                            "usa", "us" -> "https://flagcdn.com/w160/us.png"
                            "ind", "in", "india" -> "https://flagcdn.com/w160/in.png"
                            else -> if (countryCode.length == 2) "https://flagcdn.com/w160/$countryCode.png" else null
                        }

                        if (flagUrl != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(platformContext)
                                    .data(flagUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Country Flag",
                                placeholder = painterResource(Res.drawable.ic_flag_usa),
                                error = painterResource(Res.drawable.ic_flag_usa),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        } else {
                            // Fallback to local
                            val flagRes = when (pass.countryCode.uppercase()) {
                                "USA", "US" -> Res.drawable.ic_flag_usa
                                "IND", "IN", "INDIA" -> Res.drawable.ic_flag_india
                                else -> null
                            }

                            if (flagRes != null) {
                                Icon(
                                    painter = painterResource(flagRes),
                                    contentDescription = "Country Flag",
                                    modifier = Modifier.size(48.dp),
                                    tint = Color.Unspecified
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }

                        Text(
                            text = "Passport (${pass.countryCode})",
                            style = MaterialTheme.typography.headlineSmall
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Masked Passport Number in Header
                        Text(
                            text = formatMaskedValue(pass.passportNumber),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }

                val visaPagePaths = pass.extraImagePaths.filter(String::isNotBlank)

                // Images Side-by-Side
                CardImagePair(
                    frontImagePath = pass.frontImagePath,
                    backImagePath = pass.backImagePath,
                    onImageClick = { clicked ->
                        viewModel.setFullScreenImage(
                            clicked,
                            listOf(pass.frontImagePath, pass.backImagePath).filterNotNull() + visaPagePaths
                        )
                    }
                )

                // Visa & Stamping Pages
                if (visaPagePaths.isNotEmpty()) {
                    SectionHeader("Visa & Stamping Pages (${visaPagePaths.size})")
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().height(140.dp)
                    ) {
                        items(visaPagePaths.size) { index ->
                            val path = visaPagePaths[index]
                            Column(
                                modifier = Modifier.size(100.dp, 140.dp).clickable {
                                    viewModel.setFullScreenImage(
                                        path,
                                        listOf(pass.frontImagePath, pass.backImagePath).filterNotNull() + visaPagePaths
                                    )
                                }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(platformContext).data(path).crossfade(true).build(),
                                    contentDescription = "Visa Page ${index + 1}",
                                    modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Page ${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                )
                            }
                        }
                    }
                }

                if (pass.passportNumber.isNotBlank()) {
                    MaskedFieldRow(
                        label = "Passport Number",
                        value = pass.passportNumber,
                        onCopy = { raw -> onCopyContent(raw, "Passport Number") }
                    )
                }

                // Personal Details
                SectionHeader("Personal Details")
                DetailRow("Surname", pass.surname)
                DetailRow("Given Names", pass.givenNames)
                DetailRow("Nationality", pass.nationality)
                DetailRow("Date of Birth", pass.dob)
                DetailRow("Sex", pass.sex)
                DetailRow("Place of Birth", pass.placeOfBirth)

                // Passport Details
                SectionHeader("Passport Details")
                DetailRow("Date of Issue", pass.dateOfIssue)
                DetailRow("Date of Expiry", pass.dateOfExpiry)
                DetailRow("Place of Issue", pass.placeOfIssue)
                DetailRow("Authority", pass.authority)

                // Additional Details
                if (!pass.fatherName.isNullOrEmpty() ||
                    !pass.motherName.isNullOrEmpty() ||
                    !pass.spouseName.isNullOrEmpty() ||
                    !pass.address.isNullOrEmpty() ||
                    !pass.fileNumber.isNullOrEmpty()
                ) {
                    HorizontalDivider()
                    SectionHeader("Additional Details")

                    DetailRow("Father's Name", pass.fatherName)
                    DetailRow("Mother's Name", pass.motherName)
                    DetailRow("Spouse's Name", pass.spouseName)
                    DetailRow("File Number", pass.fileNumber)
                    DetailRow("Address", pass.address)
                }
            } ?: run {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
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
        }
    }
}

@Composable
fun PassportImage(path: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val platformContext = LocalPlatformContext.current
    Column(modifier = modifier) {
        AsyncImage(
            model = ImageRequest.Builder(platformContext)
                .data(path)
                .crossfade(true)
                .build(),
            contentDescription = label,
            modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clickable { onClick() },
            contentScale = ContentScale.Crop
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
