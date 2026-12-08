package com.vijay.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.runtime.Composable
import com.vijay.cardkeeper.data.entity.Passport
import com.vijay.cardkeeper.ui.common.VaultListItem
import com.vijay.cardkeeper.ui.common.formatVaultLastFour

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
        onClick = onClick,
        trailingBadge = { ExpirationBadge(expiryDateStr = passport.dateOfExpiry) }
    )
}
