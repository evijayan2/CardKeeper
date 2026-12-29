package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.impactflowlabs.cardkeeper.CardKeeperApplication

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val app = cardKeeperApplication()
            HomeViewModel(
                documentRecordRepository = app.container.documentRecordRepository,
                reminderDays = app.container.userPreferencesRepository.reminderDays,
                isPro = app.container.billingRepository.isPro,
                onPinStatus = { step, ok ->
                    if (com.impactflowlabs.cardkeeper.BuildConfig.DEBUG) {
                        android.util.Log.w("HomeViewModel", "step=$step ok=$ok")
                    }
                }
            )
        }
        initializer { SearchViewModel(cardKeeperApplication().container.searchRepository) }
        initializer {
            SettingsViewModel(
                cardKeeperApplication().container.userPreferencesRepository,
                cardKeeperApplication().container.entitlementManager
            )
        }
        initializer {
            val app = cardKeeperApplication()
            ExpirationsViewModel(
                documentRecordRepository = app.container.documentRecordRepository,
                reminderDays = app.container.userPreferencesRepository.reminderDays
            )
        }
    }
}

/**
 * Extension function to queries for [Application] object and returns an instance of
 * [CardKeeperApplication].
 */
fun CreationExtras.cardKeeperApplication(): CardKeeperApplication =
        (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as CardKeeperApplication)
