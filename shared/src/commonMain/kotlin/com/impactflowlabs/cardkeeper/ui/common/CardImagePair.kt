package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_back
import kards.shared.generated.resources.home_card_image_cd
import kards.shared.generated.resources.home_front
import org.jetbrains.compose.resources.stringResource

/**
 * Returns true when at least one card image path is non-null and non-blank.
 */
fun shouldShowCardImagePair(frontImagePath: String?, backImagePath: String?): Boolean {
    return !frontImagePath.isNullOrBlank() || !backImagePath.isNullOrBlank()
}

/**
 * Displays available Front and Back card images side-by-side with 12.dp rounded corners,
 * explicit content descriptions, and >= 48dp clickable targets.
 */
@Composable
fun CardImagePair(
    frontImagePath: String?,
    backImagePath: String?,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    frontLabel: String = stringResource(Res.string.home_front),
    backLabel: String = stringResource(Res.string.home_back)
) {
    if (!shouldShowCardImagePair(frontImagePath, backImagePath)) return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        frontImagePath?.takeIf { it.isNotBlank() }?.let { path ->
            CardImageSlot(
                path = path,
                label = frontLabel,
                onClick = { onImageClick(path) },
                modifier = Modifier.weight(1f)
            )
        }
        backImagePath?.takeIf { it.isNotBlank() }?.let { path ->
            CardImageSlot(
                path = path,
                label = backLabel,
                onClick = { onImageClick(path) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CardImageSlot(
    path: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val platformContext = LocalPlatformContext.current
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.586f)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .clickable(onClick = onClick)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(platformContext)
                    .data(path)
                    .crossfade(true)
                    .build(),
                contentDescription = stringResource(Res.string.home_card_image_cd, label),
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Fit
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
