package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_expires_prefix
import kards.shared.generated.resources.home_passport_cd
import kards.shared.generated.resources.home_passport_title
import org.jetbrains.compose.resources.stringResource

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
        title = stringResource(Res.string.home_passport_title, passport.countryCode),
        subtitle = subtitle,
        secondaryText = passport.dateOfExpiry?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_expires_prefix, it)
        },
        fallbackIcon = Icons.Filled.AccountBox,
        iconContentDescription = stringResource(Res.string.home_passport_cd, passport.countryCode),
        imagePath = passport.frontImagePath,
        regionTag = resolveRegionTag(passport.countryCode),
        onClick = onClick,
        trailingBadge = { ExpirationBadge(expiryDateStr = passport.dateOfExpiry) }
    )
}
