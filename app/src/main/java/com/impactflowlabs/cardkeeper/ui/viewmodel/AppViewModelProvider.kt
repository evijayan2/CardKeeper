package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.impactflowlabs.cardkeeper.CardKeeperApplication

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            HomeViewModel(
                    cardKeeperApplication().container.financialRepository,
                    cardKeeperApplication().container.identityRepository,
                    cardKeeperApplication().container.passportRepository,
                    cardKeeperApplication().container.greenCardRepository,
                    cardKeeperApplication().container.aadharCardRepository,
                    cardKeeperApplication().container.giftCardRepository,
                    cardKeeperApplication().container.panCardRepository,
                    cardKeeperApplication().container.rewardCardRepository,
                    cardKeeperApplication().container.insuranceCardRepository,
                    cardKeeperApplication().container.organizationRepository,
                    cardKeeperApplication().container.customCardRepository,
                    cardKeeperApplication().container.documentRecordRepository
            )
        }
        initializer {
            val app = cardKeeperApplication()
            val workManager = androidx.work.WorkManager.getInstance(app)
            val scheduler = object : com.impactflowlabs.cardkeeper.domain.ExpirationScheduler {
                override fun scheduleExpirationCheck() {
                    val request = androidx.work.OneTimeWorkRequestBuilder<com.impactflowlabs.cardkeeper.worker.ExpirationCheckWorker>()
                            .build()
                    workManager.enqueue(request)
                }
            }
            AddItemViewModel(
                    app.container.financialRepository,
                    app.container.identityRepository,
                    app.container.passportRepository,
                    app.container.greenCardRepository,
                    app.container.aadharCardRepository,

                    app.container.giftCardRepository,
                    app.container.panCardRepository,
                    app.container.rewardCardRepository,
                    app.container.insuranceCardRepository,
                    app.container.customCardRepository,
                    scheduler,
                    app.container.organizationRepository,
                    app.container.documentRecordRepository,
                    app.container.vaultWriteLock.migrationMutex(),
                    app.container.entitlementManager
            )
        }
        initializer { 
            val app = cardKeeperApplication()
            ViewItemViewModel(
                app.container.financialRepository,
                app.container.giftCardRepository,
                app.container.identityRepository,
                app.container.passportRepository,
                app.container.greenCardRepository,
                app.container.aadharCardRepository,
                app.container.panCardRepository,
                app.container.rewardCardRepository,
                app.container.insuranceCardRepository,
                app.container.organizationRepository,
                app.container.customCardRepository,
                app.container.vaultWriteLock.migrationMutex()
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
                app.container.passportRepository,
                app.container.identityRepository,
                app.container.financialRepository,
                app.container.greenCardRepository,
                app.container.insuranceCardRepository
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
