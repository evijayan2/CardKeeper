package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour

@Composable
fun CustomCardItem(customCard: CustomCard, onItemClick: (Int) -> Unit) {
    val maskedNumber = formatVaultLastFour(customCard.cardNumber)
    val subtitle = listOfNotNull(
        customCard.category.takeIf { it.isNotBlank() },
        maskedNumber.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    VaultListItem(
        title = customCard.title,
        subtitle = subtitle.ifBlank { null },
        secondaryText = customCard.expiryDate?.takeIf { it.isNotBlank() }?.let { "Expires: $it" },
        fallbackIcon = Icons.Filled.Description,
        iconContentDescription = "${customCard.category} card",
        imagePath = customCard.frontImagePath,
        onClick = { onItemClick(customCard.id) },
        trailingBadge = { ExpirationBadge(expiryDateStr = customCard.expiryDate) }
    )
}

@Composable
fun CustomCardList(
    list: List<CustomCard>,
    onItemClick: (Int) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(list, key = { "custom_${it.id}" }) { card ->
            CustomCardItem(card, onItemClick)
        }
    }
}
