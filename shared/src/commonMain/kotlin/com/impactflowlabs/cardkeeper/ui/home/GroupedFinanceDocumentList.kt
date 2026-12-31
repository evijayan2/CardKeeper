package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_collapse_group
import kards.shared.generated.resources.home_expand_group
import kards.shared.generated.resources.home_finance_bank_accounts
import kards.shared.generated.resources.home_finance_credit_cards
import kards.shared.generated.resources.home_finance_debit_cards
import kards.shared.generated.resources.home_finance_health_insurance
import kards.shared.generated.resources.home_finance_other
import org.jetbrains.compose.resources.stringResource

/**
 * Renders Home tab documents in collapsible grouped sections with title, item count pill,
 * and expand/collapse chevron.
 */
@Composable
fun GroupedDocumentList(
    category: String,
    documents: List<DocumentRecord>,
    collapsedGroupKeys: Set<String>,
    onToggleGroup: (String) -> Unit,
    onDocumentClick: (String) -> Unit,
    packDocumentTypesById: Map<String, ResolvedDocumentType>,
    packCountriesByPackId: Map<String, String>,
    onQuickActions: (DocumentRecord) -> Unit,
    localeTag: String = "en"
) {
    val sections = remember(category, documents, packDocumentTypesById, localeTag) {
        groupTabDocuments(
            category = category,
            documents = documents,
            docTypesById = packDocumentTypesById,
            localeTag = localeTag
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        sections.forEach { section ->
            val isCollapsed = section.key in collapsedGroupKeys
            item(key = "header_${section.key}") {
                DocumentSectionHeader(
                    title = homeSectionTitle(section),
                    count = section.documents.size,
                    isCollapsed = isCollapsed,
                    onClick = { onToggleGroup(section.key) }
                )
            }
            if (!isCollapsed) {
                items(section.documents, key = { it.id }) { doc ->
                    DynamicDocumentListItem(
                        record = doc,
                        onClick = onDocumentClick,
                        packDocumentTypesById = packDocumentTypesById,
                        packCountriesByPackId = packCountriesByPackId,
                        onQuickActions = onQuickActions
                    )
                }
            }
        }
    }
}

@Composable
private fun homeSectionTitle(section: HomeDocumentSection): String {
    if (!section.key.startsWith("finance:")) return section.title
    return when (section.key.removePrefix("finance:")) {
        FinanceGroup.HEALTH_INSURANCE.key -> stringResource(Res.string.home_finance_health_insurance)
        FinanceGroup.CREDIT_CARD.key -> stringResource(Res.string.home_finance_credit_cards)
        FinanceGroup.DEBIT_CARD.key -> stringResource(Res.string.home_finance_debit_cards)
        FinanceGroup.BANK_ACCOUNT.key -> stringResource(Res.string.home_finance_bank_accounts)
        FinanceGroup.OTHER.key -> stringResource(Res.string.home_finance_other)
        else -> section.title
    }
}

@Composable
private fun DocumentSectionHeader(
    title: String,
    count: Int,
    isCollapsed: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .sizeIn(minHeight = 40.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Text(
                text = count.toString(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = if (isCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
            contentDescription = if (isCollapsed) {
                stringResource(Res.string.home_expand_group, title)
            } else {
                stringResource(Res.string.home_collapse_group, title)
            },
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
