package com.impactflowlabs.cardkeeper.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.todayIn
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private const val TAG = "ExpirationCheckWorker"

class ExpirationCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "Starting ExpirationCheckWorker")

        // Critical Security Check:
        // The AppContainer lazily initializes the Database, which throws if KeyManager.cachedPassphrase is null.
        // If this worker runs after a process kill (or in background) where the key is lost, we cannot access the DB.
        if (com.impactflowlabs.cardkeeper.util.KeyManager.cachedPassphrase == null) {
            Log.w(TAG, "Secure key missing. Cannot access database. Worker returning failure.")
            return Result.failure()
        }

        val appContainer = (applicationContext as CardKeeperApplication).container
        val userPrefs = appContainer.userPreferencesRepository

        // 1. Check if notifications are enabled
        val notificationsEnabled = userPrefs.notificationsEnabled.first()
        Log.d(TAG, "Notifications enabled: $notificationsEnabled")
        if (!notificationsEnabled) {
            return Result.success()
        }

        // 2. Get Reminder Days
        val reminder1 = userPrefs.reminder1Days.first()
        val reminder2 = userPrefs.reminder2Days.first()
        val reminder3 = userPrefs.reminder3Days.first()
        val reminders = listOf(reminder1, reminder2, reminder3)
        Log.d(TAG, "Reminders configured for days: $reminders")

        // 3. Fetch Items
        val identityDocs = appContainer.identityRepository.allDocuments.first()
        val passports = appContainer.passportRepository.allPassports.first()
        val financialAccounts = appContainer.financialRepository.allAccounts.first()

        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        Log.d(TAG, "Today is: $today")
        val expiringItems = mutableListOf<String>()

        // 4. Check Identity Documents
        for (doc in identityDocs) {
            val readableType = formatDocumentType(doc.type)
            checkExpiry(doc.expiryDate, "$readableType (${doc.country})", reminders, today)?.let {
                Log.d(TAG, "Expiring Identity Doc Found: $it")
                expiringItems.add(it)
            }
        }

        // 5. Check Passports
        for (passport in passports) {
            checkExpiry(passport.dateOfExpiry, "Passport (${passport.countryCode})", reminders, today)?.let {
                Log.d(TAG, "Expiring Passport Found: $it")
                expiringItems.add(it)
            }
        }

        // 6. Check Financial Accounts
        for (account in financialAccounts) {
            val readableType = formatAccountType(account.type)
            val last4 = if (account.number.length >= 4) account.number.takeLast(4) else account.number
            checkFinancialExpiry(account.expiryDate, "${account.institutionName} $readableType (...$last4)", reminders, today)?.let {
                Log.d(TAG, "Expiring Financial Account Found: $it")
                expiringItems.add(it)
            }
        }

        // 7. Calculate Total "Expiring Soon" Count for Badge
        // We define "Expiring Soon" as within 30 days or expired.
        var badgeCount = 0
        val badgeThreshold = 30L
        
        // Helper to check for badge count
        fun incrementIfExpiring(expiryDateStr: String?) {
            if (expiryDateStr.isNullOrBlank()) return
            // Handle both formats
            val date = try {
                 if (expiryDateStr.matches(Regex("\\d{2}/\\d{2}"))) {
                    val inputFormat = DateTimeFormatter.ofPattern("MM/yy")
                    val yearMonth = YearMonth.parse(expiryDateStr, inputFormat)
                    yearMonth.atEndOfMonth().toKotlinLocalDate()
                } else {
                    DateNormalizer.parseStrict(expiryDateStr)
                }
            } catch (e: Exception) {
                null
            }

            if (date != null && date >= today && date <= today.plus(badgeThreshold, kotlinx.datetime.DateTimeUnit.DAY)) {
                badgeCount++
            }
        }

        // Count all items
        identityDocs.forEach { incrementIfExpiring(it.expiryDate) }
        passports.forEach { incrementIfExpiring(it.dateOfExpiry) }
        financialAccounts.forEach { incrementIfExpiring(it.expiryDate) }

        Log.d(TAG, "Total expiring items for badge: $badgeCount")

        // 8. Send Notification
        if (expiringItems.isNotEmpty()) {
            Log.d(TAG, "Sending notification for ${expiringItems.size} items")
            sendNotification(expiringItems, badgeCount)
        } else if (badgeCount > 0) {
            // Force a notification if there are pending expiring items to ensure badge is visible.
            Log.d(TAG, "Sending summary notification for badge ($badgeCount items)")
            val summary = listOf("$badgeCount items are expiring within 30 days")
            sendNotification(summary, badgeCount)
        } else {
            Log.d(TAG, "No expiring items found.")
        }

        return Result.success()
    }

    private fun formatDocumentType(type: com.impactflowlabs.cardkeeper.data.entity.DocumentType): String {
        return type.name.split("_")
            .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
    }

    private fun formatAccountType(type: com.impactflowlabs.cardkeeper.data.entity.AccountType): String {
        return type.name.split("_")
            .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
    }

    private fun checkExpiry(expiryDateStr: String?, itemName: String, reminders: List<Int>, today: LocalDate): String? {
        if (expiryDateStr.isNullOrBlank()) return null
        
        val expiryDate = try {
            DateNormalizer.parseStrict(expiryDateStr)
        } catch (e:Exception) {
            Log.e(TAG, "Failed to parse date: $expiryDateStr error: ${e.message}")
            null
        } ?: return null
        
        if (expiryDate == today) {
             return "$itemName expires TODAY"
        }

        for (days in reminders) {
            val targetDate = today.plus(days, kotlinx.datetime.DateTimeUnit.DAY)
            if (expiryDate == targetDate) {
                 return "$itemName expires in $days days"
            }
        }
        return null
    }

    private fun checkFinancialExpiry(expiryDateStr: String?, itemName: String, reminders: List<Int>, today: LocalDate): String? {
        if (expiryDateStr.isNullOrBlank()) return null

        // Handle MM/YY
        val expiryDate = try {
            val parts = expiryDateStr.split("/")
            if (parts.size == 2) {
                val inputFormat = DateTimeFormatter.ofPattern("MM/yy")
                val yearMonth = YearMonth.parse(expiryDateStr, inputFormat)
                yearMonth.atEndOfMonth().toKotlinLocalDate()
            } else {
                 DateNormalizer.parseStrict(expiryDateStr)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse financial date: $expiryDateStr error: ${e.message}")
            null
        } ?: return null

        if (expiryDate == today) {
             return "$itemName expires TODAY"
        }

        for (days in reminders) {
            val targetDate = today.plus(days, kotlinx.datetime.DateTimeUnit.DAY)
             if (expiryDate == targetDate) {
                 return "$itemName expires in $days days"
            }
        }
        return null
    }

    private fun sendNotification(items: List<String>, badgeCount: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    applicationContext,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "POST_NOTIFICATIONS permission not granted. Skipping notification.")
                return
            }
        }
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // UPDATED Channel ID to force recreation with badge settings
        val channelId = "expiration_reminders_v2" 

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Expiration Reminders", NotificationManager.IMPORTANCE_DEFAULT)
            channel.setShowBadge(true) // Ensure badges are enabled
            notificationManager.createNotificationChannel(channel)
        }

        val message = if (items.size == 1) {
            items.first()
        } else {
            "${items.size} items are expiring soon"
        }

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Kards Expiration Alert")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(items.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setNumber(badgeCount) // Set badge count
            .build()

        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
