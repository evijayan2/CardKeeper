package com.impactflowlabs.cardkeeper.ui.search

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.SearchViewModel

@Composable
fun SearchRoute(
    onNavigateBack: () -> Unit,
    onDocumentResultClick: (String) -> Unit,
    viewModel: SearchViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    com.impactflowlabs.cardkeeper.ui.search.SearchScreen(
        onNavigateBack = onNavigateBack,
        onDocumentResultClick = onDocumentResultClick,
        viewModel = viewModel
    )
}
