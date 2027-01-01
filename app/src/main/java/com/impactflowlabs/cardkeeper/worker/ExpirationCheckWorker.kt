package com.impactflowlabs.cardkeeper.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.pack.resolveUserPreferencesRepository
import com.impactflowlabs.cardkeeper.util.expiringSoonWindowDays
import java.time.LocalDate
import java.time.ZoneOffset

private const val TAG = "ExpirationCheckWorker"
private const val CHANNEL_ID = "expiration_reminders_v2"

/**
 * Daily background expiry reminder worker.
 * Reads strictly from the zero-PII [ExpiryIndexStore] so it succeeds reliably after
 * overnight process death when `KeyManager.cachedPassphrase` is null.
 */
class ExpirationCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "Starting zero-PII ExpirationCheckWorker")

        // UserPreferencesRepository uses DataStore only (never touches SQLCipher / KeyManager).
        val prefs = resolveUserPreferencesRepository(applicationContext)?.exportPreferences()
        if (prefs?.notificationsEnabled == false) {
            return Result.success()
        }

        val store = ExpiryIndexStore(applicationContext)
        val entries = store.getAll()
        if (entries.isEmpty()) {
            return Result.success()
        }

        val globalReminderDays = prefs?.let {
            listOfNotNull(it.reminder1Days, it.reminder2Days, it.reminder3Days)
                .filter { days -> days >= 0 }
                .distinct()
        }?.takeIf { it.isNotEmpty() }

        val today = LocalDate.now(ZoneOffset.UTC)
        val windowDays = expiringSoonWindowDays(globalReminderDays.orEmpty())
        val evaluation = ExpiryReminderEvaluator.evaluate(
            entries = entries,
            today = today,
            badgeThresholdDays = windowDays.toLong(),
            globalReminderDays = globalReminderDays
        )

        val localizedDueMessages = evaluation.dueReminders.map { reminder ->
            localizedReminderMessage(reminder.label, reminder.daysRemaining)
        }.ifEmpty { evaluation.dueMessages }

        if (localizedDueMessages.isNotEmpty()) {
            val posted = sendNotification(
                items = localizedDueMessages,
                badgeCount = evaluation.badgeCount,
                recordId = evaluation.primaryDueDocumentId
            )
            if (posted) {
                val dueThresholds = evaluation.dueThresholdByDocumentId
                entries.forEach { entry ->
                    val threshold = dueThresholds[entry.documentId] ?: return@forEach
                    store.upsert(entry.copy(lastNotifiedThresholdDays = threshold))
                }
            }
        } else if (evaluation.badgeCount > 0) {
            val count = evaluation.badgeCount
            val summary = listOf(expiringSoonText(count))
            sendNotification(items = summary, badgeCount = count, recordId = null)
        }
        return Result.success()
    }

    private fun localizedReminderMessage(label: String, daysRemaining: Long): String =
        when (daysRemaining) {
            0L -> applicationContext.getString(R.string.core_expires_today, label)
            1L -> applicationContext.getString(R.string.core_expires_in_one_day, label)
            else -> applicationContext.getString(R.string.core_expires_in_days, label, daysRemaining.toInt())
        }

    private fun expiringSoonText(count: Int): String =
        if (count == 1) {
            applicationContext.getString(R.string.core_expiring_soon_one)
        } else {
            applicationContext.getString(R.string.core_expiring_soon_many, count)
        }

    private fun sendNotification(
        items: List<String>,
        badgeCount: Int,
        recordId: String?
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Log.w(TAG, "POST_NOTIFICATIONS permission not granted; skipping notification.")
                return false
            }
        }

        val notificationManager =
            applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.core_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = applicationContext.getString(R.string.core_notification_channel_description)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val contentText = if (items.size == 1) items.first() else expiringSoonText(items.size)
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,  // Use unique request code per notification
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("record_id", recordId ?: "")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(applicationContext.getString(R.string.core_notification_title))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(items.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setNumber(badgeCount)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
        return true
    }

    companion object {
        private const val NOTIFICATION_ID = 2009
    }
}
