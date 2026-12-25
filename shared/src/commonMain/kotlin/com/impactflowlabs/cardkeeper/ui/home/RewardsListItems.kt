package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.ui.common.RegionTag
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour

@Composable
fun InsuranceCardItem(
    card: InsuranceCard,
    onItemClick: (Int) -> Unit,
    regionTag: RegionTag? = null
) {
    val maskedPolicy = formatVaultLastFour(card.policyNumber)
    val subtitle = listOfNotNull(
        card.type.name.lowercase().replaceFirstChar { it.uppercase() },
        maskedPolicy.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = card.providerName,
        subtitle = subtitle,
        secondaryText = card.policyHolderName?.takeIf { it.isNotBlank() },
        fallbackIcon = Icons.Filled.MedicalServices,
        iconContentDescription = "${card.providerName} ${card.type.name} insurance card",
        imagePath = card.frontImagePath,
        regionTag = regionTag,
        onClick = { onItemClick(card.id) },
        trailingBadge = { ExpirationBadge(expiryDateStr = card.expiryDate) }
    )
}

@Composable
fun GiftCardItem(giftCard: GiftCard, onItemClick: (Int) -> Unit) {
    val rawNumber = giftCard.qrCode.takeIf { !it.isNullOrEmpty() } ?: giftCard.cardNumber
    val masked = formatVaultLastFour(rawNumber)

    VaultListItem(
        title = giftCard.providerName,
        subtitle = if (masked.isNotBlank()) "Card $masked" else "Gift Card",
        fallbackIcon = Icons.Filled.CardGiftcard,
        iconContentDescription = "${giftCard.providerName} gift card",
        imagePath = giftCard.logoImagePath ?: giftCard.frontImagePath,
        onClick = { onItemClick(giftCard.id) }
    )
}

@Composable
fun RewardsCardItem(rewardCard: RewardCard, onItemClick: (Int) -> Unit) {
    val maskedBarcode = formatVaultLastFour(rewardCard.barcode)

    VaultListItem(
        title = rewardCard.name,
        subtitle = maskedBarcode.ifBlank { "Rewards Card" },
        secondaryText = rewardCard.linkedPhoneNumber?.takeIf { it.isNotBlank() }?.let { "Phone: $it" },
        fallbackIcon = Icons.Filled.CardGiftcard,
        iconContentDescription = "${rewardCard.name} rewards card",
        imagePath = rewardCard.logoImagePath ?: rewardCard.frontImagePath,
        onClick = { onItemClick(rewardCard.id) }
    )
}
