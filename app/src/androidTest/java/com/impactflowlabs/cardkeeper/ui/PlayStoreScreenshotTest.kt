package com.impactflowlabs.cardkeeper.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.billing.BillingGateway
import com.impactflowlabs.cardkeeper.billing.BillingGatewayResult
import com.impactflowlabs.cardkeeper.billing.BillingPurchase
import com.impactflowlabs.cardkeeper.billing.GatewayPurchaseState
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import com.impactflowlabs.cardkeeper.worker.buildZeroPiiExpiryEntry
import kotlinx.coroutines.runBlocking
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Captures real Compose app renders for the Play Store listing using synthetic demo data.
 * Outputs PNGs to the app's external files dir (`/sdcard/Android/data/<pkg>/files/playstore_screens`).
 */
@RunWith(AndroidJUnit4::class)
class PlayStoreScreenshotTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication

    @Test
    fun capturePlayStoreScreens() {
        app = ApplicationProvider.getApplicationContext()
        seedDemoVault()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // FLAG_SECURE normally blocks screenshots/recent-apps previews; clear it only for the
            // instrumentation capture so the Play Store listing can record the real UI.
            scenario.onActivity { activity ->
                activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
            grantPro(app)
            composeTestRule.waitForText("Kards", 15_000)
            settle()
            capture("01-home-finance")

            // Identity tab
            clickTab("Identity")
            composeTestRule.waitForText("Aadhaar Card", 10_000)
            settle()
            capture("03-identity-insurance")

            // Travel tab
            clickTab("Travel")
            composeTestRule.waitForText("Green Card (PR)", 10_000)
            settle()
            capture("05-travel-passports")

            // Rewards tab + barcode detail
            clickTab("Rewards")
            composeTestRule.waitUntil(10_000) {
                composeTestRule.onAllNodesWithText("Starbucks Rewards").fetchSemanticsNodes().isNotEmpty()
            }
            settle()
            capture("09-rewards-list")
            composeTestRule.onAllNodesWithText("Starbucks Rewards")[0].performClick()
            composeTestRule.waitForText("Member Number", 10_000)
            settle(600)
            capture("09-rewards-barcode")
            pressBack()
            composeTestRule.waitForText("Kards", 10_000)

            // Back to Finance, then Search
            clickTab("Finance")
            composeTestRule.waitForText("Credit Cards", 10_000)
            composeTestRule.onNodeWithContentDescription("Search").performClick()
            composeTestRule.waitForText("Search cards, docs, accounts...", 10_000)
            val field = composeTestRule.onNode(hasSetTextAction())
            field.performTextReplacement("travel")
            composeTestRule.waitForText("Chase Sapphire Reserve", 10_000)
            pressBack() // dismiss the IME so the results fill the screenshot
            settle()
            capture("07-smart-search")
            composeTestRule.onNodeWithContentDescription("Back").performClick()
            composeTestRule.waitForText("Kards", 10_000)

            // Card detail from pinned strip
            composeTestRule.onAllNodesWithText("Chase")[0].performClick()
            composeTestRule.waitForText("Card Number", 10_000)
            settle()
            capture("02-card-detail-masked")
            composeTestRule.onNodeWithContentDescription("Back").performClick()
            composeTestRule.waitForText("Kards", 10_000)

            // Settings (Pro active) -> Expirations dashboard -> reminder schedule
            composeTestRule.onNodeWithContentDescription("Settings").performClick()
            composeTestRule.waitForText("Settings", 10_000)
            composeTestRule.waitForText("View dashboard", 10_000)
            settle(500)
            capture("08-settings-pro")
            composeTestRule.onNodeWithText("View dashboard").performClick()
            composeTestRule.waitForText("Expirations & Renewals", 10_000)
            composeTestRule.waitForText("Soon", 10_000)
            settle(500)
            capture("06-expirations-renewals")
            composeTestRule.onNodeWithContentDescription("Back").performClick()
            composeTestRule.waitForText("Settings", 10_000)
            composeTestRule.onNodeWithText("Notifications").performScrollTo()
            settle(400)
            capture("08-settings-reminders")
            composeTestRule.onNodeWithContentDescription("Back").performClick()
            composeTestRule.waitForText("Kards", 10_000)

            // Add / scan sheet
            composeTestRule.onNodeWithContentDescription("Add Item").performClick()
            composeTestRule.waitForText("Scan Document", 10_000)
            settle(700)
            capture("04-scan-and-add")
        }
    }

    private fun clickTab(label: String) {
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithText(label)[0].performClick()
    }

    private fun pressBack() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        Thread.sleep(500)
    }

    private fun settle(extraMs: Long = 450) {
        runCatching { composeTestRule.waitForIdle() }
        Thread.sleep(extraMs)
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var bitmap: Bitmap? = null
        for (attempt in 1..3) {
            bitmap = instrumentation.uiAutomation.takeScreenshot()
            if (bitmap != null) break
            Thread.sleep(300)
        }
        val shot = bitmap ?: error("Screenshot failed for $name")
        val dir = File(app.getExternalFilesDir(null), "playstore_screens").apply { mkdirs() }
        val out = File(dir, "$name.png")
        FileOutputStream(out).use { stream -> shot.compress(Bitmap.CompressFormat.PNG, 100, stream) }
        android.util.Log.i("PlayStoreScreens", "Saved ${out.absolutePath} (${shot.width}x${shot.height})")
    }

    private fun grantPro(app: CardKeeperApplication) {
        val repo = app.container.billingRepository
        val gatewayField = repo.javaClass.getDeclaredField("gateway").apply { isAccessible = true }
        val gateway = gatewayField.get(repo) as BillingGateway
        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(
                listOf(
                    BillingPurchase(
                        products = listOf(KARDS_PRO_SKU),
                        purchaseToken = "synthetic-screenshot-token",
                        purchaseState = GatewayPurchaseState.PURCHASED,
                        isAcknowledged = true
                    )
                )
            )
        )
        val deadline = System.currentTimeMillis() + 4_000
        while (!repo.isPro.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
        }
    }

    private fun seedDemoVault() {
        runBlocking {
            clearVaultStateForTests(app)
            val prefs = app.container.userPreferencesRepository
            prefs.saveThemeMode("DARK")
            prefs.saveNotificationsEnabled(true)
            prefs.saveReminder1Days(40)
            prefs.saveReminder2Days(11)
            prefs.saveReminder3Days(1)
            prefs.applyInitialRegionSelection("us")
            prefs.setRegionPackEnabled("us", true)
            prefs.setRegionPackEnabled("in", true)
        }

        val today = LocalDate.now()
        val iso = DateTimeFormatter.ISO_LOCAL_DATE
        fun expiry(days: Int): Long =
            today.plusDays(days.toLong()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        fun isoDate(days: Int): String = today.plusDays(days.toLong()).format(iso)
        fun monthYear(days: Int): String {
            val d = today.plusDays(days.toLong())
            return "%02d/%02d".format(d.monthValue, d.year % 100)
        }

        val now = 1_780_000_000_000L
        val repository = app.container.documentRecordRepository
        val expiryStore = ExpiryIndexStore(app)

        fun add(record: DocumentRecord) {
            repository.upsert(record)
            buildZeroPiiExpiryEntry(record)?.let { expiryStore.upsert(it) }
        }

        // ---- Finance: credit cards ----
        add(
            DocumentRecord(
                id = "doc:chase",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Chase Sapphire Reserve",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "card_number" to "4111111111114821",
                        "cardholder_name" to "Maya Patel",
                        "expiry_date" to monthYear(34),
                        "cvv" to "123",
                        "issuer" to "Chase",
                        "card_scheme" to "Visa Infinite",
                        "customer_service_number" to "1-800-555-0194",
                        "account_name" to "Sapphire Reserve",
                        "bank_web_url" to "chase.com"
                    )
                ),
                expiryEpochMs = expiry(34),
                folderName = "Travel",
                tagsJson = """["trip","travel"]""",
                isPinned = true,
                createdAt = now,
                updatedAt = now
            )
        )
        add(
            DocumentRecord(
                id = "doc:amex",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "American Express Gold Card",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "card_number" to "3782822463101004",
                        "cardholder_name" to "Maya Patel",
                        "expiry_date" to "11/28",
                        "cvv" to "4567",
                        "issuer" to "American Express",
                        "card_scheme" to "Platinum",
                        "customer_service_number" to "1-800-528-4800",
                        "account_name" to "Gold Card"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 1,
                updatedAt = now + 1
            )
        )
        add(
            DocumentRecord(
                id = "doc:citi",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Citi Double Cash",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "card_number" to "4147202047737732",
                        "cardholder_name" to "Maya Patel",
                        "expiry_date" to "03/28",
                        "cvv" to "321",
                        "issuer" to "Citi",
                        "card_scheme" to "Mastercard",
                        "customer_service_number" to "1-800-950-5114",
                        "account_name" to "Double Cash"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 2,
                updatedAt = now + 2
            )
        )
        add(
            DocumentRecord(
                id = "doc:discover",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Discover It Cash Back",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "card_number" to "6011111111116210",
                        "cardholder_name" to "Maya Patel",
                        "expiry_date" to "06/28",
                        "cvv" to "889",
                        "issuer" to "Discover",
                        "card_scheme" to "Discover",
                        "customer_service_number" to "1-800-347-2683",
                        "account_name" to "It Cash Back"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 3,
                updatedAt = now + 3
            )
        )

        // ---- Finance: debit card + bank account ----
        add(
            DocumentRecord(
                id = "doc:hdfc",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "HDFC Bank Regalia Debit",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "card_number" to "4386280012349145",
                        "cardholder_name" to "Maya Patel",
                        "expiry_date" to "06/29",
                        "cvv" to "774",
                        "issuer" to "HDFC Bank",
                        "card_scheme" to "Visa",
                        "customer_service_number" to "1-800-202-6161",
                        "account_name" to "Regalia Debit",
                        "legacy_account_type" to "DEBIT_CARD"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 4,
                updatedAt = now + 4
            )
        )
        add(
            DocumentRecord(
                id = "doc:mercury",
                qualifiedTypeId = "global:cheque",
                packId = "global",
                category = "finance",
                displayTitle = "Mercury Personal Checking",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "bank_name" to "Mercury",
                        "routing_number" to "021000021",
                        "account_number" to "1234563390",
                        "account_name" to "Personal Checking",
                        "account_sub_type" to "Checking",
                        "holder_name" to "Maya Patel",
                        "customer_service_number" to "1-800-555-0139",
                        "legacy_account_type" to "BANK_ACCOUNT"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 5,
                updatedAt = now + 5
            )
        )

        // ---- Finance: health insurance ----
        add(
            DocumentRecord(
                id = "doc:bluecross",
                qualifiedTypeId = "us:health_insurance",
                packId = "us",
                category = "finance",
                displayTitle = "BlueCross BlueShield",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "provider_name" to "BlueCross BlueShield",
                        "member_id" to "XYZ123455018",
                        "group_number" to "GRP-8821",
                        "plan_name" to "PPO Gold",
                        "policy_holder_name" to "Maya Patel",
                        "expiry_date" to monthYear(-6),
                        "customer_service_number" to "1-800-555-0118",
                        "insurance_type" to "Medical"
                    )
                ),
                expiryEpochMs = expiry(-6),
                folderName = "Personal",
                createdAt = now + 6,
                updatedAt = now + 6
            )
        )
        add(
            DocumentRecord(
                id = "doc:deltadental",
                qualifiedTypeId = "us:health_insurance",
                packId = "us",
                category = "finance",
                displayTitle = "Delta Dental",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "provider_name" to "Delta Dental",
                        "member_id" to "DEN123452290",
                        "group_number" to "GRP-4410",
                        "plan_name" to "PPO Plus",
                        "policy_holder_name" to "Maya Patel",
                        "expiry_date" to monthYear(70),
                        "customer_service_number" to "1-800-765-6003",
                        "insurance_type" to "Dental"
                    )
                ),
                expiryEpochMs = expiry(70),
                folderName = "Personal",
                createdAt = now + 7,
                updatedAt = now + 7
            )
        )

        // ---- Identity ----
        add(
            DocumentRecord(
                id = "doc:dl-us",
                qualifiedTypeId = "us:drivers_license",
                packId = "us",
                category = "identity",
                displayTitle = "Driver License",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "doc_number" to "D1234566842",
                        "holder_name" to "Maya Patel",
                        "dob" to "12/04/1992",
                        "expiry_date" to isoDate(64),
                        "address" to "1820 Market St, San Francisco, CA 94103",
                        "state" to "California",
                        "license_class" to "C",
                        "sex" to "F"
                    )
                ),
                expiryEpochMs = expiry(64),
                folderName = "Personal",
                createdAt = now + 10,
                updatedAt = now + 10
            )
        )
        add(
            DocumentRecord(
                id = "doc:aadhaar",
                qualifiedTypeId = "in:aadhaar",
                packId = "in",
                category = "identity",
                displayTitle = "Aadhaar Card",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "uid" to "234512348291",
                        "holder_name" to "Maya Patel",
                        "dob" to "12/04/1992",
                        "sex" to "Female",
                        "address" to "Bandra West, Mumbai, Maharashtra 400050",
                        "pincode" to "400050",
                        "mobile" to "+91 98765 43210"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 11,
                updatedAt = now + 11
            )
        )
        add(
            DocumentRecord(
                id = "doc:pan",
                qualifiedTypeId = "in:pan",
                packId = "in",
                category = "identity",
                displayTitle = "PAN Card",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "pan_number" to "ABCDE1234F",
                        "holder_name" to "Maya Patel",
                        "father_name" to "Rajesh Patel",
                        "dob" to "12/04/1992"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 12,
                updatedAt = now + 12
            )
        )
        add(
            DocumentRecord(
                id = "doc:dl-in",
                qualifiedTypeId = "in:driving_license",
                packId = "in",
                category = "identity",
                displayTitle = "Driving Licence",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "dl_number" to "MH02 20190012345",
                        "holder_name" to "Maya Patel",
                        "expiry_date" to isoDate(730),
                        "dob" to "12/04/1992",
                        "issuing_authority" to "RTO Mumbai West",
                        "state" to "Maharashtra",
                        "license_class" to "LMV",
                        "sex" to "F"
                    )
                ),
                folderName = "Personal",
                createdAt = now + 13,
                updatedAt = now + 13
            )
        )

        // ---- Travel ----
        add(
            DocumentRecord(
                id = "doc:passport-us",
                qualifiedTypeId = "global:passport",
                packId = "global",
                category = "travel",
                displayTitle = "Passport - US",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "passport_number" to "X1234567291",
                        "surname" to "Patel",
                        "given_names" to "Maya",
                        "nationality" to "United States",
                        "dob" to "12/04/1992",
                        "date_of_expiry" to isoDate(19),
                        "country_code" to "US",
                        "sex" to "F",
                        "place_of_birth" to "San Francisco",
                        "date_of_issue" to isoDate(-3000),
                        "place_of_issue" to "San Francisco",
                        "authority" to "U.S. Department of State"
                    )
                ),
                expiryEpochMs = expiry(19),
                folderName = "Travel",
                tagsJson = """["trip","travel"]""",
                isPinned = true,
                createdAt = now + 20,
                updatedAt = now + 20
            )
        )
        add(
            DocumentRecord(
                id = "doc:passport-in",
                qualifiedTypeId = "global:passport",
                packId = "global",
                category = "travel",
                displayTitle = "Passport - IN",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "passport_number" to "Z9876543948",
                        "surname" to "Patel",
                        "given_names" to "Maya",
                        "nationality" to "India",
                        "dob" to "12/04/1992",
                        "date_of_expiry" to "2032-11-04",
                        "country_code" to "IN",
                        "sex" to "F",
                        "place_of_birth" to "Mumbai",
                        "date_of_issue" to "2022-11-05",
                        "place_of_issue" to "Mumbai",
                        "authority" to "Regional Passport Office, Mumbai"
                    )
                ),
                expiryEpochMs = 1_981_641_600_000L,
                folderName = "Travel",
                tagsJson = """["trip","travel"]""",
                createdAt = now + 21,
                updatedAt = now + 21
            )
        )
        add(
            DocumentRecord(
                id = "doc:green-card",
                qualifiedTypeId = "us:green_card",
                packId = "us",
                category = "travel",
                displayTitle = "Green Card (PR)",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "uscis_number" to "1234564519",
                        "surname" to "Patel",
                        "given_name" to "Maya",
                        "category" to "IR5",
                        "expiry_date" to "2031-04-20",
                        "country_of_birth" to "India",
                        "dob" to "12/04/1992",
                        "sex" to "F",
                        "resident_since" to "2019-06-01"
                    )
                ),
                expiryEpochMs = 1_935_072_000_000L,
                folderName = "Personal",
                createdAt = now + 22,
                updatedAt = now + 22
            )
        )
        add(
            DocumentRecord(
                id = "doc:global-entry",
                qualifiedTypeId = "us:global_entry",
                packId = "us",
                category = "travel",
                displayTitle = "Global Entry",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "pass_id" to "55512345601",
                        "holder_name" to "Maya Patel",
                        "expiry_date" to "2030-03-18"
                    )
                ),
                expiryEpochMs = 1_898_630_400_000L,
                folderName = "Travel",
                createdAt = now + 23,
                updatedAt = now + 23
            )
        )

        // ---- Rewards ----
        add(
            DocumentRecord(
                id = "doc:starbucks",
                qualifiedTypeId = "global:rewards_card",
                packId = "global",
                category = "rewards",
                displayTitle = "Starbucks Rewards",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "name" to "Starbucks Rewards",
                        "barcode_value" to "6094881239104421",
                        "linked_phone_number" to "(415) 555-0192",
                        "notes" to "Gold member • Earn 2 stars per dollar"
                    )
                ),
                barcodePayload = "6094881239104421",
                barcodeFormat = "CODE_128",
                isPinned = true,
                createdAt = now + 30,
                updatedAt = now + 30
            )
        )
        add(
            DocumentRecord(
                id = "doc:united",
                qualifiedTypeId = "us:wholesale_club",
                packId = "us",
                category = "rewards",
                displayTitle = "Member Club",
                fieldsJson = DocumentRecord.encodeFields(
                    mapOf(
                        "name" to "United MileagePlus",
                        "barcode_value" to "009876543210"
                    )
                ),
                barcodePayload = "009876543210",
                barcodeFormat = "CODE_128",
                createdAt = now + 31,
                updatedAt = now + 31
            )
        )
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }
    }
}
