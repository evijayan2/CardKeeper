package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.ExpirationsViewModel

@Composable
fun ExpirationsRoute(
    navigateBack: () -> Unit,
    onItemClick: (String) -> Unit,
    viewModel: ExpirationsViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    ExpirationsScreen(
        navigateBack = navigateBack,
        onItemClick = onItemClick,
        viewModel = viewModel
    )
}
