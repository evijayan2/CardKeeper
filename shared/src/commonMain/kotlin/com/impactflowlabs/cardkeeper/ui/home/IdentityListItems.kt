package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.runtime.Composable
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.ui.common.RegionTag
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_expires_prefix
import kards.shared.generated.resources.home_green_card_cd
import kards.shared.generated.resources.home_green_card_title
import kards.shared.generated.resources.home_identity_doc_cd
import org.jetbrains.compose.resources.stringResource

@Composable
fun GreenCardItem(
    gc: GreenCard,
    onItemClick: (Int) -> Unit,
    regionTag: RegionTag? = null
) {
    val fullName = listOf(gc.givenName, gc.surname).filter { it.isNotBlank() }.joinToString(" ")
    val maskedUscis = formatVaultLastFour(gc.uscisNumber)
    val subtitle = listOfNotNull(
        fullName.takeIf { it.isNotBlank() },
        maskedUscis.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = stringResource(Res.string.home_green_card_title),
        subtitle = subtitle,
        secondaryText = gc.expiryDate.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_expires_prefix, it)
        },
        fallbackIcon = Icons.Filled.Badge,
        iconContentDescription = stringResource(Res.string.home_green_card_cd),
        imagePath = gc.frontImagePath,
        regionTag = regionTag,
        onClick = { onItemClick(gc.id) },
        trailingBadge = { ExpirationBadge(expiryDateStr = gc.expiryDate) }
    )
}

@Composable
fun IdentityItem(doc: IdentityDocument, onItemClick: (Int) -> Unit) {
    val fallbackIcon = if (doc.type == DocumentType.DRIVER_LICENSE) {
        Icons.Filled.DirectionsCar
    } else {
        Icons.Filled.Badge
    }
    val typeLabel = doc.type.name.split("_").joinToString(" ") { part ->
        part.lowercase().replaceFirstChar { it.uppercase() }
    }
    val maskedDoc = formatVaultLastFour(doc.docNumber)
    val subtitle = listOfNotNull(
        doc.holderName.takeIf { it.isNotBlank() },
        maskedDoc.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = typeLabel,
        subtitle = subtitle.ifBlank { doc.country },
        secondaryText = doc.expiryDate?.takeIf { it.isNotBlank() }?.let {
            stringResource(Res.string.home_expires_prefix, it)
        },
        fallbackIcon = fallbackIcon,
        iconContentDescription = stringResource(Res.string.home_identity_doc_cd, typeLabel),
        imagePath = doc.frontImagePath,
        regionTag = resolveRegionTag(doc.country),
        onClick = { onItemClick(doc.id) },
        trailingBadge = { ExpirationBadge(expiryDateStr = doc.expiryDate) }
    )
}
