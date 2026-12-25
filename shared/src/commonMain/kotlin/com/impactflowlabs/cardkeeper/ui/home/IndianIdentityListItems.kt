package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag

@Composable
fun AadharCardItem(aadhar: AadharCard, onItemClick: (Int) -> Unit) {
    val rawNumber = aadhar.uid?.takeIf { it.isNotBlank() } ?: aadhar.maskedAadhaarNumber
    val masked = formatVaultLastFour(rawNumber)
    val subtitle = listOfNotNull(
        aadhar.holderName.takeIf { it.isNotBlank() },
        masked.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = "Aadhaar Card",
        subtitle = subtitle,
        secondaryText = aadhar.dob.takeIf { it.isNotBlank() }?.let { "DOB: $it" },
        fallbackIcon = Icons.Filled.Badge,
        iconContentDescription = "Aadhaar Card",
        imagePath = aadhar.frontImagePath,
        regionTag = resolveRegionTag("in"),
        onClick = { onItemClick(aadhar.id) }
    )
}

@Composable
fun PanCardItem(pan: PanCard, onItemClick: (Int) -> Unit) {
    val maskedPan = formatVaultLastFour(pan.panNumber)
    val subtitle = listOfNotNull(
        pan.holderName.takeIf { it.isNotBlank() }?.uppercase(),
        maskedPan.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = "PAN Card",
        subtitle = subtitle,
        secondaryText = pan.dob?.takeIf { it.isNotBlank() }?.let { "DOB: $it" },
        fallbackIcon = Icons.Filled.Badge,
        iconContentDescription = "PAN Card",
        imagePath = pan.frontImagePath,
        regionTag = resolveRegionTag("in"),
        onClick = { onItemClick(pan.id) }
    )
}
