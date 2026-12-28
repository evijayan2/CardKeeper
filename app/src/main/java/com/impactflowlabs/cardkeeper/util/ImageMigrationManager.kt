package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.util.Log
import com.impactflowlabs.cardkeeper.BuildConfig
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Encrypts legacy plaintext card images and repairs their stored paths. Runs inside the startup
 * write lock; failures propagate so MainActivity can show the retry screen instead of hiding a
 * half-migrated vault.
 */
class ImageMigrationManager(
    private val context: Context,
    private val financialRepository: FinancialRepository,
    private val identityRepository: IdentityRepository,
    private val passportRepository: PassportRepository,
    private val greenCardRepository: GreenCardRepository,
    private val aadharCardRepository: AadharCardRepository,
    private val insuranceCardRepository: InsuranceCardRepository,
    private val giftCardRepository: GiftCardRepository,
    private val panCardRepository: PanCardRepository,
    private val rewardCardRepository: RewardCardRepository,
    private val customCardRepository: CustomCardRepository,
    private val migrationMutex: Mutex = Mutex()
) {

    suspend fun performMigration() {
        migrationMutex.withLock {
            performMigrationLocked()
        }
    }

    internal suspend fun performMigrationLocked() {
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("app_meta", Context.MODE_PRIVATE)
            if (BuildConfig.DEBUG) Log.i(TAG, "Starting image migration or repair")
            migrateFinancialAccounts()
            migrateIdentityDocuments()
            migrateInsuranceCards()
            migratePassports()
            migrateGreenCards()
            migrateAadharCards()
            migrateGiftCards()
            migratePanCards()
            migrateRewardCards()
            migrateCustomCards()
            prefs.edit().putBoolean("image_migration_complete", true).apply()
            if (BuildConfig.DEBUG) Log.i(TAG, "Image migration or repair completed")
        }
    }

    private suspend fun migrateFinancialAccounts() {
        financialRepository.allAccounts.first().forEach { account ->
            migrateRecordImages(
                front = account.frontImagePath,
                back = account.backImagePath,
                logo = account.logoImagePath
            ) { images ->
                financialRepository.updateAccount(
                    account.copy(
                        frontImagePath = images.front,
                        backImagePath = images.back,
                        logoImagePath = images.logo
                    )
                )
            }
        }
    }

    private suspend fun migrateIdentityDocuments() {
        identityRepository.allDocuments.first().forEach { doc ->
            migrateRecordImages(front = doc.frontImagePath, back = doc.backImagePath) { images ->
                identityRepository.updateDocument(
                    doc.copy(frontImagePath = images.front, backImagePath = images.back)
                )
            }
        }
    }

    private suspend fun migrateInsuranceCards() {
        insuranceCardRepository.allInsuranceCards.first().forEach { card ->
            migrateRecordImages(front = card.frontImagePath, back = card.backImagePath) { images ->
                insuranceCardRepository.update(
                    card.copy(frontImagePath = images.front, backImagePath = images.back)
                )
            }
        }
    }

    private suspend fun migratePassports() {
        passportRepository.allPassports.first().forEach { passport ->
            migrateRecordImages(
                front = passport.frontImagePath,
                back = passport.backImagePath,
                extra = passport.extraImagePaths
            ) { images ->
                passportRepository.update(
                    passport.copy(
                        frontImagePath = images.front,
                        backImagePath = images.back,
                        extraImagePaths = images.extra
                    )
                )
            }
        }
    }

    private suspend fun migrateGreenCards() {
        greenCardRepository.allGreenCards.first().forEach { card ->
            migrateRecordImages(front = card.frontImagePath, back = card.backImagePath) { images ->
                greenCardRepository.update(
                    card.copy(frontImagePath = images.front, backImagePath = images.back)
                )
            }
        }
    }

    private suspend fun migrateAadharCards() {
        aadharCardRepository.allAadharCards.first().forEach { card ->
            migrateRecordImages(front = card.frontImagePath, back = card.backImagePath) { images ->
                aadharCardRepository.update(
                    card.copy(frontImagePath = images.front, backImagePath = images.back)
                )
            }
        }
    }

    private suspend fun migrateGiftCards() {
        giftCardRepository.getAllGiftCards().first().forEach { card ->
            migrateRecordImages(
                front = card.frontImagePath,
                back = card.backImagePath,
                logo = card.logoImagePath
            ) { images ->
                giftCardRepository.updateGiftCard(
                    card.copy(
                        frontImagePath = images.front,
                        backImagePath = images.back,
                        logoImagePath = images.logo
                    )
                )
            }
        }
    }

    private suspend fun migratePanCards() {
        panCardRepository.allPanCards.first().forEach { card ->
            migrateRecordImages(front = card.frontImagePath, back = card.backImagePath) { images ->
                panCardRepository.update(
                    card.copy(frontImagePath = images.front, backImagePath = images.back)
                )
            }
        }
    }

    private suspend fun migrateRewardCards() {
        rewardCardRepository.getAllRewardCards().first().forEach { card ->
            migrateRecordImages(
                front = card.frontImagePath,
                back = card.backImagePath,
                logo = card.logoImagePath
            ) { images ->
                rewardCardRepository.updateRewardCard(
                    card.copy(
                        frontImagePath = images.front,
                        backImagePath = images.back,
                        logoImagePath = images.logo
                    )
                )
            }
        }
    }

    private suspend fun migrateCustomCards() {
        customCardRepository.getAllCustomCards().first().forEach { card ->
            migrateRecordImages(
                front = card.frontImagePath,
                back = card.backImagePath,
                logo = card.logoImagePath,
                extra = card.extraImagePaths
            ) { images ->
                customCardRepository.updateCustomCard(
                    card.copy(
                        frontImagePath = images.front,
                        backImagePath = images.back,
                        logoImagePath = images.logo,
                        extraImagePaths = images.extra
                    )
                )
            }
        }
    }

    /** Migrates the images of one record, persists the new paths, then deletes the old files. */
    private suspend fun migrateRecordImages(
        front: String?,
        back: String?,
        logo: String? = null,
        extra: List<String> = emptyList(),
        update: suspend (MigratedImages) -> Unit
    ) {
        val filesToDelete = mutableListOf<File>()
        var changed = false
        fun migrate(path: String?): String? {
            val migrated = migratePath(path, filesToDelete) ?: return path
            changed = true
            return migrated
        }
        val images = MigratedImages(
            front = migrate(front),
            back = migrate(back),
            logo = migrate(logo),
            extra = extra.map { path -> migrate(path) ?: path }
        )
        if (!changed) return
        update(images)
        filesToDelete.forEach { file -> runCatching { file.delete() } }
    }

    private fun migratePath(path: String?, filesToDelete: MutableList<File>): String? {
        if (path.isNullOrEmpty()) return null

        val appImageDirectory = context.getDir("card_images", Context.MODE_PRIVATE)
        val file = File(path)

        if (path.endsWith(".enc")) {
            if (file.exists()) return null
            return findRestoredCardImageFile(path, appImageDirectory)?.absolutePath
        }

        val newPath = if (path.endsWith(".jpg")) {
            path.removeSuffix(".jpg") + ".enc"
        } else {
            "$path.enc"
        }
        val newFile = File(newPath)

        // Case 1: plaintext image exists -> encrypt it and queue the old file for deletion.
        if (file.exists()) {
            try {
                encryptFile(file, newFile)
                if (newFile.exists() && newFile.length() > 0) {
                    filesToDelete.add(file)
                    return newPath
                }
            } catch (e: Exception) {
                if (newFile.exists()) newFile.delete()
                if (BuildConfig.DEBUG) Log.w(TAG, "Image encryption failed: ${e.javaClass.simpleName}")
                throw e
            }
        }
        // Case 2: plaintext image is missing, but its encrypted file exists -> repair the path.
        else if (newFile.exists() && newFile.length() > 0) {
            if (BuildConfig.DEBUG) Log.i(TAG, "Found existing encrypted image and repairing its record path")
            return newPath
        } else {
            return findRestoredCardImageFile(path, appImageDirectory)?.absolutePath
        }

        return null
    }

    private data class MigratedImages(
        val front: String?,
        val back: String?,
        val logo: String?,
        val extra: List<String>
    )

    private companion object {
        const val TAG = "ImageMigration"
    }
}
