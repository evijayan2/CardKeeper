package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag

@Composable
fun PassportItem(passport: Passport, onClick: () -> Unit) {
    val fullName = listOfNotNull(passport.givenNames, passport.surname)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    val maskedNumber = formatVaultLastFour(passport.passportNumber)
    val subtitle = listOfNotNull(
        fullName.takeIf { it.isNotBlank() },
        maskedNumber.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = "Passport - ${passport.countryCode}",
        subtitle = subtitle,
        secondaryText = passport.dateOfExpiry?.takeIf { it.isNotBlank() }?.let { "Expires: $it" },
        fallbackIcon = Icons.Filled.AccountBox,
        iconContentDescription = "Passport ${passport.countryCode}",
        imagePath = passport.frontImagePath,
        regionTag = resolveRegionTag(passport.countryCode),
        onClick = onClick,
        trailingBadge = { ExpirationBadge(expiryDateStr = passport.dateOfExpiry) }
    )
}
