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
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_card_number
import kards.shared.generated.resources.home_gift_card_cd
import kards.shared.generated.resources.home_gift_card_title
import kards.shared.generated.resources.home_insurance_card_cd
import kards.shared.generated.resources.home_phone_prefix
import kards.shared.generated.resources.home_rewards_card_cd
import kards.shared.generated.resources.home_rewards_card_title
import org.jetbrains.compose.resources.stringResource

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
        iconContentDescription = stringResource(
            Res.string.home_insurance_card_cd,
            card.providerName,
            card.type.name
        ),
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
        subtitle = if (masked.isNotBlank()) {
            stringResource(Res.string.home_card_number, masked)
        } else {
            stringResource(Res.string.home_gift_card_title)
        },
        fallbackIcon = Icons.Filled.CardGiftcard,
        iconContentDescription = stringResource(Res.string.home_gift_card_cd, giftCard.providerName),
        imagePath = giftCard.logoImagePath ?: giftCard.frontImagePath,
        onClick = { onItemClick(giftCard.id) }
    )
}

@Composable
fun RewardsCardItem(rewardCard: RewardCard, onItemClick: (Int) -> Unit) {
    val maskedBarcode = formatVaultLastFour(rewardCard.barcode)

    VaultListItem(
        title = rewardCard.name,
        subtitle = maskedBarcode.ifBlank { stringResource(Res.string.home_rewards_card_title) },
        secondaryText = rewardCard.linkedPhoneNumber?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_phone_prefix, it)
        },
        fallbackIcon = Icons.Filled.CardGiftcard,
        iconContentDescription = stringResource(Res.string.home_rewards_card_cd, rewardCard.name),
        imagePath = rewardCard.logoImagePath ?: rewardCard.frontImagePath,
        onClick = { onItemClick(rewardCard.id) }
    )
}
