package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * Represents a selectable document/card tile inside [AddItemSheet].
 */
data class AddSheetItem(
    val label: String,
    val category: Int,
    val type: String,
    val icon: ImageVector
)

/**
 * Represents a named section of [AddSheetItem] tiles inside [AddItemSheet].
 */
data class AddSheetGroup(
    val title: String,
    val items: List<AddSheetItem>
)

/**
 * Returns the grouped category sections covering all supported document and card types.
 */
fun addSheetGroups(): List<AddSheetGroup> = listOf(
    AddSheetGroup(
        title = "Finance",
        items = listOf(
            AddSheetItem(
                label = "Credit / Debit Card",
                category = 0,
                type = "CREDIT_CARD",
                icon = Icons.Filled.CreditCard
            ),
            AddSheetItem(
                label = "Bank Account",
                category = 0,
                type = "BANK_ACCOUNT",
                icon = Icons.Filled.AccountBalance
            )
        )
    ),
    AddSheetGroup(
        title = "Identity",
        items = listOf(
            AddSheetItem(
                label = "Driver License",
                category = 1,
                type = "DRIVER_LICENSE",
                icon = Icons.Filled.DirectionsCar
            ),
            AddSheetItem(
                label = "Passport",
                category = 2,
                type = "PASSPORT",
                icon = Icons.Filled.Book
            ),
            AddSheetItem(
                label = "Green Card",
                category = 4,
                type = "GREEN_CARD",
                icon = Icons.Filled.Badge
            ),
            AddSheetItem(
                label = "Aadhaar Card",
                category = 5,
                type = "AADHAR",
                icon = Icons.Filled.Fingerprint
            ),
            AddSheetItem(
                label = "PAN Card",
                category = 7,
                type = "PAN",
                icon = Icons.Filled.AccountBox
            )
        )
    ),
    AddSheetGroup(
        title = "Health & Insurance",
        items = listOf(
            AddSheetItem(
                label = "Insurance Card",
                category = 8,
                type = "INSURANCE",
                icon = Icons.Filled.MedicalServices
            )
        )
    ),
    AddSheetGroup(
        title = "Gift & Rewards",
        items = listOf(
            AddSheetItem(
                label = "Rewards Card",
                category = 3,
                type = "REWARDS_CARD",
                icon = Icons.Filled.Loyalty
            ),
            AddSheetItem(
                label = "Gift Card",
                category = 6,
                type = "GIFT_CARD",
                icon = Icons.Filled.CardGiftcard
            )
        )
    ),
    AddSheetGroup(
        title = "Custom Card",
        items = listOf(
            AddSheetItem(
                label = "Custom Card",
                category = 9,
                type = "CUSTOM_CARD",
                icon = Icons.Filled.Description
            )
        )
    )
)

/**
 * 2-step ModalBottomSheet opened from the Home `+` FAB and empty-state CTAs.
 * Surfaces a primary "Scan Document" CTA and grouped 2-column category sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddItemSheet(
    onDismiss: () -> Unit,
    onScanDocument: () -> Unit,
    onSelectItem: (AddSheetItem) -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Button(
                onClick = onScanDocument,
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp),
                shape = RoundedCornerShape(9999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCodeScanner,
                    contentDescription = "Scan Document",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Scan Document",
                    style = MaterialTheme.typography.titleSmall
                )
            }

            addSheetGroups().forEach { group ->
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.items.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { item ->
                                AddSheetTile(
                                    item = item,
                                    onClick = { onSelectItem(item) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSheetTile(
    item: AddSheetItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.sizeIn(minHeight = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2
            )
        }
    }
}
