package com.impactflowlabs.cardkeeper.ui.item.forms

// import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanActionButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import com.impactflowlabs.cardkeeper.ui.common.DateFormatType
import com.impactflowlabs.cardkeeper.ui.common.DateVisualTransformation
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import com.impactflowlabs.cardkeeper.util.DateUtils
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_aadhaar_details
import kards.shared.generated.resources.form_aadhaar_number
import kards.shared.generated.resources.form_address
import kards.shared.generated.resources.form_contact_details
import kards.shared.generated.resources.form_dob_ddmmyyyy
import kards.shared.generated.resources.form_email_address
import kards.shared.generated.resources.form_enrollment_optional
import kards.shared.generated.resources.form_full_uid_hint
import kards.shared.generated.resources.form_gender
import kards.shared.generated.resources.form_hide_aadhaar
import kards.shared.generated.resources.form_mobile_number
import kards.shared.generated.resources.form_name_as_aadhaar
import kards.shared.generated.resources.form_personal_details
import kards.shared.generated.resources.form_pincode
import kards.shared.generated.resources.form_qr_scanned
import kards.shared.generated.resources.form_show_aadhaar
import kards.shared.generated.resources.form_signature_not_verified
import kards.shared.generated.resources.form_uidai_signature_verified
import kards.shared.generated.resources.form_vid_16
import kards.shared.generated.resources.save_aadhaar
import kards.shared.generated.resources.scan_aadhaar_qr
import org.jetbrains.compose.resources.stringResource

class AadharCardFormState(initialCard: AadharCard?) {
        // QR data fields
        var referenceId by mutableStateOf(initialCard?.referenceId ?: "")
        var holderName by mutableStateOf(initialCard?.holderName ?: "")
        
        // Date field - Internal raw storage
        // Aadhar might have YOB (4 digits) or DOB (8 digits).
        var rawDob by mutableStateOf(initialCard?.dob?.filter { it.isDigit() } ?: "")
        
        // Exposed formatted property for AddItemScreen
        val dob: String
            get() = DateNormalizer.normalize(DateUtils.formatRawDate(rawDob, DateFormatType.INDIA), DateFormatType.INDIA)
            
        var dobError by mutableStateOf(false)

        var gender by mutableStateOf(initialCard?.gender ?: "")
        var address by mutableStateOf(initialCard?.address ?: "")
        var email by mutableStateOf(initialCard?.email ?: "")
        var mobile by mutableStateOf(initialCard?.mobile ?: "")

        // QR metadata
        var pincode by mutableStateOf(initialCard?.pincode ?: "")
        var maskedAadhaarNumber by mutableStateOf(initialCard?.maskedAadhaarNumber ?: "")
        var uid by mutableStateOf(initialCard?.uid ?: "")
        var vid by mutableStateOf(initialCard?.vid ?: "")

        // QR metadata
        var photoBase64 by mutableStateOf(initialCard?.photoBase64)
        var timestamp by mutableStateOf(initialCard?.timestamp ?: "")
        var digitalSignature by mutableStateOf(initialCard?.digitalSignature)
        var certificateId by mutableStateOf(initialCard?.certificateId)

        // Optional
        var enrollmentNumber by mutableStateOf(initialCard?.enrollmentNumber ?: "")

        // Image paths
        var frontPath by mutableStateOf(initialCard?.frontImagePath)
        var backPath by mutableStateOf(initialCard?.backImagePath)

        // Bitmaps for captured images
        var hasFrontImage by mutableStateOf(initialCard?.frontImagePath != null)
        var hasBackImage by mutableStateOf(initialCard?.backImagePath != null)

        // Original QR data for reproduction
        var qrData by mutableStateOf(initialCard?.qrData)

        // Signature verification status
        var signatureValid by mutableStateOf(false)
}

@Composable
fun rememberAadharCardFormState(card: AadharCard?): AadharCardFormState {
        return remember(card) { AadharCardFormState(card) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AadharCardForm(
        state: AadharCardFormState,
        onScanFront: () -> Unit,
        onScanBack: () -> Unit,
        onScanQr: () -> Unit,
        onSave: () -> Unit,
        onNavigateBack: () -> Unit
) {
        val dateVisualTransformation = remember { DateVisualTransformation() }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Scan Buttons Row
                CardKeeperScanButtons(
                    hasFrontImage = state.hasFrontImage,
                    onScanFront = onScanFront,
                    hasBackImage = state.hasBackImage,
                    onScanBack = onScanBack
                )

                // QR Scan Button
                CardKeeperScanActionButton(
                    text = stringResource(Res.string.scan_aadhaar_qr),
                    onClick = onScanQr,
                    icon = Icons.Filled.QrCodeScanner,
                    isCaptured = state.qrData != null,
                    capturedText = stringResource(Res.string.form_qr_scanned)
                )

                if (state.qrData != null) {
                    androidx.compose.material3.Card(
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = if (state.signatureValid) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.signatureValid) {
                                    stringResource(Res.string.form_uidai_signature_verified)
                                } else {
                                    stringResource(Res.string.form_signature_not_verified)
                                },
                                color = if (state.signatureValid) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                HorizontalDivider()

                var isUidVisible by remember { mutableStateOf(false) }

                // Aadhaar Number Section
                Text(stringResource(Res.string.form_aadhaar_details), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)

                CardKeeperTextField(
                        value = state.uid,
                        onValueChange = { state.uid = it },
                        label = stringResource(Res.string.form_aadhaar_number),
                        placeholder = if (state.maskedAadhaarNumber.isNotEmpty()) {
                            { Text(state.maskedAadhaarNumber) }
                        } else null,
                        visualTransformation =
                                if (isUidVisible)
                                        androidx.compose.ui.text.input.VisualTransformation.None
                                else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions =
                                androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType =
                                                androidx.compose.ui.text.input.KeyboardType
                                                        .NumberPassword
                                ),
                        supportingText = {
                            if (state.uid.isEmpty() && state.maskedAadhaarNumber.isNotEmpty()) {
                                Text(stringResource(Res.string.form_full_uid_hint))
                            }
                        },
                        trailingIcon = {
                                val image =
                                        if (isUidVisible) Icons.Filled.Visibility
                                        else Icons.Filled.VisibilityOff
                                val description =
                                        if (isUidVisible) stringResource(Res.string.form_hide_aadhaar)
                                        else stringResource(Res.string.form_show_aadhaar)

                                IconButton(onClick = { isUidVisible = !isUidVisible }) {
                                        Icon(imageVector = image, contentDescription = description)
                                }
                        }
                )

                CardKeeperTextField(
                        value = state.vid,
                        onValueChange = { state.vid = it },
                        label = stringResource(Res.string.form_vid_16)
                )

                HorizontalDivider()

                // Personal Details Section
                Text(stringResource(Res.string.form_personal_details), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)

                CardKeeperTextField(
                        value = state.holderName,
                        onValueChange = { state.holderName = it },
                        label = stringResource(Res.string.form_name_as_aadhaar)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CardKeeperTextField(
                                value = state.rawDob,
                                onValueChange = {
                                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                                        state.rawDob = it
                                        state.dobError = !DateUtils.isValidDate(it, DateFormatType.INDIA) && it.length == 8
                                    }
                                },
                                label = stringResource(Res.string.form_dob_ddmmyyyy),
                                modifier = Modifier.weight(1f),
                                visualTransformation = dateVisualTransformation,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = state.dobError
                        )
                        CardKeeperTextField(
                                value = state.gender,
                                onValueChange = { state.gender = it },
                                label = stringResource(Res.string.form_gender),
                                modifier = Modifier.weight(1f)
                        )
                }

                HorizontalDivider()

                // Contact Details Section
                Text(stringResource(Res.string.form_contact_details), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)

                CardKeeperTextField(
                        value = state.mobile,
                        onValueChange = { state.mobile = it },
                        label = stringResource(Res.string.form_mobile_number),
                        keyboardOptions =
                                androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType =
                                                androidx.compose.ui.text.input.KeyboardType.Phone
                                )
                )

                CardKeeperTextField(
                        value = state.email,
                        onValueChange = { state.email = it },
                        label = stringResource(Res.string.form_email_address),
                        keyboardOptions =
                                androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType =
                                                androidx.compose.ui.text.input.KeyboardType.Email
                                )
                )

                HorizontalDivider()

                // Address Section
                Text(stringResource(Res.string.form_address), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)

                CardKeeperTextField(
                        value = state.address,
                        onValueChange = { state.address = it },
                        label = stringResource(Res.string.form_address),
                        minLines = 2
                )

                CardKeeperTextField(
                        value = state.pincode,
                        onValueChange = { state.pincode = it },
                        label = stringResource(Res.string.form_pincode)
                )

                // Optional: Enrollment Number
                CardKeeperTextField(
                        value = state.enrollmentNumber,
                        onValueChange = { state.enrollmentNumber = it },
                        label = stringResource(Res.string.form_enrollment_optional)
                )

                Spacer(modifier = Modifier.height(16.dp))

                CardKeeperSaveButton(
                    onClick = { onSave() },
                    text = stringResource(Res.string.save_aadhaar)
                )
        }
}
