package com.impactflowlabs.cardkeeper.di


import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepositoryImpl
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepositoryImpl
import com.impactflowlabs.cardkeeper.data.repository.SearchRepository

/** AppContainer for manual dependency injection. */
interface AppContainer {
    val financialRepository: FinancialRepository
    val identityRepository: IdentityRepository
    val passportRepository: com.impactflowlabs.cardkeeper.data.repository.PassportRepository
    val greenCardRepository: GreenCardRepository
    val giftCardRepository: GiftCardRepository
    val aadharCardRepository: AadharCardRepository
    val rewardCardRepository: RewardCardRepository
    val panCardRepository: PanCardRepository
    val insuranceCardRepository: InsuranceCardRepository
    val customCardRepository: CustomCardRepository
    val organizationRepository: OrganizationRepository
    val documentRecordRepository: com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
    val searchRepository: SearchRepository
    val userPreferencesRepository: com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
    val imageMigrationManager: com.impactflowlabs.cardkeeper.util.ImageMigrationManager
    val legacyDocumentMigrationManager: com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager
    val backupManager: com.impactflowlabs.cardkeeper.data.backup.AndroidBackupManager
    val vaultWriteLock: com.impactflowlabs.cardkeeper.util.VaultWriteLock
    val billingRepository: com.impactflowlabs.cardkeeper.billing.BillingRepository
    val entitlementManager: com.impactflowlabs.cardkeeper.monetization.EntitlementManager
}

class DefaultAppContainer(private val context: Context) : AppContainer {

    // Serializes migrations, backup export/restore, UI mutations, and pack purges.
    override val vaultWriteLock: com.impactflowlabs.cardkeeper.util.VaultWriteLock =
        com.impactflowlabs.cardkeeper.util.VaultWriteLock()

    // We assume that by the time this is accessed, the secure key is unlocked and cached.
    // If not, it means we bypassed AuthActivity, which is a security violation, so crashing is
    // appropriate.


    private val sqlDriver: app.cash.sqldelight.db.SqlDriver by lazy {
        val key =
                com.impactflowlabs.cardkeeper.util.KeyManager.getPassphraseCopy()
                        ?: throw IllegalStateException("Database accessed before authentication!")
        val factory = net.zetetic.database.sqlcipher.SupportOpenHelperFactory(key)
        AndroidSqliteDriver(
            schema = SqlDelightDatabase.Schema,
            context = context,
            name = "cardkeeper_database",
            factory = factory,
            callback = object : AndroidSqliteDriver.Callback(SqlDelightDatabase.Schema) {
                override fun onConfigure(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    super.onConfigure(db)
                    // Use query() instead of execute() because SQLCipher returns a row for PRAGMA secure_delete.
                    db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
                }
            }
        )
    }

    private val sqlDelightDatabase: SqlDelightDatabase by lazy {
        SqlDelightDatabase(sqlDriver)
    }

    override val financialRepository: FinancialRepository by lazy {
        FinancialRepository(sqlDelightDatabase)
    }

    override val identityRepository: IdentityRepository by lazy {
        IdentityRepository(sqlDelightDatabase)
    }

    override val passportRepository:
            com.impactflowlabs.cardkeeper.data.repository.PassportRepository by lazy {
        com.impactflowlabs.cardkeeper.data.repository.PassportRepository(sqlDelightDatabase)
    }
    override val greenCardRepository: GreenCardRepository by lazy {
        GreenCardRepository(sqlDelightDatabase)
    }

    override val giftCardRepository: GiftCardRepository by lazy {
        com.impactflowlabs.cardkeeper.data.repository.GiftCardRepositoryImpl(sqlDelightDatabase)
    }

    override val aadharCardRepository: AadharCardRepository by lazy {
        AadharCardRepository(sqlDelightDatabase)
    }

    override val documentRecordRepository:
            com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository by lazy {
        com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository(
            queries = sqlDelightDatabase.documentRecordQueries,
            driver = sqlDriver,
            onSearchIndexStatus = { step, ok ->
                if (com.impactflowlabs.cardkeeper.BuildConfig.DEBUG) {
                    android.util.Log.w("DocumentRecordRepository", "step=$step ok=$ok")
                }
            }
        )
    }

    override val rewardCardRepository: RewardCardRepository by lazy {
        RewardCardRepositoryImpl(sqlDelightDatabase)
    }

    override val panCardRepository: PanCardRepository by lazy {
        PanCardRepository(sqlDelightDatabase)
    }

    override val insuranceCardRepository: InsuranceCardRepository by lazy {
        InsuranceCardRepository(sqlDelightDatabase)
    }

    override val customCardRepository: CustomCardRepository by lazy {
        CustomCardRepositoryImpl(sqlDelightDatabase)
    }

    override val organizationRepository: OrganizationRepository by lazy {
        OrganizationRepository(sqlDelightDatabase)
    }

    override val searchRepository: SearchRepository by lazy {
        SearchRepository(documentRecordRepository)
    }

    override val userPreferencesRepository: com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository by lazy {
        val dataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create {
            context.preferencesDataStoreFile("user_preferences")
        }
        com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository(dataStore)
    }

    override val imageMigrationManager: com.impactflowlabs.cardkeeper.util.ImageMigrationManager by lazy {
        com.impactflowlabs.cardkeeper.util.ImageMigrationManager(
            context = context,
            financialRepository = financialRepository,
            identityRepository = identityRepository,
            passportRepository = passportRepository,
            greenCardRepository = greenCardRepository,
            aadharCardRepository = aadharCardRepository,
            insuranceCardRepository = insuranceCardRepository,
            giftCardRepository = giftCardRepository,
            panCardRepository = panCardRepository,
            rewardCardRepository = rewardCardRepository,
            customCardRepository = customCardRepository,
            migrationMutex = vaultWriteLock.migrationMutex()
        )
    }

    override val legacyDocumentMigrationManager: com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager by lazy {
        com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager(
            financialRepository = financialRepository,
            identityRepository = identityRepository,
            passportRepository = passportRepository,
            greenCardRepository = greenCardRepository,
            aadharCardRepository = aadharCardRepository,
            insuranceCardRepository = insuranceCardRepository,
            giftCardRepository = giftCardRepository,
            panCardRepository = panCardRepository,
            rewardCardRepository = rewardCardRepository,
            customCardRepository = customCardRepository,
            organizationRepository = organizationRepository,
            documentRecordRepository = documentRecordRepository,
            expiryIndexStore = com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore(context),
            migrationMutex = vaultWriteLock.migrationMutex()
        )
    }

    override val backupManager: com.impactflowlabs.cardkeeper.data.backup.AndroidBackupManager by lazy {
        com.impactflowlabs.cardkeeper.data.backup.AndroidBackupManager(context, this)
    }

    // KARDS-303: lazy so BillingClient and KeyManager access start only after unlock.
    override val billingRepository: com.impactflowlabs.cardkeeper.billing.BillingRepository by lazy {
        com.impactflowlabs.cardkeeper.billing.BillingRepository(
            gateway = com.impactflowlabs.cardkeeper.billing.PlayBillingGateway(context),
            cacheStore = com.impactflowlabs.cardkeeper.billing.SecurePrefsEntitlementCacheStore(context),
            keyProvider = {
                com.impactflowlabs.cardkeeper.util.KeyManager.deriveKey(
                    com.impactflowlabs.cardkeeper.billing.EntitlementCrypto.CACHE_DOMAIN
                )
            },
            debugForcePro = com.impactflowlabs.cardkeeper.billing.ProTestOverride.isEnabled
        )
    }

    // KARDS-304: lazy and shares the verified BillingRepository Pro flag.
    override val entitlementManager: com.impactflowlabs.cardkeeper.monetization.EntitlementManager by lazy {
        com.impactflowlabs.cardkeeper.monetization.EntitlementManager(
            billingRepository = billingRepository,
            documentRecordRepository = documentRecordRepository
        )
    }
}
