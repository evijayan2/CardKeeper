package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_barcode_content
import kards.shared.generated.resources.form_gift_card_code_optional
import kards.shared.generated.resources.form_notes_optional
import kards.shared.generated.resources.form_pin_optional
import kards.shared.generated.resources.form_provider_name_hint
import kards.shared.generated.resources.form_qr_code_content
import kards.shared.generated.resources.form_required
import kards.shared.generated.resources.form_scan_code
import kards.shared.generated.resources.form_scan_data
import kards.shared.generated.resources.form_scan_to_populate
import kards.shared.generated.resources.qr_code_format_detected
import kards.shared.generated.resources.save_gift_card
import org.jetbrains.compose.resources.stringResource

class GiftCardFormState(initialItem: GiftCard?) {
    var providerName by mutableStateOf(initialItem?.providerName ?: "")
    var cardNumber by mutableStateOf(initialItem?.cardNumber ?: "")
    var pin by mutableStateOf(initialItem?.pin ?: "")
    var notes by mutableStateOf(initialItem?.notes ?: "")
    
    // Images
    var frontPath by mutableStateOf(initialItem?.frontImagePath)
    var backPath by mutableStateOf(initialItem?.backImagePath)
    var logoPath by mutableStateOf(initialItem?.logoImagePath)
    var hasFrontImage by mutableStateOf(initialItem?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialItem?.backImagePath != null)
    var hasLogoImage by mutableStateOf(initialItem?.logoImagePath != null)

    // Barcode
    var barcode by mutableStateOf(initialItem?.barcode)
    var barcodeFormat by mutableStateOf(initialItem?.barcodeFormat)
    var qrCode by mutableStateOf(initialItem?.qrCode)

    var providerNameError by mutableStateOf(false)
    var cardNumberError by mutableStateOf(false)

    fun validate(): Boolean {
        providerNameError = providerName.isBlank()
        // cardNumberError = cardNumber.isBlank() // Removed validation as per user request
        return !providerNameError
    }
}

@Composable
fun rememberGiftCardFormState(initialItem: GiftCard?): GiftCardFormState {
    return remember(initialItem) { GiftCardFormState(initialItem) }
}

@Composable
fun GiftCardForm(
    state: GiftCardFormState,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onScanBarcode: () -> Unit,
    onSave: () -> Unit,
    onNavigateBack: () -> Unit
) {

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        
        // 1. Top - Image Scan Buttons (Matching FinancialForm)
        CardKeeperScanButtons(
            hasFrontImage = state.hasFrontImage,
            onScanFront = onScanFront,
            hasBackImage = state.hasBackImage,
            onScanBack = onScanBack
        )

        // 2. Provider Name
        CardKeeperTextField(
            value = state.providerName,
            onValueChange = { 
                state.providerName = it 
                state.providerNameError = false
            },
            label = stringResource(Res.string.form_provider_name_hint),
            isError = state.providerNameError,
            supportingText = { if (state.providerNameError) Text(stringResource(Res.string.form_required)) }
        )

        // 3. Card Number (Manual Entry, No Scanner)
        CardKeeperTextField(
            value = state.cardNumber,
            onValueChange = { 
                state.cardNumber = it
                state.cardNumberError = false
            },
            label = stringResource(Res.string.form_gift_card_code_optional),
            isError = state.cardNumberError,
            // supportingText = { if (state.cardNumberError) Text("Required") } // Optional now
        )

        // 4. PIN
        // 4. PIN
        CardKeeperTextField(
            value = state.pin,
            onValueChange = { state.pin = it },
            label = stringResource(Res.string.form_pin_optional)
        )
        
        Spacer(modifier = Modifier.height(8.dp))

        // 5. Scan Data (Barcode/QR)
        Text(stringResource(Res.string.form_scan_data), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        
        CardKeeperTextField(
            value = state.barcode ?: state.qrCode ?: "",
            onValueChange = { 
                // Mostly read-only from scan, but allowing edit if specifically barcode
                state.barcode = it 
            },
            label = if (state.qrCode != null) stringResource(Res.string.form_qr_code_content)
            else stringResource(Res.string.form_barcode_content),
            placeholder = { Text(stringResource(Res.string.form_scan_to_populate)) },
            trailingIcon = {
                IconButton(
                    onClick = onScanBarcode
                ) { Icon(Icons.Filled.PhotoCamera, stringResource(Res.string.form_scan_code)) }
            }
        )
        
        if (state.qrCode != null) {
            Text(
                text = stringResource(Res.string.qr_code_format_detected), 
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        // 6. Notes
        // 6. Notes
        CardKeeperTextField(
            value = state.notes,
            onValueChange = { state.notes = it },
            label = stringResource(Res.string.form_notes_optional),
            minLines = 2
        )
        
        Spacer(modifier = Modifier.height(16.dp))

        CardKeeperSaveButton(
            onClick = { onSave() },
            text = stringResource(Res.string.save_gift_card)
        )
    }
}
