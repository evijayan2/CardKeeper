package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.ui.theme.DarkWarning
import com.impactflowlabs.cardkeeper.ui.theme.DarkWarningSurface
import com.impactflowlabs.cardkeeper.ui.theme.LightWarning
import com.impactflowlabs.cardkeeper.ui.theme.LightWarningSurface
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.add_or_scan
import kards.shared.generated.resources.home_dismiss_expiring_cd
import kards.shared.generated.resources.home_expiring_many
import kards.shared.generated.resources.home_expiring_single
import kards.shared.generated.resources.home_expiring_soon_cd
import kards.shared.generated.resources.home_tap_to_review
import org.jetbrains.compose.resources.stringResource

/**
 * Centered empty-state card displayed when a Home tab has no stored items.
 */
@Composable
fun EmptyTabState(
    icon: ImageVector,
    message: String,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAddClick,
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                    shape = RoundedCornerShape(9999.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(Res.string.add_or_scan), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Dismissible warning banner surfaced on Home when one or more items expire within
 * [windowDays] (the user's reminder lead time, minimum 30 days).
 */
@Composable
fun ExpiringSoonBanner(
    expiringCount: Int,
    soonestTitle: String?,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    windowDays: Int = 30
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val bannerSurface = if (isDark) DarkWarningSurface else LightWarningSurface
    val bannerInk = if (isDark) DarkWarning else LightWarning
    val headline = if (expiringCount == 1) {
        stringResource(Res.string.home_expiring_single, windowDays)
    } else {
        stringResource(Res.string.home_expiring_many, expiringCount, windowDays)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bannerSurface)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = stringResource(Res.string.home_expiring_soon_cd),
            tint = bannerInk,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = headline,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = bannerInk
            )
            if (!soonestTitle.isNullOrBlank()) {
                Text(
                    text = stringResource(Res.string.home_tap_to_review, soonestTitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = bannerInk.copy(alpha = 0.85f)
                )
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(Res.string.home_dismiss_expiring_cd),
                tint = bannerInk
            )
        }
    }
}
