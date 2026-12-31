package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCardType
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_customer_service_number
import kards.shared.generated.resources.form_expiry_date
import kards.shared.generated.resources.form_group_number
import kards.shared.generated.resources.form_member_id
import kards.shared.generated.resources.form_notes
import kards.shared.generated.resources.form_plan_name_hint
import kards.shared.generated.resources.form_policy_holder_name
import kards.shared.generated.resources.form_policy_number
import kards.shared.generated.resources.form_provider_name_bluecross
import kards.shared.generated.resources.form_type
import kards.shared.generated.resources.save_insurance_card
import org.jetbrains.compose.resources.stringResource

class InsuranceCardFormState(
    initialCard: InsuranceCard? = null
) {
    var type by mutableStateOf(initialCard?.type ?: InsuranceCardType.MEDICAL)
    var providerName by mutableStateOf(initialCard?.providerName ?: "")
    var planName by mutableStateOf(initialCard?.planName ?: "")
    var policyNumber by mutableStateOf(initialCard?.policyNumber ?: "")
    var groupNumber by mutableStateOf(initialCard?.groupNumber ?: "")
    var memberId by mutableStateOf(initialCard?.memberId ?: "")
    var policyHolderName by mutableStateOf(initialCard?.policyHolderName ?: "")
    var expiryDate by mutableStateOf(initialCard?.expiryDate ?: "")
    var website by mutableStateOf(initialCard?.website ?: "")
    var customerServiceNumber by mutableStateOf(initialCard?.customerServiceNumber ?: "")
    var notes by mutableStateOf(initialCard?.notes ?: "")

    // Images
    var frontPath by mutableStateOf(initialCard?.frontImagePath)
    var backPath by mutableStateOf(initialCard?.backImagePath)
    
    var hasFrontImage by mutableStateOf(initialCard?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialCard?.backImagePath != null)
}

@Composable
fun rememberInsuranceCardFormState(
    card: InsuranceCard? = null
): InsuranceCardFormState {
    return remember(card) { InsuranceCardFormState(card) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsuranceCardForm(
    state: InsuranceCardFormState,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onSave: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        
        // Scan Buttons
        CardKeeperScanButtons(
            hasFrontImage = state.hasFrontImage,
            onScanFront = onScanFront,
            hasBackImage = state.hasBackImage,
            onScanBack = onScanBack
        )

        Text(stringResource(Res.string.form_type), style = MaterialTheme.typography.labelLarge)

        // Type Selection
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            InsuranceCardType.values().forEach { type ->
                FilterChip(
                    selected = state.type == type,
                    onClick = { state.type = type },
                    label = { Text(type.name) }
                )
            }
        }

        CardKeeperTextField(
            value = state.providerName,
            onValueChange = { state.providerName = it },
            label = stringResource(Res.string.form_provider_name_bluecross)
        )

        CardKeeperTextField(
            value = state.policyNumber,
            onValueChange = { state.policyNumber = it },
            label = stringResource(Res.string.form_policy_number)
        )
        
        CardKeeperTextField(
            value = state.groupNumber,
            onValueChange = { state.groupNumber = it },
            label = stringResource(Res.string.form_group_number),
        )

        CardKeeperTextField(
             value = state.memberId,
             onValueChange = { state.memberId = it },
             label = stringResource(Res.string.form_member_id)
        )

        CardKeeperTextField(
            value = state.policyHolderName,
            onValueChange = { state.policyHolderName = it },
            label = stringResource(Res.string.form_policy_holder_name)
        )
        
        CardKeeperTextField(
             value = state.planName,
             onValueChange = { state.planName = it },
             label = stringResource(Res.string.form_plan_name_hint)
        )

        CardKeeperTextField(
            value = state.expiryDate,
            onValueChange = { state.expiryDate = it },
            label = stringResource(Res.string.form_expiry_date)
        )
        
        CardKeeperTextField(
             value = state.customerServiceNumber,
             onValueChange = { state.customerServiceNumber = it },
             label = stringResource(Res.string.form_customer_service_number),
             keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )

        CardKeeperTextField(
            value = state.notes,
            onValueChange = { state.notes = it },
            label = stringResource(Res.string.form_notes),
            minLines = 3,
            maxLines = 5
        )

        CardKeeperSaveButton(
            onClick = { onSave() },
            text = stringResource(Res.string.save_insurance_card)
        )
    }
}
