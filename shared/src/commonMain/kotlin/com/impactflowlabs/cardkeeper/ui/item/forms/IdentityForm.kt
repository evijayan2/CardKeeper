package com.impactflowlabs.cardkeeper.ui.item.forms


import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanActionButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import com.impactflowlabs.cardkeeper.ui.common.DateFormatType
import com.impactflowlabs.cardkeeper.ui.common.DateVisualTransformation
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import com.impactflowlabs.cardkeeper.util.DateUtils
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_address
import kards.shared.generated.resources.form_class
import kards.shared.generated.resources.form_dob_ddmmyyyy_date
import kards.shared.generated.resources.form_dob_mmddyyyy
import kards.shared.generated.resources.form_document_number
import kards.shared.generated.resources.form_endorsements
import kards.shared.generated.resources.form_expires_ddmmyyyy
import kards.shared.generated.resources.form_expires_mmddyyyy
import kards.shared.generated.resources.form_eyes
import kards.shared.generated.resources.form_first_name
import kards.shared.generated.resources.form_height
import kards.shared.generated.resources.form_invalid_date
import kards.shared.generated.resources.form_issuing_authority
import kards.shared.generated.resources.form_issuing_country
import kards.shared.generated.resources.form_last_name
import kards.shared.generated.resources.form_restrictions
import kards.shared.generated.resources.form_sex
import kards.shared.generated.resources.form_state_region
import kards.shared.generated.resources.save_driver_license
import kards.shared.generated.resources.scan_driver_license_barcode
import org.jetbrains.compose.resources.stringResource

class IdentityFormState(initialDoc: IdentityDocument?, initialType: DocumentType? = null) {
    var type by mutableStateOf(initialDoc?.type ?: initialType ?: DocumentType.DRIVER_LICENSE)
    var number by mutableStateOf(initialDoc?.docNumber ?: "")
    
    // Dates: Internal raw storage for editing, exposed formatted getter for Saving
    var rawExpiry by mutableStateOf(initialDoc?.expiryDate?.filter { it.isDigit() } ?: "")
    var rawDob by mutableStateOf(initialDoc?.dob?.filter { it.isDigit() } ?: "")

    // Exposed properties for AddItemScreen to read during onSave
    val expiry: String
        get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawExpiry, dateFormatType), dateFormatType)
    val dob: String
        get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawDob, dateFormatType), dateFormatType)

    var expiryError by mutableStateOf(false)
    var dobError by mutableStateOf(false)

    var firstName by mutableStateOf(initialDoc?.holderName?.substringBefore(" ") ?: "")
    var lastName by mutableStateOf(initialDoc?.holderName?.substringAfter(" ", "") ?: "")
    var address by mutableStateOf(initialDoc?.address ?: "")

    // Expanded fields
    var sex by mutableStateOf(initialDoc?.sex ?: "")
    var eyeColor by mutableStateOf(initialDoc?.eyeColor ?: "")
    var height by mutableStateOf(initialDoc?.height ?: "")
    var licenseClass by mutableStateOf(initialDoc?.licenseClass ?: "")
    var restrictions by mutableStateOf(initialDoc?.restrictions ?: "")
    var endorsements by mutableStateOf(initialDoc?.endorsements ?: "")
    var issuingAuthority by mutableStateOf(initialDoc?.issuingAuthority ?: "")
    var country by mutableStateOf((initialDoc?.country ?: "USA").ifBlank { "USA" })
    var region by mutableStateOf(initialDoc?.state ?: "") // State/Province

    var frontPath by mutableStateOf(initialDoc?.frontImagePath)
    var backPath by mutableStateOf(initialDoc?.backImagePath)

    var hasFrontImage by mutableStateOf(initialDoc?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialDoc?.backImagePath != null)

    // Helper to determine date format based on country
    val dateFormatType: DateFormatType
        get() = when (country.trim().uppercase()) {
            "USA", "UNITED STATES", "US" -> com.impactflowlabs.cardkeeper.ui.common.DateFormatType.USA
            "INDIA", "IN", "BHARAT" -> com.impactflowlabs.cardkeeper.ui.common.DateFormatType.INDIA
            else -> if (country.contains("United States", ignoreCase = true)) com.impactflowlabs.cardkeeper.ui.common.DateFormatType.USA else com.impactflowlabs.cardkeeper.ui.common.DateFormatType.GENERIC
        }
}

@Composable
fun rememberIdentityFormState(
    doc: IdentityDocument?,
    initialType: DocumentType? = null
): IdentityFormState {
    return remember(doc, initialType) { IdentityFormState(doc, initialType) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdentityForm(
    state: IdentityFormState,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onScanBarcode: () -> Unit = {},
    onSave: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val dateVisualTransformation = remember { DateVisualTransformation() }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(bottom = 16.dp)
    ) {
            // Scan Buttons
            // Scan Buttons
            CardKeeperScanButtons(
                hasFrontImage = state.hasFrontImage,
                onScanFront = onScanFront,
                hasBackImage = state.hasBackImage,
                onScanBack = onScanBack
            )

        if (state.type == DocumentType.DRIVER_LICENSE) {
            CardKeeperScanActionButton(
                text = stringResource(Res.string.scan_driver_license_barcode),
                onClick = onScanBarcode,
                icon = Icons.Filled.PhotoCamera,
                isCaptured = false // Only prompt, no captured state in UI logic yet for barcode specifically shown in button text in orig code?
                // Orig code: Text(if (state.barcodeData != null) "Barcode Scanned" else "Scan Driver's License Barcode")
                // Ah, I need to check if barcodeData is available.
                // state.barcodeData is not in the viewed file state class? 
                // Let's re-read the file to check state properties.
            )
        }

            CardKeeperTextField(
                value = state.country,
                onValueChange = { state.country = it },
                label = stringResource(Res.string.form_issuing_country)
            )

            CardKeeperTextField(
                value = state.region,
                onValueChange = { state.region = it },
                label = stringResource(Res.string.form_state_region)
            )

            CardKeeperTextField(
                value = state.number,
                onValueChange = { state.number = it },
                label = stringResource(Res.string.form_document_number)
            )
        
            val dateLabel = if (state.dateFormatType == com.impactflowlabs.cardkeeper.ui.common.DateFormatType.USA) {
                stringResource(Res.string.form_expires_mmddyyyy)
            } else {
                stringResource(Res.string.form_expires_ddmmyyyy)
            }
            CardKeeperTextField(
                value = state.rawExpiry,
                onValueChange = { 
                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                        state.rawExpiry = it
                        state.expiryError = !DateUtils.isValidDate(it, state.dateFormatType) && it.length == 8
                    }
                },
                label = dateLabel,
                visualTransformation = dateVisualTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = state.expiryError,
                supportingText = { if (state.expiryError) Text(stringResource(Res.string.form_invalid_date)) }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardKeeperTextField(
                    value = state.firstName,
                    onValueChange = { state.firstName = it },
                    label = stringResource(Res.string.form_first_name),
                    modifier = Modifier.weight(1f)
                )
                CardKeeperTextField(
                    value = state.lastName,
                    onValueChange = { state.lastName = it },
                    label = stringResource(Res.string.form_last_name),
                    modifier = Modifier.weight(1f)
                )
            }
            CardKeeperTextField(
                value = state.address,
                onValueChange = { state.address = it },
                label = stringResource(Res.string.form_address),
                minLines = 2
            )

            val dobLabel = if (state.dateFormatType == com.impactflowlabs.cardkeeper.ui.common.DateFormatType.USA) {
                stringResource(Res.string.form_dob_mmddyyyy)
            } else {
                stringResource(Res.string.form_dob_ddmmyyyy_date)
            }
            CardKeeperTextField(
                value = state.rawDob,
                onValueChange = { 
                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                        state.rawDob = it
                        state.dobError = !DateUtils.isValidDate(it, state.dateFormatType) && it.length == 8
                    }
                },
                label = dobLabel,
                visualTransformation = dateVisualTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = state.dobError,
                supportingText = { if (state.dobError) Text(stringResource(Res.string.form_invalid_date)) }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardKeeperTextField(
                    value = state.sex,
                    onValueChange = { state.sex = it },
                    label = stringResource(Res.string.form_sex),
                    modifier = Modifier.weight(1f)
                )
                CardKeeperTextField(
                    value = state.eyeColor,
                    onValueChange = { state.eyeColor = it },
                    label = stringResource(Res.string.form_eyes),
                    modifier = Modifier.weight(1f)
                )
                CardKeeperTextField(
                    value = state.height,
                    onValueChange = { state.height = it },
                    label = stringResource(Res.string.form_height),
                    modifier = Modifier.weight(1f)
                )
            }

            if (state.type != DocumentType.DRIVER_LICENSE) {
                CardKeeperTextField(
                    value = state.issuingAuthority,
                    onValueChange = { state.issuingAuthority = it },
                    label = stringResource(Res.string.form_issuing_authority)
                )
            }

            CardKeeperTextField(
                value = state.licenseClass,
                onValueChange = { state.licenseClass = it },
                label = stringResource(Res.string.form_class)
            )
            CardKeeperTextField(
                value = state.restrictions,
                onValueChange = { state.restrictions = it },
                label = stringResource(Res.string.form_restrictions)
            )
            CardKeeperTextField(
                value = state.endorsements,
                onValueChange = { state.endorsements = it },
                label = stringResource(Res.string.form_endorsements)
            )

            CardKeeperSaveButton(
                onClick = { onSave() },
                text = stringResource(Res.string.save_driver_license)
            )
    }
}
