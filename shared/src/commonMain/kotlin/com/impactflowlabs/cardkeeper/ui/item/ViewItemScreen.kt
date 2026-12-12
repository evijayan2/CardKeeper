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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.ui.common.CardImagePair
import com.impactflowlabs.cardkeeper.ui.common.FullScreenImageViewer
import com.impactflowlabs.cardkeeper.ui.common.MaskedFieldRow
import com.impactflowlabs.cardkeeper.ui.common.formatMaskedValue
import com.impactflowlabs.cardkeeper.ui.common.selectContrastInk
import com.impactflowlabs.cardkeeper.ui.theme.CardNumberTextStyle
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel
import com.impactflowlabs.cardkeeper.util.LogoUtils

// import com.impactflowlabs.cardkeeper.R // Removed Android R class

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewItemScreen(
    itemId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    onCopyContent: (String, String) -> Unit, // content, label for message
    onLaunchUrl: (String) -> Unit,
    onDialNumber: (String) -> Unit,
    barcodeContent: @Composable (String, Int?) -> Unit, // content, format
    onShareClick: (() -> Unit)? = null,
    viewModel: ViewItemViewModel
) {
    LaunchedEffect(itemId) { viewModel.loadAccount(itemId) }

    val account by viewModel.selectedAccount.collectAsState()
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(account?.institutionName ?: "Details") },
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
                    IconButton(onClick = { account?.let { onEditClick(it.id) } }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { showDeleteConfirmation = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text("Delete Account") },
                text = { Text("Are you sure you want to delete this account?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            account?.let { viewModel.deleteAccount(it) }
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
            modifier = Modifier.padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            account?.let { acc ->
                // Header Card
                val cardColor = getAccountColor(acc)
                val contentColor = selectContrastInk(cardColor)

                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = cardColor,
                        contentColor = contentColor
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Top Row: Institution + Type
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Institution Logo
                            val instLogoUrl = LogoUtils.getInstitutionLogoUrl(acc.institutionName)
                            if (instLogoUrl != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(platformContext)
                                        .data(instLogoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = acc.institutionName,
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        acc.institutionName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    // Card Network Logo
                                    val dynamicLogoUrl = LogoUtils.getCardNetworkLogoUrl(acc.cardNetwork)
                                    if (dynamicLogoUrl != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(platformContext)
                                                .data(dynamicLogoUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = acc.cardNetwork,
                                            modifier = Modifier.width(40.dp).height(24.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    } 
                                    // TODO: Local resources for network logos (R.drawable...) need KMP resources
                                }
                                Text(
                                    acc.type.name.replace("_", " "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentColor.copy(alpha = 0.8f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Middle: Account Number (masked by default) + Reveal & Copy Buttons
                        var headerNumberRevealed by remember(acc.id, acc.number) { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (headerNumberRevealed) {
                                    acc.number.filterNot { it.isWhitespace() }.chunked(4).joinToString(" ")
                                } else {
                                    formatMaskedValue(acc.number)
                                },
                                style = CardNumberTextStyle,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { headerNumberRevealed = !headerNumberRevealed },
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (headerNumberRevealed) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = if (headerNumberRevealed) {
                                        "Hide Account Number"
                                    } else {
                                        "Reveal Account Number"
                                    },
                                    tint = contentColor
                                )
                            }
                            IconButton(
                                onClick = { onCopyContent(acc.number, "Account Number") },
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy Account Number",
                                    tint = contentColor
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Bottom Row: Holder
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    acc.holderName.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!acc.expiryDate.isNullOrBlank()) {
                                    Text(
                                        text = "VALID THRU ${acc.expiryDate}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = contentColor.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Images
                CardImagePair(
                    frontImagePath = acc.frontImagePath,
                    backImagePath = acc.backImagePath,
                    onImageClick = { clicked ->
                        viewModel.setFullScreenImage(
                            clicked,
                            listOf(acc.frontImagePath, acc.backImagePath).filterNotNull()
                        )
                    }
                )
                
                // Shop Logo
                acc.logoImagePath?.let { path ->
                     Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                          AsyncImage(
                              model = ImageRequest.Builder(platformContext).data(path).build(),
                              contentDescription = "Shop Logo",
                              modifier = Modifier.height(100.dp).fillMaxWidth().padding(bottom = 16.dp),
                              contentScale = ContentScale.Fit
                          )
                     }
                }

                // Barcode Section
                acc.barcode?.takeIf { it.isNotEmpty() }?.let { barcodeVal ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            viewModel.setFullScreenImage("BARCODE:$barcodeVal")
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Barcode", style = MaterialTheme.typography.labelSmall)
                            
                            // Delegates barcode rendering to platform
                            barcodeContent(barcodeVal, acc.barcodeFormat ?: 0)
                            
                            Text( "Tap to view full screen", style = MaterialTheme.typography.bodySmall )
                            Spacer(modifier = Modifier.height(16.dp))
                            MaskedFieldRow(
                                label = "Barcode",
                                value = barcodeVal,
                                onCopy = { raw -> onCopyContent(raw, "Barcode") }
                            )
                        }
                    }
                }

                // Details Section
                if (acc.type != AccountType.REWARDS_CARD) {
                    Text("Account Details", style = MaterialTheme.typography.titleMedium)
                }

                // Number (Masked by default, Copyable)
                if (acc.type != AccountType.REWARDS_CARD) {
                    MaskedFieldRow(
                        label = "Number",
                        value = acc.number,
                        displayFormatter = { it.filterNot { ch -> ch.isWhitespace() }.chunked(4).joinToString(" ") },
                        onCopy = { raw -> onCopyContent(raw, "Number") }
                    )
                }

                acc.cvv?.takeIf { it.isNotBlank() }?.let { cvv ->
                    MaskedFieldRow(
                        label = "CVV",
                        value = cvv,
                        onCopy = { raw -> onCopyContent(raw, "CVV") }
                    )
                }
                acc.cardPin?.takeIf { it.isNotBlank() }?.let { pin ->
                    MaskedFieldRow(
                        label = "PIN",
                        value = pin,
                        onCopy = { raw -> onCopyContent(raw, "PIN") }
                    )
                }
                
                acc.expiryDate?.let { DetailRow(label = "Expiry", value = it.toString()) }
                acc.holderName.takeIf { it.isNotEmpty() }?.let { DetailRow(label = "Holder Name", value = it) }
                acc.linkedPhoneNumber?.takeIf { it.isNotEmpty() }?.let { 
                    DetailRow(label = "Linked Phone", value = it, isCopyable = true, onCopy = { onCopyContent(it, "Phone") }) 
                }

                if (acc.type == AccountType.BANK_ACCOUNT) {
                     acc.routingNumber?.takeIf { it.isNotEmpty() }?.let {
                         DetailRow(label = "Routing Number", value = it, isCopyable = true, onCopy = { onCopyContent(it, "Routing") })
                     }
                     acc.ifscCode?.takeIf { it.isNotEmpty() }?.let {
                         DetailRow(label = "IFSC Code", value = it, isCopyable = true, onCopy = { onCopyContent(it, "IFSC") })
                     }
                     acc.swiftCode?.takeIf { it.isNotEmpty() }?.let {
                         DetailRow(label = "SWIFT Code", value = it, isCopyable = true, onCopy = { onCopyContent(it, "SWIFT") })
                     }
                     acc.wireNumber?.takeIf { it.isNotEmpty() }?.let {
                         DetailRow(label = "Wire Number", value = it, isCopyable = true, onCopy = { onCopyContent(it, "Wire") })
                     }
                     acc.branchAddress?.takeIf { it.isNotEmpty() }?.let {
                         DetailRow(label = "Branch Address", value = it, isCopyable = true, onCopy = { onCopyContent(it, "Address") })
                     }
                }

                // Actions
                acc.lostCardContactNumber?.takeIf { it.isNotEmpty() }?.let { phone ->
                    Button(
                        onClick = { onDialNumber(phone) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.Call, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Call Support")
                    }
                }

                if (acc.type == AccountType.BANK_ACCOUNT) {
                    acc.branchContactNumber?.takeIf { it.isNotEmpty() }?.let { phone ->
                         Button(
                            onClick = { onDialNumber(phone) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.Call, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Call Bank")
                        }
                    }
                    acc.bankWebUrl?.takeIf { it.isNotEmpty() }?.let { url ->
                        val finalUrl = if (!url.startsWith("http")) "https://$url" else url
                        Button(
                            onClick = { onLaunchUrl(finalUrl) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Filled.Visibility, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Visit Website")
                        }
                    }
                }
                
                // Full Screen Dialog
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
                             modifier = Modifier.fillMaxSize().background(Color.Black).clickable { viewModel.setFullScreenImage(null) },
                             contentAlignment = Alignment.Center
                         ) {
                             if (fullScreenImage!!.startsWith("BARCODE:")) {
                                 val code = fullScreenImage!!.substring(8)
                                 // We need to render this full screen. 
                                 // Our barcodeContent lambda might not be styled for full screen.
                                 // But we can wrap it.
                                 Box(modifier = Modifier.fillMaxWidth().height(300.dp).background(Color.White).padding(16.dp)) {
                                     barcodeContent(code, acc.barcodeFormat ?: 0)
                                 }
                             } else {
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

                acc.notes?.takeIf { it.isNotEmpty() }?.let {
                    Text("Notes", style = MaterialTheme.typography.titleMedium)
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}


@Composable
fun DetailRow(
    label: String, 
    value: String, 
    isCopyable: Boolean = false, 
    onCopy: (() -> Unit)? = null, 
    fontFamily: FontFamily? = null
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.bodyLarge, fontFamily = fontFamily, modifier = Modifier.weight(1f))
            if (isCopyable && onCopy != null) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, "Copy", modifier = Modifier.size(20.dp))
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun getAccountColor(account: FinancialAccount): Color {
    if (account.colorTheme != null) {
        return Color(account.colorTheme)
    }
    // LogoUtils is shared
    val brandColor = LogoUtils.getBrandColor(account.institutionName, account.cardNetwork)
    if (brandColor != null) {
        return Color(brandColor)
    }
    return when (account.type) {
        AccountType.CREDIT_CARD, AccountType.DEBIT_CARD -> Color(0xFF2C3E50)
        AccountType.BANK_ACCOUNT -> Color(0xFFF8F9FA)
        else -> Color.White // Fallback
    }
}
