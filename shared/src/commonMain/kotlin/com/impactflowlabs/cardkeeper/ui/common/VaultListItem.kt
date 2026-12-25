package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * Returns true when [imagePath] is non-null and non-blank.
 */
fun shouldShowVaultThumbnail(imagePath: String?): Boolean = !imagePath.isNullOrBlank()

/**
 * Formats a sensitive identifier for list subtitles as `•••• 1234` (or `••••` when <= 4 chars).
 */
fun formatVaultLastFour(value: String?): String {
    if (value.isNullOrBlank()) return ""
    val cleaned = value.filterNot { it.isWhitespace() }
    if (cleaned.isEmpty()) return ""
    return if (cleaned.length <= 4) {
        "•".repeat(cleaned.length)
    } else {
        "•••• ${cleaned.takeLast(4)}"
    }
}

/**
 * Display badge metadata for a document's region pack or issuing country.
 */
data class RegionTag(
    val code: String,
    val flag: String
) {
    val label: String get() = "$flag $code"
}

/**
 * Resolves a [packIdOrCountry] slug/ISO code/name into a [RegionTag], returning `null`
 * for global/unknown/blank values so global cards remain uncluttered.
 */
fun resolveRegionTag(packIdOrCountry: String?): RegionTag? {
    val normalized = packIdOrCountry?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    val iso2 = when (normalized) {
        "global", "xx" -> return null
        "in", "ind", "india" -> "IN"
        "us", "usa", "united states", "united states of america" -> "US"
        "gb", "gbr", "uk", "united kingdom" -> "GB"
        "ca", "can", "canada" -> "CA"
        "au", "aus", "australia" -> "AU"
        "de", "deu", "germany" -> "DE"
        else -> normalized.uppercase().takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } } ?: return null
    }
    return RegionTag(code = iso2, flag = iso2ToFlagEmoji(iso2))
}

private fun iso2ToFlagEmoji(iso2: String): String = buildString(4) {
    for (ch in iso2) {
        // Regional indicator symbols occupy U+1F1E6..U+1F1FF (UTF-16 surrogate D83C + DDE6..DDFF).
        append('\uD83C')
        append((0xDDE6 + (ch - 'A')).toChar())
    }
}

/**
 * Compact pill badge rendering a region flag + ISO code (e.g. `🇺🇸 US`, `🇮🇳 IN`).
 */
@Composable
fun RegionTagBadge(
    regionTag: RegionTag,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.25f))
    ) {
        Text(
            text = regionTag.label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Detail TopAppBar title with an optional leading [RegionTagBadge].
 */
@Composable
fun RegionTaggedTitle(
    title: String,
    regionTag: RegionTag?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (regionTag != null) {
            RegionTagBadge(regionTag = regionTag)
        }
        Text(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Shared vault list item card with a 48dp x 32dp visual slot, 12.dp rounded corners,
 * 1.dp outline hairline border, >= 48dp tap target, optional leading [regionTag],
 * and optional trailing badge/content.
 */
@Composable
fun VaultListItem(
    title: String,
    subtitle: String?,
    fallbackIcon: ImageVector,
    iconContentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imagePath: String? = null,
    secondaryText: String? = null,
    regionTag: RegionTag? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    trailingBadge: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(12.dp)
    val platformContext = LocalPlatformContext.current

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (shouldShowVaultThumbnail(imagePath)) {
                    AsyncImage(
                        model = ImageRequest.Builder(platformContext)
                            .data(imagePath)
                            .size(160)
                            .crossfade(true)
                            .build(),
                        contentDescription = iconContentDescription,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = iconContentDescription,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (regionTag != null) {
                        RegionTagBadge(regionTag = regionTag)
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!secondaryText.isNullOrBlank()) {
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailingBadge != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingBadge()
            }
        }
    }
}
