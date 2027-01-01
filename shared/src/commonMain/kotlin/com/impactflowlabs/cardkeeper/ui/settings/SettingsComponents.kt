package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.monetization.EntitlementState
import com.impactflowlabs.cardkeeper.monetization.priceLine
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.kards_pro
import kards.shared.generated.resources.payment_pending
import kards.shared.generated.resources.pro_is_active
import kards.shared.generated.resources.set_please_wait
import kards.shared.generated.resources.set_pro_free_full
import kards.shared.generated.resources.set_restore_purchases
import kards.shared.generated.resources.set_unlock_pro
import kards.shared.generated.resources.store_unavailable
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
internal fun KardsProSection(
    proState: EntitlementState,
    onBuyPro: (() -> Unit)?,
    onRestorePurchases: (() -> Unit)?
) {
    SettingsSection(title = stringResource(Res.string.kards_pro)) {
        when {
            proState.isPro -> Text(
                text = stringResource(Res.string.pro_is_active),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            proState.isPending -> Text(
                text = stringResource(Res.string.payment_pending),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            else -> Text(
                text = stringResource(Res.string.set_pro_free_full),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        if (!proState.isPro) {
            Text(
                text = proState.priceLine(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (proState.storeAvailable == false && proState.priceText != null && proState.message == null && !proState.isPro) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.store_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        proState.message?.let { status ->
            Spacer(modifier = Modifier.height(8.dp))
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

        if (!proState.isPro) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { onBuyPro?.invoke() },
                enabled = proState.canBuy && !proState.isBusy && onBuyPro != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (proState.isBusy) stringResource(Res.string.set_please_wait) else stringResource(Res.string.set_unlock_pro))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = { onRestorePurchases?.invoke() },
            enabled = onRestorePurchases != null && !proState.isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(Res.string.set_restore_purchases))
        }
    }
}

@Composable
internal fun LegalRow(text: String, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun SettingsRadioOption(selected: Boolean, onClick: () -> Unit, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}