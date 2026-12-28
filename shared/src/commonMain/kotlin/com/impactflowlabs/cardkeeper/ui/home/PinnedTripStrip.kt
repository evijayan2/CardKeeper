package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord

/**
 * Horizontal "Pinned / Active Trip" strip above the Home tabs (KARDS-307).
 * Shows up to [com.impactflowlabs.cardkeeper.ui.viewmodel.MAX_PINNED_DOCUMENTS] cards and
 * hides itself when nothing is pinned.
 */
@Composable
fun PinnedTripStrip(
    documents: List<DocumentRecord>,
    onDocumentClick: (String) -> Unit,
    onUnpin: (DocumentRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    if (documents.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Pinned / Active Trip",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(documents, key = { it.id }) { document ->
                PinnedDocumentCard(
                    document = document,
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
    onClick: () -> Unit,
    onUnpin: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(180.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = document.displayTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onUnpin) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Unpin ${document.displayTitle}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = document.category.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
