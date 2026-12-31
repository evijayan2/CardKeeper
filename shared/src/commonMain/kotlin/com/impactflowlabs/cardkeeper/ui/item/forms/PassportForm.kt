package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import com.impactflowlabs.cardkeeper.ui.common.DateFormatType
import com.impactflowlabs.cardkeeper.ui.common.DateVisualTransformation
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import com.impactflowlabs.cardkeeper.util.DateUtils
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_add_page
import kards.shared.generated.resources.form_additional_details
import kards.shared.generated.resources.form_address
import kards.shared.generated.resources.form_authority
import kards.shared.generated.resources.form_country_code_hint
import kards.shared.generated.resources.form_date_of_expiry_ddmmyyyy
import kards.shared.generated.resources.form_date_of_expiry_mmddyyyy
import kards.shared.generated.resources.form_date_of_issue_ddmmyyyy
import kards.shared.generated.resources.form_date_of_issue_mmddyyyy
import kards.shared.generated.resources.form_dob_ddmmyyyy_date
import kards.shared.generated.resources.form_dob_mmddyyyy
import kards.shared.generated.resources.form_delete_page
import kards.shared.generated.resources.form_father_name
import kards.shared.generated.resources.form_file_number
import kards.shared.generated.resources.form_given_names
import kards.shared.generated.resources.form_invalid_date
import kards.shared.generated.resources.form_mother_name
import kards.shared.generated.resources.form_nationality
import kards.shared.generated.resources.form_no_visa_pages
import kards.shared.generated.resources.form_passport_number
import kards.shared.generated.resources.form_place_of_birth
import kards.shared.generated.resources.form_place_of_issue
import kards.shared.generated.resources.form_sex
import kards.shared.generated.resources.form_spouse_name
import kards.shared.generated.resources.form_surname
import kards.shared.generated.resources.form_visa_page_cd
import kards.shared.generated.resources.form_visa_pages_count
import kards.shared.generated.resources.save_passport
import org.jetbrains.compose.resources.stringResource

class PassportFormState(initialDoc: Passport? = null) {
        var passportNumber by mutableStateOf(initialDoc?.passportNumber ?: "")
        var countryCode by mutableStateOf((initialDoc?.countryCode ?: "USA").ifBlank { "USA" })
    
        // Dates - Internal Raw
        var rawDob by mutableStateOf(initialDoc?.dob?.filter { it.isDigit() } ?: "")
        var rawDateOfIssue by mutableStateOf(initialDoc?.dateOfIssue?.filter { it.isDigit() } ?: "")
        var rawDateOfExpiry by mutableStateOf(initialDoc?.dateOfExpiry?.filter { it.isDigit() } ?: "")

        // Exposed Formatted Properties for AddItemScreen
        val dob: String get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawDob, dateFormatType), dateFormatType)
        val dateOfIssue: String get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawDateOfIssue, dateFormatType), dateFormatType)
        val dateOfExpiry: String get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawDateOfExpiry, dateFormatType), dateFormatType)

        // Error States
        var dobError by mutableStateOf(false)
        var issueError by mutableStateOf(false)
        var expiryError by mutableStateOf(false)

        var surname by mutableStateOf(initialDoc?.surname ?: "")
        var givenNames by mutableStateOf(initialDoc?.givenNames ?: "")
        var nationality by mutableStateOf(initialDoc?.nationality ?: "")
        var sex by mutableStateOf(initialDoc?.sex ?: "")
        var placeOfBirth by mutableStateOf(initialDoc?.placeOfBirth ?: "")
        var placeOfIssue by mutableStateOf(initialDoc?.placeOfIssue ?: "")
        var authority by mutableStateOf(initialDoc?.authority ?: "")

        // India Specific (but generalized in entity)
        var fatherName by mutableStateOf(initialDoc?.fatherName ?: "")
        var motherName by mutableStateOf(initialDoc?.motherName ?: "")
        var spouseName by mutableStateOf(initialDoc?.spouseName ?: "")
        var address by mutableStateOf(initialDoc?.address ?: "")
        var fileNumber by mutableStateOf(initialDoc?.fileNumber ?: "")

        var frontPath by mutableStateOf(initialDoc?.frontImagePath)
        var backPath by mutableStateOf(initialDoc?.backImagePath)
        var extraImagePaths by mutableStateOf(initialDoc?.extraImagePaths ?: emptyList())

        var hasFrontImage by mutableStateOf(initialDoc?.frontImagePath != null)
        var hasBackImage by mutableStateOf(initialDoc?.backImagePath != null)
    
        // Helper for date format
        val dateFormatType: DateFormatType
            get() = when (countryCode.trim().uppercase()) {
                "USA", "US" -> DateFormatType.USA
                "IND", "INDIA" -> DateFormatType.INDIA
                else -> DateFormatType.GENERIC
            }
}

@Composable
fun rememberPassportFormState(doc: Passport?): PassportFormState {
        return remember(doc) { PassportFormState(doc) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassportForm(
        state: PassportFormState,
        onScanFront: () -> Unit,
        onScanBack: () -> Unit,
        onScanExtraPage: () -> Unit,
        onRemoveExtraPage: (String) -> Unit,
        onSave: () -> Unit,
        onNavigateBack: () -> Unit
) {
    val dateVisualTransformation = remember { DateVisualTransformation() }
    val platformContext = LocalPlatformContext.current

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(bottom = 16.dp)
    ) {
            // Scan Buttons
            CardKeeperScanButtons(
                hasFrontImage = state.hasFrontImage,
                onScanFront = onScanFront,
                hasBackImage = state.hasBackImage,
                onScanBack = onScanBack
            )

            // Visa & Stamping Pages Section
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.form_visa_pages_count, state.extraImagePaths.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(onClick = onScanExtraPage) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(Res.string.form_add_page))
                        }
                    }

                    if (state.extraImagePaths.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().height(120.dp)
                        ) {
                            items(state.extraImagePaths.size) { index ->
                                val path = state.extraImagePaths[index]
                                Box(modifier = Modifier.size(90.dp, 120.dp)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(platformContext).data(path).crossfade(true).build(),
                                        contentDescription = stringResource(Res.string.form_visa_page_cd, index + 1),
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    IconButton(
                                        onClick = { onRemoveExtraPage(path) },
                                        modifier = Modifier.align(Alignment.TopEnd).sizeIn(minWidth = 48.dp, minHeight = 48.dp).background(Color.Black.copy(alpha = 0.5f))
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(Res.string.form_delete_page),
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.form_no_visa_pages),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            CardKeeperTextField(
                    value = state.countryCode,
                    onValueChange = { state.countryCode = it },
                    label = stringResource(Res.string.form_country_code_hint)
            )
            CardKeeperTextField(
                    value = state.passportNumber,
                    onValueChange = { state.passportNumber = it },
                    label = stringResource(Res.string.form_passport_number)
            )
        
            CardKeeperTextField(
                    value = state.surname,
                    onValueChange = { state.surname = it },
                    label = stringResource(Res.string.form_surname)
            )
            CardKeeperTextField(
                    value = state.givenNames,
                    onValueChange = { state.givenNames = it },
                    label = stringResource(Res.string.form_given_names)
            )
        
            val dobLabel = if (state.dateFormatType == DateFormatType.USA) {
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
        
            CardKeeperTextField(
                    value = state.nationality,
                    onValueChange = { state.nationality = it },
                    label = stringResource(Res.string.form_nationality)
            )
            CardKeeperTextField(
                    value = state.sex,
                    onValueChange = { state.sex = it },
                    label = stringResource(Res.string.form_sex)
            )
            CardKeeperTextField(
                    value = state.placeOfBirth,
                    onValueChange = { state.placeOfBirth = it },
                    label = stringResource(Res.string.form_place_of_birth)
            )
        
            val dateLabel = if (state.dateFormatType == DateFormatType.USA) {
                stringResource(Res.string.form_date_of_issue_mmddyyyy)
            } else {
                stringResource(Res.string.form_date_of_issue_ddmmyyyy)
            }
            CardKeeperTextField(
                    value = state.rawDateOfIssue,
                    onValueChange = { 
                        if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                            state.rawDateOfIssue = it
                            state.issueError = !DateUtils.isValidDate(it, state.dateFormatType) && it.length == 8
                        }
                    },
                    label = dateLabel,
                    visualTransformation = dateVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = state.issueError,
                    supportingText = { if (state.issueError) Text(stringResource(Res.string.form_invalid_date)) }
            )
        
            val dateExpiryLabel = if (state.dateFormatType == DateFormatType.USA) {
                stringResource(Res.string.form_date_of_expiry_mmddyyyy)
            } else {
                stringResource(Res.string.form_date_of_expiry_ddmmyyyy)
            }
            CardKeeperTextField(
                    value = state.rawDateOfExpiry,
                    onValueChange = { 
                        if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                            state.rawDateOfExpiry = it
                            state.expiryError = !DateUtils.isValidDate(it, state.dateFormatType) && it.length == 8
                        }
                    },
                    label = dateExpiryLabel,
                    visualTransformation = dateVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = state.expiryError,
                    supportingText = { if (state.expiryError) Text(stringResource(Res.string.form_invalid_date)) }
            )
        
            CardKeeperTextField(
                    value = state.placeOfIssue,
                    onValueChange = { state.placeOfIssue = it },
                    label = stringResource(Res.string.form_place_of_issue)
            )
            CardKeeperTextField(
                    value = state.authority,
                    onValueChange = { state.authority = it },
                    label = stringResource(Res.string.form_authority)
            )

        // Expanded/India Fields if code is IND? Or always show? 
        // Showing them always as per existing form, but maybe grouped
        
            Text(
                stringResource(Res.string.form_additional_details),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp)
            )

            CardKeeperTextField(
                    value = state.fatherName,
                    onValueChange = { state.fatherName = it },
                    label = stringResource(Res.string.form_father_name)
            )
            CardKeeperTextField(
                    value = state.motherName,
                    onValueChange = { state.motherName = it },
                    label = stringResource(Res.string.form_mother_name)
            )
            CardKeeperTextField(
                    value = state.spouseName,
                    onValueChange = { state.spouseName = it },
                    label = stringResource(Res.string.form_spouse_name)
            )
            CardKeeperTextField(
                    value = state.address,
                    onValueChange = { state.address = it },
                    label = stringResource(Res.string.form_address),
                    minLines = 2
            )
            CardKeeperTextField(
                    value = state.fileNumber,
                    onValueChange = { state.fileNumber = it },
                    label = stringResource(Res.string.form_file_number)
            )

            CardKeeperSaveButton(
                    onClick = { onSave() },
                    text = stringResource(Res.string.save_passport)
            )
    }
}
