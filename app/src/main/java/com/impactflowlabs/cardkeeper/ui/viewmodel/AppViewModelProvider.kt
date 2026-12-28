package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.impactflowlabs.cardkeeper.CardKeeperApplication

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            HomeViewModel(cardKeeperApplication().container.documentRecordRepository)
        }
        initializer { SearchViewModel(cardKeeperApplication().container.searchRepository) }
        initializer {
            SettingsViewModel(
                cardKeeperApplication().container.userPreferencesRepository,
                cardKeeperApplication().container.entitlementManager
            )
        }
        initializer {
            ExpirationsViewModel(cardKeeperApplication().container.documentRecordRepository)
        }
    }
}

/**
 * Extension function to queries for [Application] object and returns an instance of
 * [CardKeeperApplication].
 */
fun CreationExtras.cardKeeperApplication(): CardKeeperApplication =
        (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as CardKeeperApplication)
