package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.pack.DocumentTypePreview
import com.impactflowlabs.cardkeeper.pack.RegionPackPreview
import com.impactflowlabs.cardkeeper.pack.formatPreviewCategoryLabel
import com.impactflowlabs.cardkeeper.pack.modeSummary
import com.impactflowlabs.cardkeeper.ui.common.countryFlagEmoji
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.region_pack_preview
import kards.shared.generated.resources.set_capture_summary
import kards.shared.generated.resources.set_close
import kards.shared.generated.resources.set_enable
import kards.shared.generated.resources.set_enable_pack
import kards.shared.generated.resources.set_fields_summary
import kards.shared.generated.resources.set_limited_support_device
import kards.shared.generated.resources.set_limited_support_reason
import kards.shared.generated.resources.set_preview_unavailable
import kards.shared.generated.resources.set_pro_badge
import kards.shared.generated.resources.set_protected_suffix
import kards.shared.generated.resources.set_unlock_with_pro
import kards.shared.generated.resources.version_included_documents
import org.jetbrains.compose.resources.stringResource

/**
 * Preview-Before-You-Pay bottom sheet for an inactive Region Pack (KARDS-306).
 *
 * Displays included document types, capture/scan modes, field labels, and degraded indicators
 * without enabling the pack. Tapping Enable delegates to the caller so entitlement gating and
 * the Pro paywall remain owned by `EntitlementManager` / KARDS-304.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionPackPreviewSheet(
    title: String,
    version: String,
    countryCode: String,
    preview: RegionPackPreview?,
    isLoading: Boolean,
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
    requiresPro: Boolean = false,
    enableLabel: String? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val flag = countryFlagEmoji(countryCode)
    val headerTitle = if (flag.isBlank()) title else "$flag $title"
    val baseName = title.removeSuffix(" Pack").trim().ifBlank { title }
    val resolvedEnableLabel = enableLabel?.takeIf { it.isNotBlank() } ?: when {
        requiresPro -> stringResource(Res.string.set_unlock_with_pro)
        title.endsWith(" Pack") -> stringResource(Res.string.set_enable_pack, baseName)
        else -> stringResource(Res.string.set_enable)
    }
    val canEnable = !isLoading && preview != null && !preview.isUnavailable

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.region_pack_preview),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (requiresPro) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(Res.string.set_pro_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(Res.string.version_included_documents, version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                preview == null || preview.isUnavailable -> {
                    PreviewNoticeCard(
                        message = preview?.failureReason
                            ?: stringResource(Res.string.set_preview_unavailable)
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (preview.failureReason != null) {
                            PreviewNoticeCard(message = preview.failureReason)
                        }
                        preview.documents.forEach { document ->
                            DocumentTypePreviewCard(document = document)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onEnable,
                enabled = canEnable,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(resolvedEnableLabel)
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.set_close))
            }
        }
    }
}

@Composable
private fun PreviewNoticeCard(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun DocumentTypePreviewCard(document: DocumentTypePreview) {
    val modeSummary = document.modeSummary()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = document.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = formatPreviewCategoryLabel(document.category),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (modeSummary.isNotBlank()) {
                Text(
                    text = stringResource(Res.string.set_capture_summary, modeSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (document.isDegraded) {
                Text(
                    text = document.degradationReason
                        ?.takeIf { it.isNotBlank() }
                        ?.let { stringResource(Res.string.set_limited_support_reason, it) }
                        ?: stringResource(Res.string.set_limited_support_device),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (document.fields.isNotEmpty()) {
                val protectedSuffix = stringResource(Res.string.set_protected_suffix)
                val fieldSummary = document.fields.joinToString(", ") { field ->
                    if (field.sensitive) "${field.label} $protectedSuffix" else field.label
                }
                Text(
                    text = stringResource(Res.string.set_fields_summary, fieldSummary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
