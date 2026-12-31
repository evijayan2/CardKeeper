package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import com.impactflowlabs.cardkeeper.util.LogoUtils
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.ic_brand_amex
import kards.shared.generated.resources.ic_brand_capitolone
import kards.shared.generated.resources.ic_brand_discover
import kards.shared.generated.resources.ic_brand_mastercard
import kards.shared.generated.resources.ic_brand_rupay
import kards.shared.generated.resources.ic_brand_visa
import kards.shared.generated.resources.home_copy_number_cd
import kards.shared.generated.resources.home_exp_prefix
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun FinancialAccountItem(
    account: FinancialAccount,
    onItemClick: (Int) -> Unit,
    onCopyContent: (String) -> Unit
) {
    val fallbackIcon = if (account.type == AccountType.BANK_ACCOUNT) {
        Icons.Filled.AccountBalance
    } else {
        Icons.Filled.CreditCard
    }
    val subtitleParts = listOfNotNull(
        account.accountName.takeIf { it.isNotBlank() },
        formatVaultLastFour(account.number).takeIf { it.isNotBlank() }
    )

    VaultListItem(
        title = account.institutionName,
        subtitle = subtitleParts.joinToString(" • "),
        secondaryText = account.expiryDate?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_exp_prefix, it)
        },
        fallbackIcon = fallbackIcon,
        iconContentDescription = "${account.institutionName} ${account.type.name.replace("_", " ")}",
        imagePath = account.frontImagePath,
        onClick = { onItemClick(account.id) },
        trailingBadge = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ExpirationBadge(expiryDateStr = account.expiryDate)
                IconButton(
                    onClick = { onCopyContent(account.number) },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(Res.string.home_copy_number_cd, account.institutionName),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    )
}

@Composable
fun getAccountColor(account: FinancialAccount): Color {
    if (account.colorTheme != null) {
        return Color(account.colorTheme)
    }
    val brandColor = LogoUtils.getBrandColor(account.institutionName, account.cardNetwork)
    if (brandColor != null) {
        return Color(brandColor)
    }
    return when (account.type) {
        AccountType.CREDIT_CARD, AccountType.DEBIT_CARD -> Color(0xFF2C3E50)
        AccountType.BANK_ACCOUNT -> Color(0xFFF8F9FA)
        else -> MaterialTheme.colorScheme.surface
    }
}

@Composable
fun getCardLogoResId(network: String?): DrawableResource? {
    if (network == null) return null
    return when {
        network.contains("Visa", ignoreCase = true) -> Res.drawable.ic_brand_visa
        network.contains("Master", ignoreCase = true) -> Res.drawable.ic_brand_mastercard
        network.contains("Amex", ignoreCase = true) -> Res.drawable.ic_brand_amex
        network.contains("Discover", ignoreCase = true) -> Res.drawable.ic_brand_discover
        network.contains("Capital", ignoreCase = true) -> Res.drawable.ic_brand_capitolone
        network.contains("Rupay", ignoreCase = true) -> Res.drawable.ic_brand_rupay
        else -> null
    }
}
