package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.RegionTagBadge
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_active_trip
import kards.shared.generated.resources.home_document_fallback
import kards.shared.generated.resources.home_unpin_item_cd
import kards.shared.generated.resources.pinned
import org.jetbrains.compose.resources.stringResource

/**
 * Horizontal "Pinned / Active Trip" strip above the Home tabs (KARDS-307).
 * Shows up to 4 cards for Free users (10 for Pro) and hides itself when nothing is pinned.
 */
@Composable
fun PinnedTripStrip(
    documents: List<DocumentRecord>,
    onDocumentClick: (String) -> Unit,
    onUnpin: (DocumentRecord) -> Unit,
    modifier: Modifier = Modifier,
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    packCountriesByPackId: Map<String, String> = emptyMap(),
    localeTag: String? = null
) {
    if (documents.isEmpty()) return
    val activeLocaleTag = localeTag ?: Locale.current.toLanguageTag()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = stringResource(Res.string.pinned),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Text(
                    text = stringResource(Res.string.home_active_trip),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(documents, key = { it.id }) { document ->
                PinnedDocumentCard(
                    document = document,
                    packDocumentTypesById = packDocumentTypesById,
                    packCountriesByPackId = packCountriesByPackId,
                    localeTag = activeLocaleTag,
                    onClick = { onDocumentClick(document.id) },
                    onUnpin = { onUnpin(document) }
                )
            }
        }
    }
}

@Composable
private fun PinnedDocumentCard(
    document: DocumentRecord,
    packDocumentTypesById: Map<String, ResolvedDocumentType>,
    packCountriesByPackId: Map<String, String>,
    localeTag: String,
    onClick: () -> Unit,
    onUnpin: () -> Unit
) {
    val listText = remember(document.fieldsJson, document.qualifiedTypeId, document.displayTitle, packDocumentTypesById) {
        buildDynamicListText(document, packDocumentTypesById[document.qualifiedTypeId])
    }
    val regionTag = remember(document.packId, packCountriesByPackId) {
        resolveRegionTag(packCountriesByPackId[document.packId] ?: document.packId)
    }
    val icon = remember(document.category, document.qualifiedTypeId, document.fieldsJson) {
        categoryIcon(document)
    }
    val documentFallback = stringResource(Res.string.home_document_fallback)
    val typeLabel = remember(document.displayTitle, document.qualifiedTypeId, packDocumentTypesById, documentFallback, localeTag) {
        packDocumentTypesById[document.qualifiedTypeId]?.localizedDisplayName(localeTag)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: formatDocumentTypeLabel(document.qualifiedTypeId, fallback = documentFallback)
    }
    val platformContext = LocalPlatformContext.current
    val hasImage = !document.frontImageRef.isNullOrBlank()

    Card(
        onClick = onClick,
        modifier = Modifier.width(300.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 14.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasImage) {
                        AsyncImage(
                            model = ImageRequest.Builder(platformContext)
                                .data(document.frontImageRef)
                                .size(160)
                                .crossfade(true)
                                .build(),
                            contentDescription = listText.title,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = listText.title,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = typeLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = listText.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!listText.titleAccessory.isNullOrBlank()) {
                            Text(
                                text = listText.titleAccessory,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 100.dp)
                            )
                        }
                    }
                    if (!listText.subtitle.isNullOrBlank()) {
                        Text(
                            text = listText.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onUnpin,
                    modifier = Modifier.padding(end = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = stringResource(Res.string.home_unpin_item_cd, listText.title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            val hasMeta = !listText.secondaryText.isNullOrBlank() || regionTag != null
            if (hasMeta) {
                Row(
                    modifier = Modifier.padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!listText.secondaryText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ) {
                            Text(
                                text = listText.secondaryText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (regionTag != null) {
                        RegionTagBadge(regionTag = regionTag)
                    }
                }
            }
        }
    }
}

private fun categoryIcon(document: DocumentRecord): ImageVector = when (document.category) {
    "finance" -> when (resolveFinanceGroup(document)) {
        FinanceGroup.HEALTH_INSURANCE -> Icons.Filled.MedicalServices
        FinanceGroup.BANK_ACCOUNT -> Icons.Filled.AccountBalance
        else -> Icons.Filled.CreditCard
    }
    "identity" -> Icons.Filled.Badge
    "travel" -> Icons.Filled.Book
    "rewards" -> Icons.Filled.CardGiftcard
    else -> Icons.Filled.Badge
}
