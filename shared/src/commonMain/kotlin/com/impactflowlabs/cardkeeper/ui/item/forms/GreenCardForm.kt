package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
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
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import com.impactflowlabs.cardkeeper.ui.common.DateFormatType
import com.impactflowlabs.cardkeeper.ui.common.DateVisualTransformation
import com.impactflowlabs.cardkeeper.util.DateUtils
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_card_expires_mmddyyyy
import kards.shared.generated.resources.form_category
import kards.shared.generated.resources.form_country_of_birth
import kards.shared.generated.resources.form_dob_mmddyyyy
import kards.shared.generated.resources.form_given_name
import kards.shared.generated.resources.form_invalid_date
import kards.shared.generated.resources.form_resident_since_mmddyyyy
import kards.shared.generated.resources.form_sex
import kards.shared.generated.resources.form_surname
import kards.shared.generated.resources.form_uscis
import kards.shared.generated.resources.save_green_card
import org.jetbrains.compose.resources.stringResource

class GreenCardFormState(initialDoc: GreenCard?) {
    var surname by mutableStateOf(initialDoc?.surname ?: "")
    var givenName by mutableStateOf(initialDoc?.givenName ?: "")
    var uscisNumber by mutableStateOf(initialDoc?.uscisNumber ?: "")
    var category by mutableStateOf(initialDoc?.category ?: "")
    var countryOfBirth by mutableStateOf(initialDoc?.countryOfBirth ?: "")
    
    // Date fields - Internal raw storage
    var rawDob by mutableStateOf(initialDoc?.dob?.filter { it.isDigit() } ?: "")
    var rawExpiryDate by mutableStateOf(initialDoc?.expiryDate?.filter { it.isDigit() } ?: "")
    var rawResidentSince by mutableStateOf(initialDoc?.residentSince?.filter { it.isDigit() } ?: "")
    
    // Computed formatted values for saving (exposed matching AddItemScreen expectations)
    val dob: String
        get() = DateUtils.formatRawDate(rawDob)
    val expiryDate: String
        get() = DateUtils.formatRawDate(rawExpiryDate)
    val residentSince: String
        get() = DateUtils.formatRawDate(rawResidentSince)
        
    // Error states
    var dobError by mutableStateOf(false)
    var expiryError by mutableStateOf(false)
    var residentSinceError by mutableStateOf(false)

    var sex by mutableStateOf(initialDoc?.sex ?: "")

    var frontPath by mutableStateOf(initialDoc?.frontImagePath)
    var backPath by mutableStateOf(initialDoc?.backImagePath)

    var hasFrontImage by mutableStateOf(initialDoc?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialDoc?.backImagePath != null)
}

@Composable
fun rememberGreenCardFormState(doc: GreenCard?): GreenCardFormState {
    return remember(doc) { GreenCardFormState(doc) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GreenCardForm(
        state: GreenCardFormState,
        onScanFront: () -> Unit,
        onScanBack: () -> Unit,
        onSave: () -> Unit,
        onNavigateBack: () -> Unit
) {
    val dateVisualTransformation = remember { DateVisualTransformation() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Scan Buttons
        CardKeeperScanButtons(
            hasFrontImage = state.hasFrontImage,
            onScanFront = onScanFront,
            hasBackImage = state.hasBackImage,
            onScanBack = onScanBack
        )

        CardKeeperTextField(
                value = state.surname,
                onValueChange = { state.surname = it },
                label = stringResource(Res.string.form_surname)
        )
        CardKeeperTextField(
                value = state.givenName,
                onValueChange = { state.givenName = it },
                label = stringResource(Res.string.form_given_name)
        )
        CardKeeperTextField(
                value = state.uscisNumber,
                onValueChange = { state.uscisNumber = it },
                label = stringResource(Res.string.form_uscis)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardKeeperTextField(
                    value = state.category,
                    onValueChange = { state.category = it },
                    label = stringResource(Res.string.form_category),
                    modifier = Modifier.weight(1f)
            )
            CardKeeperTextField(
                    value = state.sex,
                    onValueChange = { state.sex = it },
                    label = stringResource(Res.string.form_sex),
                    modifier = Modifier.weight(1f)
            )
        }
        CardKeeperTextField(
                value = state.countryOfBirth,
                onValueChange = { state.countryOfBirth = it },
                label = stringResource(Res.string.form_country_of_birth)
        )
        CardKeeperTextField(
                value = state.rawDob,
                onValueChange = { 
                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                        state.rawDob = it
                        state.dobError = !DateUtils.isValidDate(it, DateFormatType.USA) && it.length == 8
                    }
                },
                label = stringResource(Res.string.form_dob_mmddyyyy),
                visualTransformation = dateVisualTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = state.dobError,
                supportingText = { if (state.dobError) Text(stringResource(Res.string.form_invalid_date)) }
        )
        CardKeeperTextField(
                value = state.rawExpiryDate,
                onValueChange = { 
                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                        state.rawExpiryDate = it
                        state.expiryError = !DateUtils.isValidDate(it, DateFormatType.USA) && it.length == 8
                    }
                },
                label = stringResource(Res.string.form_card_expires_mmddyyyy),
                visualTransformation = dateVisualTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = state.expiryError,
                supportingText = { if (state.expiryError) Text(stringResource(Res.string.form_invalid_date)) }
        )
        CardKeeperTextField(
                value = state.rawResidentSince,
                onValueChange = { 
                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                        state.rawResidentSince = it
                        state.residentSinceError = !DateUtils.isValidDate(it, DateFormatType.USA) && it.length == 8
                    }
                },
                label = stringResource(Res.string.form_resident_since_mmddyyyy),
                visualTransformation = dateVisualTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = state.residentSinceError,
                supportingText = { if (state.residentSinceError) Text(stringResource(Res.string.form_invalid_date)) }
        )

        CardKeeperSaveButton(
                onClick = { onSave() },
                text = stringResource(Res.string.save_green_card)
        )
    }
}
