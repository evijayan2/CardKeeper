package com.impactflowlabs.cardkeeper.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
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

        if (evaluation.dueMessages.isNotEmpty()) {
            val posted = sendNotification(evaluation.dueMessages, evaluation.badgeCount)
            if (posted) {
                val dueThresholds = evaluation.dueThresholdByDocumentId
                entries.forEach { entry ->
                    val threshold = dueThresholds[entry.documentId] ?: return@forEach
                    store.upsert(entry.copy(lastNotifiedThresholdDays = threshold))
                }
            }
        } else if (evaluation.badgeCount > 0) {
            val count = evaluation.badgeCount
            val summary = if (count == 1) {
                listOf("1 document expiring soon")
            } else {
                listOf("$count documents expiring soon")
            }
            sendNotification(summary, count)
        }
        return Result.success()
    }

    private fun sendNotification(items: List<String>, badgeCount: Int): Boolean {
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
                "Expiration Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { setShowBadge(true) }
            notificationManager.createNotificationChannel(channel)
        }

        val contentText = if (items.size == 1) items.first() else "${items.size} documents expiring soon"
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Kards Expiration Alert")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(items.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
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
