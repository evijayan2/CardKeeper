package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.BankAccountSubType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import com.impactflowlabs.cardkeeper.ui.common.MonthYearVisualTransformation
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_account_holder_name
import kards.shared.generated.resources.form_account_name_hint
import kards.shared.generated.resources.form_account_number
import kards.shared.generated.resources.form_account_type
import kards.shared.generated.resources.form_bank_details
import kards.shared.generated.resources.form_bank_website
import kards.shared.generated.resources.form_branch_address
import kards.shared.generated.resources.form_branch_contact
import kards.shared.generated.resources.form_card_details
import kards.shared.generated.resources.form_card_images
import kards.shared.generated.resources.form_card_number
import kards.shared.generated.resources.form_card_pin
import kards.shared.generated.resources.form_cheque_captured
import kards.shared.generated.resources.form_cvv
import kards.shared.generated.resources.form_expiry_mmyy
import kards.shared.generated.resources.form_holder_address
import kards.shared.generated.resources.form_ifsc
import kards.shared.generated.resources.form_institution_hint
import kards.shared.generated.resources.form_lost_card_contact
import kards.shared.generated.resources.form_network_hint
import kards.shared.generated.resources.form_notes
import kards.shared.generated.resources.form_routing_usa
import kards.shared.generated.resources.form_save_bank_account
import kards.shared.generated.resources.form_save_card
import kards.shared.generated.resources.form_scan_cheque
import kards.shared.generated.resources.form_scan_front
import kards.shared.generated.resources.form_front_captured
import kards.shared.generated.resources.form_swift
import kards.shared.generated.resources.form_toggle_cvv
import kards.shared.generated.resources.form_toggle_pin
import kards.shared.generated.resources.form_wire_number
import org.jetbrains.compose.resources.stringResource

@Stable
class FinancialFormState(
    initialAccount: FinancialAccount? = null,
    initialType: AccountType? = null
) {
    var type by mutableStateOf(initialAccount?.type ?: initialType ?: AccountType.CREDIT_CARD)
    var institution by mutableStateOf(initialAccount?.institutionName ?: "")
    var accName by mutableStateOf(initialAccount?.accountName ?: "")
    var holder by mutableStateOf(initialAccount?.holderName ?: "")
    var number by mutableStateOf(initialAccount?.number ?: "")
    var routing by mutableStateOf(initialAccount?.routingNumber ?: "")
    var ifsc by mutableStateOf(initialAccount?.ifscCode ?: "")
    var swift by mutableStateOf(initialAccount?.swiftCode ?: "")
    private var _expiry = mutableStateOf(initialAccount?.expiryDate?.filter { it.isDigit() }?.take(4) ?: "")
    var expiry: String
        get() = _expiry.value
        set(value) {
            val digits = value.filter { it.isDigit() }.take(4)
            _expiry.value = digits
            if (digits.length >= 2) {
                val month = digits.take(2).toIntOrNull() ?: 0
                expiryError = month < 1 || month > 12
            } else {
                expiryError = false
            }
        }
    val formattedExpiry: String
        get() = if (_expiry.value.length >= 2) {
            _expiry.value.substring(0, 2) + "/" + _expiry.value.substring(2)
        } else {
            _expiry.value
        }

    var expiryError by mutableStateOf(false)
    var cvv by mutableStateOf(initialAccount?.cvv ?: "")
    var pin by mutableStateOf(initialAccount?.cardPin ?: "")
    var network by mutableStateOf(initialAccount?.cardNetwork ?: "")
    var notes by mutableStateOf(initialAccount?.notes ?: "")
    var contact by mutableStateOf(initialAccount?.lostCardContactNumber ?: "")

    // Bank Account Specifics
    var accountSubType by mutableStateOf(initialAccount?.accountSubType)
    var wireNumber by mutableStateOf(initialAccount?.wireNumber ?: "")
    var branchAddress by mutableStateOf(initialAccount?.branchAddress ?: "")
    var branchContact by mutableStateOf(initialAccount?.branchContactNumber ?: "")
    var bankWebUrl by mutableStateOf(initialAccount?.bankWebUrl ?: "")
    var bankBrandColor by mutableStateOf(initialAccount?.bankBrandColor)
    var holderAddress by mutableStateOf(initialAccount?.holderAddress ?: "")

    // Images using Path check or boolean flag
    var frontPath by mutableStateOf(initialAccount?.frontImagePath)
    var backPath by mutableStateOf(initialAccount?.backImagePath)
    var logoPath by mutableStateOf(initialAccount?.logoImagePath)

    // Bitmaps removed, using flags for UI state
    var hasFrontImage by mutableStateOf(initialAccount?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialAccount?.backImagePath != null)
    var hasLogoImage by mutableStateOf(initialAccount?.logoImagePath != null)

    // UI State
    var cvvVisible by mutableStateOf(false)
    var pinVisible by mutableStateOf(false)
}

@Composable
fun rememberFinancialFormState(
    account: FinancialAccount? = null,
    initialType: AccountType? = null
): FinancialFormState {
    return remember(account, initialType) { FinancialFormState(account, initialType) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialForm(
        state: FinancialFormState,
        onScanFront: () -> Unit,
        onScanBack: () -> Unit,
        onSave: () -> Unit,
        onNavigateBack: () -> Unit
) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val expiryDateVisualTransformation = remember { MonthYearVisualTransformation() }
                
                // Scan Buttons
                val frontLabel = if (state.type == AccountType.BANK_ACCOUNT) stringResource(Res.string.form_scan_cheque)
                else stringResource(Res.string.form_scan_front)
                val frontCapturedLabel = if (state.type == AccountType.BANK_ACCOUNT) stringResource(Res.string.form_cheque_captured)
                else stringResource(Res.string.form_front_captured)

                CardKeeperScanButtons(
                    hasFrontImage = state.hasFrontImage,
                    onScanFront = onScanFront,
                    sectionTitle = stringResource(Res.string.form_card_images),
                    frontLabel = frontLabel,
                    frontCapturedLabel = frontCapturedLabel,
                    hasBackImage = state.hasBackImage,
                    onScanBack = onScanBack,
                    showBack = state.type != AccountType.BANK_ACCOUNT
                )

                Text(stringResource(Res.string.form_account_type), style = MaterialTheme.typography.labelLarge)

                // Type Selection
                Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                        val displayedTypes = listOf(
                                AccountType.CREDIT_CARD,
                                AccountType.DEBIT_CARD,
                                AccountType.BANK_ACCOUNT
                        )

                        displayedTypes.forEach { type ->
                                FilterChip(
                                        selected = state.type == type,
                                        onClick = { state.type = type },
                                        label = { Text(type.name.replace("_", " ")) }
                                )
                        }
                }

                Text(stringResource(Res.string.form_card_details), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                CardKeeperTextField(
                        value = state.institution,
                        onValueChange = { state.institution = it },
                        label = stringResource(Res.string.form_institution_hint)
                )

                // Standard Financial Fields
                if (state.type != AccountType.BANK_ACCOUNT) {
                        CardKeeperTextField(
                                value = state.accName,
                                onValueChange = { state.accName = it },
                                label = stringResource(Res.string.form_account_name_hint)
                        )
                }
                
                CardKeeperTextField(
                        value = state.number,
                        onValueChange = { state.number = it },
                        label = if (state.type == AccountType.BANK_ACCOUNT)
                                stringResource(Res.string.form_account_number)
                        else stringResource(Res.string.form_card_number),
                        keyboardOptions =
                                KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                CardKeeperTextField(
                        value = state.holder,
                        onValueChange = { state.holder = it },
                        label = stringResource(Res.string.form_account_holder_name)
                )

                // Bank Account Specific Fields
                if (state.type == AccountType.BANK_ACCOUNT) {
                        Text(stringResource(Res.string.form_bank_details), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        // Account Sub-Type Selector
                        Text(stringResource(Res.string.form_account_type), style = MaterialTheme.typography.labelMedium)
                        Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                                listOf(
                                                BankAccountSubType.CHECKING,
                                                BankAccountSubType.SAVINGS,
                                                BankAccountSubType.NRE,
                                                BankAccountSubType.NRO,
                                                BankAccountSubType.CURRENT,
                                                BankAccountSubType.MONEY_MARKET,
                                                BankAccountSubType.OTHER
                                        )
                                        .forEach { subType ->
                                                FilterChip(
                                                        selected = state.accountSubType == subType,
                                                        onClick = {
                                                                state.accountSubType = subType
                                                        },
                                                        label = {
                                                                Text(subType.name.replace("_", " "))
                                                        }
                                                )
                                        }
                        }

                        // Core Banking Numbers
                        CardKeeperTextField(
                                value = state.routing,
                                onValueChange = { state.routing = it },
                                label = stringResource(Res.string.form_routing_usa),
                                keyboardOptions =
                                        KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        CardKeeperTextField(
                                value = state.wireNumber,
                                onValueChange = { state.wireNumber = it },
                                label = stringResource(Res.string.form_wire_number),
                                keyboardOptions =
                                        KeyboardOptions(keyboardType = KeyboardType.Number)
                        )

                        // Indian Bank Codes
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardKeeperTextField(
                                        value = state.ifsc,
                                        onValueChange = { state.ifsc = it.uppercase() },
                                        label = stringResource(Res.string.form_ifsc),
                                        modifier = Modifier.weight(1f)
                                )
                                CardKeeperTextField(
                                        value = state.swift,
                                        onValueChange = { state.swift = it.uppercase() },
                                        label = stringResource(Res.string.form_swift),
                                        modifier = Modifier.weight(1f)
                                )
                        }

                        // Branch Details
                        CardKeeperTextField(
                                value = state.branchAddress,
                                onValueChange = { state.branchAddress = it },
                                label = stringResource(Res.string.form_branch_address),
                                minLines = 2
                        )
                        CardKeeperTextField(
                                value = state.branchContact,
                                onValueChange = { state.branchContact = it },
                                label = stringResource(Res.string.form_branch_contact),
                                keyboardOptions =
                                        KeyboardOptions(keyboardType = KeyboardType.Phone)
                        )
                        CardKeeperTextField(
                                value = state.bankWebUrl,
                                onValueChange = { state.bankWebUrl = it },
                                label = stringResource(Res.string.form_bank_website),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                        )

                        // Account Holder Address (from cheque)
                        CardKeeperTextField(
                                value = state.holderAddress,
                                onValueChange = { state.holderAddress = it },
                                label = stringResource(Res.string.form_holder_address),
                                minLines = 2
                        )
                }

                val isCard =
                        state.type == AccountType.CREDIT_CARD ||
                                state.type == AccountType.DEBIT_CARD

                if (isCard) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardKeeperTextField(
                                        value = state.expiry,
                                        onValueChange = { state.expiry = it },
                                        visualTransformation = expiryDateVisualTransformation,
                                        label = stringResource(Res.string.form_expiry_mmyy),
                                        modifier = Modifier.weight(1f),
                                        isError = state.expiryError,
                                        keyboardOptions =
                                                KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                CardKeeperTextField(
                                        value = state.cvv,
                                        onValueChange = { if (it.length <= 4) state.cvv = it },
                                        label = stringResource(Res.string.form_cvv),
                                        modifier = Modifier.weight(1f),
                                        visualTransformation = remember(state.cvvVisible) {
                                            if (state.cvvVisible) VisualTransformation.None
                                            else PasswordVisualTransformation()
                                        },
                                        keyboardOptions =
                                                KeyboardOptions(keyboardType = KeyboardType.Number),
                                        trailingIcon = {
                                                IconButton(
                                                        onClick = {
                                                                state.cvvVisible = !state.cvvVisible
                                                        }
                                                ) {
                                                        Icon(
                                                                if (state.cvvVisible)
                                                                        Icons.Filled.Visibility
                                                                else Icons.Filled.VisibilityOff,
                                                                stringResource(Res.string.form_toggle_cvv)
                                                        )
                                                }
                                        }
                                )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardKeeperTextField(
                                        value = state.network,
                                        onValueChange = { state.network = it },
                                        label = stringResource(Res.string.form_network_hint),
                                        modifier = Modifier.weight(1f)
                                )
                                CardKeeperTextField(
                                        value = state.pin,
                                        onValueChange = { state.pin = it },
                                        label = stringResource(Res.string.form_card_pin),
                                        modifier = Modifier.weight(1f),
                                        visualTransformation = remember(state.pinVisible) {
                                            if (state.pinVisible) VisualTransformation.None
                                            else PasswordVisualTransformation()
                                        },
                                        keyboardOptions =
                                                KeyboardOptions(
                                                        keyboardType = KeyboardType.NumberPassword
                                                ),
                                        trailingIcon = {
                                                IconButton(
                                                        onClick = {
                                                                state.pinVisible = !state.pinVisible
                                                        }
                                                ) {
                                                        Icon(
                                                                if (state.pinVisible)
                                                                        Icons.Filled.Visibility
                                                                else Icons.Filled.VisibilityOff,
                                                                stringResource(Res.string.form_toggle_pin)
                                                        )
                                                }
                                        }
                                )
                        }
                }

                // Lost card contact - only for cards, not bank accounts
                if (state.type == AccountType.CREDIT_CARD || state.type == AccountType.DEBIT_CARD) {
                        CardKeeperTextField(
                                value = state.contact,
                                onValueChange = { state.contact = it },
                                label = stringResource(Res.string.form_lost_card_contact),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                        )
                }

                CardKeeperTextField(
                        value = state.notes,
                        onValueChange = { state.notes = it },
                        label = stringResource(Res.string.form_notes),
                        minLines = 3,
                        maxLines = 5
                )

                val saveButtonText = when (state.type) {
                    AccountType.BANK_ACCOUNT -> stringResource(Res.string.form_save_bank_account)
                    else -> stringResource(Res.string.form_save_card)
                }

                CardKeeperSaveButton(
                    onClick = { onSave() },
                    text = saveButtonText
                )
        }
}
