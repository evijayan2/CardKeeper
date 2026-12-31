package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import com.impactflowlabs.cardkeeper.ui.common.DateFormatType
import com.impactflowlabs.cardkeeper.ui.common.DateVisualTransformation
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import com.impactflowlabs.cardkeeper.util.DateUtils
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_dob_ddmmyyyy_date
import kards.shared.generated.resources.form_father_name
import kards.shared.generated.resources.form_invalid_date
import kards.shared.generated.resources.form_name_as_pan
import kards.shared.generated.resources.form_pan_format
import kards.shared.generated.resources.form_pan_invalid
import kards.shared.generated.resources.form_pan_number
import kards.shared.generated.resources.save_pan_card
import org.jetbrains.compose.resources.stringResource

class PanCardFormState(initialCard: PanCard?) {
    var panNumber by mutableStateOf(initialCard?.panNumber ?: "")
    var holderName by mutableStateOf(initialCard?.holderName ?: "")
    var fatherName by mutableStateOf(initialCard?.fatherName ?: "")
    
    // Date: Internal raw storage for editing
    var rawDob by mutableStateOf(initialCard?.dob?.filter { it.isDigit() } ?: "")
    
    // Exposed property for AddItemScreen to read during onSave
    val dob: String
        get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawDob, DateFormatType.INDIA), DateFormatType.INDIA)
    
    var dobError by mutableStateOf(false)
    var panError by mutableStateOf(false)

    var frontPath by mutableStateOf(initialCard?.frontImagePath)
    var backPath by mutableStateOf(initialCard?.backImagePath)

    var hasFrontImage by mutableStateOf(initialCard?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialCard?.backImagePath != null)

    // Validate PAN format: ABCDE1234F
    fun validatePan(): Boolean {
        val panRegex = Regex("^[A-Z]{5}[0-9]{4}[A-Z]$")
        val isValid = panNumber.matches(panRegex)
        panError = !isValid && panNumber.isNotEmpty()
        return isValid
    }
}

@Composable
fun rememberPanCardFormState(card: PanCard?): PanCardFormState {
    return remember(card) { PanCardFormState(card) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanCardForm(
    state: PanCardFormState,
    onScanOcr: () -> Unit,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onSave: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val dateVisualTransformation = remember { DateVisualTransformation() }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(bottom = 16.dp)
    ) {


        // Image Scan Buttons
        CardKeeperScanButtons(
            hasFrontImage = state.hasFrontImage,
            onScanFront = onScanFront,
            hasBackImage = state.hasBackImage,
            onScanBack = onScanBack
        )

        // PAN Number
        CardKeeperTextField(
            value = state.panNumber,
            onValueChange = { 
                // Convert to uppercase and limit to 10 characters
                val formatted = it.uppercase().take(10)
                state.panNumber = formatted
                state.validatePan()
            },
            label = stringResource(Res.string.form_pan_number),
            placeholder = { Text("ABCDE1234F") },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                capitalization = KeyboardCapitalization.Characters
            ),
            isError = state.panError,
            supportingText = { 
                if (state.panError) {
                    Text(stringResource(Res.string.form_pan_invalid))
                } else {
                    Text(stringResource(Res.string.form_pan_format))
                }
            }
        )

        // Holder Name
        CardKeeperTextField(
            value = state.holderName,
            onValueChange = { state.holderName = it },
            label = stringResource(Res.string.form_name_as_pan)
        )

        // Father's Name
        CardKeeperTextField(
            value = state.fatherName,
            onValueChange = { state.fatherName = it },
            label = stringResource(Res.string.form_father_name)
        )

        // Date of Birth (India format: DD/MM/YYYY)
        CardKeeperTextField(
            value = state.rawDob,
            onValueChange = { 
                if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                    state.rawDob = it
                    state.dobError = !DateUtils.isValidDate(it, DateFormatType.INDIA) && it.length == 8
                }
            },
            label = stringResource(Res.string.form_dob_ddmmyyyy_date),
            visualTransformation = dateVisualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = state.dobError,
            supportingText = { if (state.dobError) Text(stringResource(Res.string.form_invalid_date)) }
        )

        // Save Button
        CardKeeperSaveButton(
            onClick = {
                if (state.validatePan() || state.panNumber.isEmpty()) {
                    onSave()
                }
            },
            text = stringResource(Res.string.save_pan_card),
            enabled = state.panNumber.isNotEmpty() && state.holderName.isNotEmpty()
        )
    }
}
