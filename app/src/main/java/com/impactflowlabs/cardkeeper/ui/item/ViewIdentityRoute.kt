package com.impactflowlabs.cardkeeper.ui.item

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel

@Composable
fun ViewIdentityRoute(
    documentId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    viewModel: ViewItemViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val document by viewModel.selectedIdentityDocument.collectAsState()

    com.impactflowlabs.cardkeeper.ui.item.ViewIdentityScreen(
        documentId = documentId,
        navigateBack = navigateBack,
        onEditClick = onEditClick,
        onShareClick = {
            document?.let { doc ->
                com.impactflowlabs.cardkeeper.util.ItemShareUtils.shareItemAsPdf(
                    context = context,
                    itemTitle = "${doc.type.name.replace("_", " ")} (${doc.country})",
                    imagePaths = listOf(
                        "Front" to doc.frontImagePath.orEmpty(),
                        "Back" to doc.backImagePath.orEmpty()
                    )
                )
            }
        },
        viewModel = viewModel
    )
}
