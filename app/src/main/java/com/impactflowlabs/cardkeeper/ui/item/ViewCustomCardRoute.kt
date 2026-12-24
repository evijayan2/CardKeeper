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
fun ViewCustomCardRoute(
    customCardId: Int,
    navigateBack: () -> Unit,
    onEdit: (Int) -> Unit,
    viewModel: ViewItemViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val card by viewModel.selectedCustomCard.collectAsState()

    LaunchedEffect(customCardId) {
        viewModel.loadCustomCard(customCardId)
    }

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

    ViewCustomCardScreen(
        customCardId = customCardId,
        navigateBack = navigateBack,
        onEditClick = onEdit,
        onShareClick = card?.let { customCard ->
            {
                com.impactflowlabs.cardkeeper.util.ItemShareUtils.shareItemAsPdf(
                    context = context,
                    itemTitle = customCard.title.ifBlank { "Custom Card" },
                    imagePaths = listOf(
                        "Front" to customCard.frontImagePath.orEmpty(),
                        "Back" to customCard.backImagePath.orEmpty()
                    ) + customCard.extraImagePaths.mapIndexed { index, path -> "Page ${index + 1}" to path }
                )
            }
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
