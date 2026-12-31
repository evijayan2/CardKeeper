package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.ui.common.RegionTag
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_aadhaar_title
import kards.shared.generated.resources.home_dob_prefix
import kards.shared.generated.resources.home_pan_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun AadharCardItem(
    aadhar: AadharCard,
    onItemClick: (Int) -> Unit,
    regionTag: RegionTag? = null
) {
    val rawNumber = aadhar.uid?.takeIf { it.isNotBlank() } ?: aadhar.maskedAadhaarNumber
    val masked = formatVaultLastFour(rawNumber)
    val subtitle = listOfNotNull(
        aadhar.holderName.takeIf { it.isNotBlank() },
        masked.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = stringResource(Res.string.home_aadhaar_title),
        subtitle = subtitle,
        secondaryText = aadhar.dob.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_dob_prefix, it)
        },
        fallbackIcon = Icons.Filled.Badge,
        iconContentDescription = stringResource(Res.string.home_aadhaar_title),
        imagePath = aadhar.frontImagePath,
        regionTag = regionTag,
        onClick = { onItemClick(aadhar.id) }
    )
}

@Composable
fun PanCardItem(
    pan: PanCard,
    onItemClick: (Int) -> Unit,
    regionTag: RegionTag? = null
) {
    val maskedPan = formatVaultLastFour(pan.panNumber)
    val subtitle = listOfNotNull(
        pan.holderName.takeIf { it.isNotBlank() }?.uppercase(),
        maskedPan.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = stringResource(Res.string.home_pan_title),
        subtitle = subtitle,
        secondaryText = pan.dob?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_dob_prefix, it)
        },
        fallbackIcon = Icons.Filled.Badge,
        iconContentDescription = stringResource(Res.string.home_pan_title),
        imagePath = pan.frontImagePath,
        regionTag = regionTag,
        onClick = { onItemClick(pan.id) }
    )
}
