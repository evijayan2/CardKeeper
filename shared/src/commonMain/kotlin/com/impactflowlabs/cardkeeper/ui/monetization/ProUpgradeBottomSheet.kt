package com.impactflowlabs.cardkeeper.ui.monetization

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.monetization.EntitlementState
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.monetization.priceLine
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.kards_pro
import kards.shared.generated.resources.payment_pending
import kards.shared.generated.resources.set_one_time_purchase
import kards.shared.generated.resources.set_please_wait
import kards.shared.generated.resources.set_pro_privacy_note
import kards.shared.generated.resources.set_restore_purchases
import kards.shared.generated.resources.set_unlock_pro
import kards.shared.generated.resources.store_unavailable
import org.jetbrains.compose.resources.stringResource

/**
 * Contextual Kards Pro paywall (KARDS-304). Shows the trigger-specific headline, the dynamic
 * Play price (or cached price), pending state and Restore Purchases. Auto-dismisses once Pro
 * becomes active.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProUpgradeBottomSheet(
    trigger: ProTrigger,
    proState: EntitlementState,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(proState.isPro) {
        if (proState.isPro) onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(Res.string.kards_pro),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = trigger.headline,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = trigger.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(Res.string.set_one_time_purchase),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (proState.isPending) {
                Text(
                    text = stringResource(Res.string.payment_pending),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = proState.priceLine(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (proState.storeAvailable == false && proState.priceText != null && proState.message == null) {
                Text(
                    text = stringResource(Res.string.store_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            proState.message?.let { status ->
                // Show the failure in an error banner so it stands out from normal copy.
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
            Button(
                onClick = onBuy,
                enabled = proState.canBuy && !proState.isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (proState.isBusy) stringResource(Res.string.set_please_wait) else stringResource(Res.string.set_unlock_pro))
            }
            TextButton(
                onClick = onRestore,
                enabled = !proState.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.set_restore_purchases))
            }
            Text(
                text = stringResource(Res.string.set_pro_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

