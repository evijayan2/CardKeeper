package com.impactflowlabs.cardkeeper.ui.monetization

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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

/**
 * Contextual Kards Pro paywall (KARDS-304). Shows the trigger-specific headline, the dynamic
 * Play price (or cached price), pending state and Restore Purchase. Auto-dismisses once Pro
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Kards Pro",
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
                text = "One-Time Purchase — No Subscription",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (proState.isPending) {
                Text(
                    text = "Payment pending — Pro will unlock automatically once Google Play confirms.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = priceLine(proState),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (proState.storeAvailable == false) {
                Text(
                    text = "Store unavailable. Buying is disabled until Google Play is reachable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            proState.message?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onBuy,
                enabled = proState.canBuy && !proState.isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (proState.isBusy) "Please wait…" else "Unlock Kards Pro")
            }
            TextButton(
                onClick = onRestore,
                enabled = !proState.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restore Purchase")
            }
            Text(
                text = "Your vault stays encrypted and works offline. Pro only unlocks paid extras.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun priceLine(proState: EntitlementState): String = when {
    proState.priceText != null -> "${proState.priceText} · one-time purchase"
    proState.storeAvailable == false -> "Store unavailable"
    proState.storeAvailable == null -> "Checking Google Play…"
    else -> "Price unavailable right now"
}
