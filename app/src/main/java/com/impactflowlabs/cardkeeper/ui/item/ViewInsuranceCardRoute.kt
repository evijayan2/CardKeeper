package com.impactflowlabs.cardkeeper.ui.item

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel
import kotlinx.coroutines.launch

@Composable
fun ViewInsuranceCardRoute(
    cardId: Int,
    navigateBack: () -> Unit,
    onEdit: (Int) -> Unit,
    viewModel: ViewItemViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val card by viewModel.selectedInsuranceCard.collectAsState()

    LaunchedEffect(cardId) {
        viewModel.loadInsuranceCard(cardId)
    }

    // Observe global snackbar messages
    LaunchedEffect(Unit) {
        com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.messages.collect { message ->
            snackbarHostState.showSnackbar(
                message = message.message,
                actionLabel = message.actionLabel,
                withDismissAction = message.withDismissAction,
                duration = androidx.compose.material3.SnackbarDuration.Short
            )
        }
    }

    card?.let { insuranceCard ->
        ViewInsuranceCardScreen(
            card = insuranceCard,
            onBackClick = navigateBack,
            onEditClick = { onEdit(insuranceCard.id) },
            onDeleteClick = {
                viewModel.deleteInsuranceCard(insuranceCard)
                navigateBack()
            },
            onShareClick = {
                com.impactflowlabs.cardkeeper.util.ItemShareUtils.shareItemAsPdf(
                    context = context,
                    itemTitle = "Insurance Card",
                    imagePaths = listOf(
                        "Front" to insuranceCard.frontImagePath.orEmpty(),
                        "Back" to insuranceCard.backImagePath.orEmpty()
                    )
                )
            },
            onCopyContent = { text, label ->
                com.impactflowlabs.cardkeeper.util.SecureClipboardHelper.copy(
                    context = context,
                    label = label,
                    text = text,
                    showCopiedToast = false
                )

                scope.launch {
                    com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.showMessage("$label copied")
                }
            },
            viewModel = viewModel,
            snackbarHostState = snackbarHostState
        )
    }
}
