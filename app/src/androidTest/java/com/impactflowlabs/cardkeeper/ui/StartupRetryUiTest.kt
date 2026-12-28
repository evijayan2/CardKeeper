package com.impactflowlabs.cardkeeper.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import io.mockk.every
import io.mockk.spyk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator UI coverage for the startup migration retry path (KARDS-217 / KARDS-304).
 * A seeded legacy row is present. The first legacy-migration attempt fails inside
 * [LegacyDocumentMigrationManager.performMigrationLocked] at its first document-record read.
 * The retry screen must block the vault UI, and Try again must run the real migration to
 * completion: the legacy row becomes a standalone record, the legacy table is cleared, and
 * Home loads.
 */
@RunWith(AndroidJUnit4::class)
class StartupRetryUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var originalContainer: AppContainer

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        originalContainer = app.container
        // Earlier test classes in the same process may have saved cards. Clear them first so
        // the startup migration runs against a deterministic vault.
        clearAllDocumentRecords(app)
        deleteSeededLegacyAccount()
    }

    @After
    fun tearDown() {
        app.container = originalContainer
        // The retry's migration removes the legacy row and creates the migrated record.
        // Clean both so a failure before retry cannot leak state into later tests.
        deleteSeededLegacyAccount()
        originalContainer.documentRecordRepository.deleteById(MIGRATED_RECORD_ID)
    }

    private fun deleteSeededLegacyAccount() {
        runBlocking {
            originalContainer.financialRepository.getAccountById(SEEDED_ACCOUNT.id)
                ?.let { originalContainer.financialRepository.deleteAccount(it) }
        }
    }

    @Test
    fun migrationFailureInsidePerformMigrationLocked_showsRetryScreen_andTryAgainRecovers() {
        // Seed a legacy-table row. The failed attempt must leave it in place; the retry must
        // convert it into a standalone record and clear the legacy table.
        runBlocking { originalContainer.financialRepository.insertAccount(SEEDED_ACCOUNT) }
        assertThat(originalContainer.documentRecordRepository.getById(MIGRATED_RECORD_ID)).isNull()

        val failingContainer = FailingOnceContainer(originalContainer, app)
        app.container = failingContainer

        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText(STARTUP_ERROR_MESSAGE)
            composeTestRule.onNodeWithText(STARTUP_ERROR_MESSAGE).assertIsDisplayed()
            composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription("Add Item").assertDoesNotExist()

            // The failure came from the document-record read inside performMigrationLocked(),
            // not from a container getter or a DI lookup.
            assertThat(failingContainer.documentReadCount).isEqualTo(1)
            assertThat(failingContainer.documentReadFailures).isEqualTo(1)
            // The aborted attempt wrote nothing: the seeded legacy row is still pending.
            assertThat(runBlocking { originalContainer.financialRepository.getAccountById(SEEDED_ACCOUNT.id) })
                .isNotNull()
            assertThat(originalContainer.documentRecordRepository.getById(MIGRATED_RECORD_ID)).isNull()

            composeTestRule.onNodeWithText("Try again").performClick()
            composeTestRule.waitForText("Kards")

            composeTestRule.onNodeWithText("Kards").assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription("Add Item").assertIsDisplayed()
            composeTestRule.onNodeWithText(STARTUP_ERROR_MESSAGE).assertDoesNotExist()
            // Home renders only after the retry's real migration finishes; the second read
            // passed the injected failure point and the seeded legacy row was migrated.
            assertThat(failingContainer.documentReadCount).isEqualTo(2)
            assertThat(failingContainer.documentReadFailures).isEqualTo(1)
            assertThat(originalContainer.documentRecordRepository.getById(MIGRATED_RECORD_ID))
                .isNotNull()
            assertThat(runBlocking { originalContainer.financialRepository.getAccountById(SEEDED_ACCOUNT.id) })
                .isNull()
        }
    }

    /**
     * Delegates to the real container, but returns a real
     * [LegacyDocumentMigrationManager] whose document-record repository throws on its first
     * read. The throw happens inside `performMigrationLocked()` while MainActivity holds the
     * vault write lock. On retry the same manager calls the real repository and completes.
     */
    private class FailingOnceContainer(
        private val delegate: AppContainer,
        context: Context
    ) : AppContainer by delegate {
        private val realDocuments = delegate.documentRecordRepository
        private var shouldFailNextRead = true

        var documentReadCount: Int = 0
            private set
        var documentReadFailures: Int = 0
            private set

        private val documentRepository = spyk(realDocuments).also { spy ->
            every { spy.getAll() } answers {
                documentReadCount += 1
                if (shouldFailNextRead) {
                    shouldFailNextRead = false
                    documentReadFailures += 1
                    throw IllegalStateException("Simulated legacy migration read failure")
                }
                realDocuments.getAll()
            }
            every { spy.upsert(any()) } answers { realDocuments.upsert(firstArg()) }
            every { spy.deleteById(any()) } answers { realDocuments.deleteById(firstArg()) }
        }

        override val legacyDocumentMigrationManager: LegacyDocumentMigrationManager by lazy {
            LegacyDocumentMigrationManager(
                financialRepository = delegate.financialRepository,
                identityRepository = delegate.identityRepository,
                passportRepository = delegate.passportRepository,
                greenCardRepository = delegate.greenCardRepository,
                aadharCardRepository = delegate.aadharCardRepository,
                insuranceCardRepository = delegate.insuranceCardRepository,
                giftCardRepository = delegate.giftCardRepository,
                panCardRepository = delegate.panCardRepository,
                rewardCardRepository = delegate.rewardCardRepository,
                customCardRepository = delegate.customCardRepository,
                organizationRepository = delegate.organizationRepository,
                documentRecordRepository = documentRepository,
                expiryIndexStore = ExpiryIndexStore(context),
                migrationMutex = delegate.vaultWriteLock.migrationMutex()
            )
        }
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }

        private const val STARTUP_ERROR_MESSAGE =
            "Kards could not prepare your vault. Your data is still safe. Try again."
        private const val MIGRATED_RECORD_ID = "migrated:financial:1"
        private val SEEDED_ACCOUNT = FinancialAccount(
            id = 1,
            type = AccountType.CREDIT_CARD,
            institutionName = "Test Bank",
            accountName = "Test Card",
            holderName = "Test User",
            number = "4111"
        )
    }
}
