package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField

class CustomCardFormState(initialItem: CustomCard?) {
    var title by mutableStateOf(initialItem?.title ?: "")
    var name by mutableStateOf(initialItem?.name ?: "")
    var category by mutableStateOf(CustomCardCategories.normalize(initialItem?.category))
    var cardNumber by mutableStateOf(initialItem?.cardNumber ?: "")
    var contactNumber by mutableStateOf(initialItem?.contactNumber ?: "")
    var expiryDate by mutableStateOf(initialItem?.expiryDate ?: "")
    var notes by mutableStateOf(initialItem?.notes ?: "")

    // Images
    var frontPath by mutableStateOf(initialItem?.frontImagePath)
    var backPath by mutableStateOf(initialItem?.backImagePath)
    var extraImagePaths by mutableStateOf(initialItem?.extraImagePaths ?: emptyList())
    var hasFrontImage by mutableStateOf(initialItem?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialItem?.backImagePath != null)

    // Barcode
    var barcode by mutableStateOf(initialItem?.barcode)
    var barcodeFormat by mutableStateOf(initialItem?.barcodeFormat)
    var qrCode by mutableStateOf(initialItem?.qrCode)

    var titleError by mutableStateOf(false)

    fun validate(): Boolean {
        titleError = title.isBlank()
        return !titleError
    }
}

@Composable
fun rememberCustomCardFormState(initialItem: CustomCard?): CustomCardFormState {
    return remember(initialItem) { CustomCardFormState(initialItem) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomCardForm(
    state: CustomCardFormState,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onScanExtraPage: () -> Unit,
    onRemoveExtraPage: (String) -> Unit,
    onScanBarcode: () -> Unit,
    onSave: () -> Unit,
    onNavigateBack: () -> Unit
) {
    // Only the four high-level categories; custom cards are shown under the matching Home tab.
    val categories = CustomCardCategories.all
    var categoryExpanded by remember { mutableStateOf(false) }
    val platformContext = LocalPlatformContext.current

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {

        // 1. Scan Buttons
        CardKeeperScanButtons(
            hasFrontImage = state.hasFrontImage,
            onScanFront = onScanFront,
            hasBackImage = state.hasBackImage,
            onScanBack = onScanBack
        )

        // 2. Custom Title
        CardKeeperTextField(
            value = state.title,
            onValueChange = {
                state.title = it
                state.titleError = false
            },
            label = "Card Title (e.g., India Ration Card, Voter ID)",
            isError = state.titleError,
            supportingText = { if (state.titleError) Text("Title is required") }
        )

        CardKeeperTextField(
            value = state.name,
            onValueChange = { state.name = it },
            label = "Name (Optional)"
        )

        // 3. Category — one of the four high-level categories (no free text).
        // Use a plain DropdownMenu instead of ExposedDropdownMenuBox: the shared module and the
        // app compile against different Material3 versions, and ExposedDropdownMenuBox's ABI
        // differs between them (NoSuchMethodError at runtime).
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.category,
                onValueChange = {},
                label = { Text("Category") },
                readOnly = true,
                trailingIcon = {
                    IconButton(onClick = { categoryExpanded = true }) {
                        Icon(Icons.Filled.ArrowDropDown, "Category options")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            DropdownMenu(
                expanded = categoryExpanded,
                onDismissRequest = { categoryExpanded = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category) },
                        onClick = {
                            state.category = category
                            categoryExpanded = false
                        }
                    )
                }
            }
        }

        if (state.category == CustomCardCategories.TRAVEL) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Additional pages (${state.extraImagePaths.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Button(onClick = onScanExtraPage) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                            Text("Add Page")
                        }
                    }
                    if (state.extraImagePaths.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(120.dp)) {
                            itemsIndexed(state.extraImagePaths) { index, path ->
                                Box(modifier = Modifier.size(90.dp, 120.dp)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(platformContext).data(path).crossfade(true).build(),
                                        contentDescription = "Travel page ${index + 1}",
                                        modifier = Modifier.fillMaxWidth().height(120.dp),
                                        contentScale = ContentScale.Crop
                                    )
                                    IconButton(
                                        onClick = { onRemoveExtraPage(path) },
                                        modifier = Modifier.align(Alignment.TopEnd).size(28.dp).background(Color.Black.copy(alpha = 0.5f))
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete page", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Text("No additional pages scanned yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 4. Card Number / Identifier
        CardKeeperTextField(
            value = state.cardNumber,
            onValueChange = { state.cardNumber = it },
            label = "Card / Document Number (Optional)"
        )

        // 5. Contact Number
        CardKeeperTextField(
            value = state.contactNumber,
            onValueChange = { state.contactNumber = it },
            label = "Phone Number (Optional)"
        )

        // 6. Expiry Date
        CardKeeperTextField(
            value = state.expiryDate,
            onValueChange = { state.expiryDate = it },
            label = "Expiry Date (Optional, e.g., MM/YY or YYYY-MM-DD)"
        )

        // 7. Scan Data (Barcode/QR)
        Text("Scan data", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)

        CardKeeperTextField(
            value = state.barcode ?: state.qrCode ?: "",
            onValueChange = { state.barcode = it },
            label = if (state.qrCode != null) "QR Code Content" else "Barcode Content",
            placeholder = { Text("Scan to populate") },
            trailingIcon = {
                IconButton(onClick = onScanBarcode) {
                    Icon(Icons.Filled.PhotoCamera, "Scan Code")
                }
            }
        )

        // 8. Notes
        CardKeeperTextField(
            value = state.notes,
            onValueChange = { state.notes = it },
            label = "Notes (Optional)",
            minLines = 2
        )

        Spacer(modifier = Modifier.height(16.dp))

        CardKeeperSaveButton(
            onClick = { onSave() },
            text = "Save Custom Card"
        )
    }
}
