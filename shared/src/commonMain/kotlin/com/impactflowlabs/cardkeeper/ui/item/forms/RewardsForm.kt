package com.impactflowlabs.cardkeeper.ui.item.forms

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperSaveButton
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperScanButtons
import com.impactflowlabs.cardkeeper.ui.common.CardKeeperTextField
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_barcode_number
import kards.shared.generated.resources.form_card_type
import kards.shared.generated.resources.form_change_logo
import kards.shared.generated.resources.form_library_name
import kards.shared.generated.resources.form_linked_phone
import kards.shared.generated.resources.form_notes
import kards.shared.generated.resources.form_pick_logo
import kards.shared.generated.resources.form_save_library_card
import kards.shared.generated.resources.form_save_rewards_card
import kards.shared.generated.resources.form_scan_barcode
import kards.shared.generated.resources.form_shop_name_hint
import org.jetbrains.compose.resources.stringResource

class RewardsFormState(
    initialReward: RewardCard? = null,
    initialType: AccountType = AccountType.REWARDS_CARD
) {
    var type by mutableStateOf(initialReward?.type ?: initialType)
    var institution by mutableStateOf(initialReward?.name ?: "")
    var barcode by mutableStateOf(initialReward?.barcode ?: "")
    var barcodeFormat by mutableStateOf(initialReward?.barcodeFormat)
    var linkedPhone by mutableStateOf(initialReward?.linkedPhoneNumber ?: "")
    var notes by mutableStateOf(initialReward?.notes ?: "")

    // Images
    var frontPath by mutableStateOf(initialReward?.frontImagePath)
    var backPath by mutableStateOf(initialReward?.backImagePath)
    var logoPath by mutableStateOf(initialReward?.logoImagePath)

    var hasFrontImage by mutableStateOf(initialReward?.frontImagePath != null)
    var hasBackImage by mutableStateOf(initialReward?.backImagePath != null)
    var hasLogoImage by mutableStateOf(initialReward?.logoImagePath != null)
}

@Composable
fun rememberRewardsFormState(
    reward: RewardCard? = null,
    initialType: AccountType = AccountType.REWARDS_CARD
): RewardsFormState {
    return remember(reward, initialType) { RewardsFormState(reward, initialType) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardsForm(
    state: RewardsFormState,
    onScanFront: () -> Unit,
    onScanBack: () -> Unit,
    onPickLogo: () -> Unit,
    onScanBarcode: () -> Unit,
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

        Text(stringResource(Res.string.form_card_type), style = MaterialTheme.typography.labelLarge)

        // Type Selection
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            val displayedTypes = listOf(AccountType.REWARDS_CARD, AccountType.LIBRARY_CARD)

            displayedTypes.forEach { type ->
                FilterChip(
                    selected = state.type == type,
                    onClick = { state.type = type },
                    label = { Text(type.name.replace("_", " ")) }
                )
            }
        }

        CardKeeperTextField(
            value = state.institution,
            onValueChange = { state.institution = it },
            label = if (state.type == AccountType.REWARDS_CARD) {
                stringResource(Res.string.form_shop_name_hint)
            } else {
                stringResource(Res.string.form_library_name)
            }
        )

        CardKeeperTextField(
            value = state.barcode,
            onValueChange = { state.barcode = it },
            label = stringResource(Res.string.form_barcode_number),
            trailingIcon = {
                IconButton(
                    onClick = onScanBarcode
                ) { Icon(Icons.Filled.PhotoCamera, stringResource(Res.string.form_scan_barcode)) }
            }
        )

        CardKeeperTextField(
            value = state.linkedPhone,
            onValueChange = { state.linkedPhone = it },
            label = stringResource(Res.string.form_linked_phone),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )

        // Logo Picker
        Button(
            onClick = onPickLogo,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Text(
                if (state.hasLogoImage) stringResource(Res.string.form_change_logo)
                else stringResource(Res.string.form_pick_logo)
            )
        }

        CardKeeperTextField(
            value = state.notes,
            onValueChange = { state.notes = it },
            label = stringResource(Res.string.form_notes),
            minLines = 3,
            maxLines = 5
        )

        val saveButtonText = if (state.type == AccountType.REWARDS_CARD) {
            stringResource(Res.string.form_save_rewards_card)
        } else {
            stringResource(Res.string.form_save_library_card)
        }

        CardKeeperSaveButton(
            onClick = { onSave() },
            text = saveButtonText
        )
    }
}
