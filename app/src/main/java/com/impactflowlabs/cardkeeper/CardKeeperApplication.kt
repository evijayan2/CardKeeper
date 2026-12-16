package com.impactflowlabs.cardkeeper

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.util.DebugLogger
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.di.DefaultAppContainer
import com.impactflowlabs.cardkeeper.util.EncryptedFileFetcher
import com.impactflowlabs.cardkeeper.util.EncryptedImageDecoder
import com.impactflowlabs.cardkeeper.worker.ExpirationCheckWorker
import java.util.concurrent.TimeUnit

class CardKeeperApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
    var isExternalActionActive: Boolean = false

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("sqlcipher")
        container = DefaultAppContainer(this)
        scheduleWork()
    }

    private fun scheduleWork() {
        val workRequest = PeriodicWorkRequestBuilder<ExpirationCheckWorker>(1, TimeUnit.DAYS)
            .build()
        
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "ExpirationCheck",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    override fun newImageLoader(context: android.content.Context): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(EncryptedFileFetcher.Factory(context))
                add(EncryptedImageDecoder.Factory(context))
            }
            .diskCachePolicy(coil3.request.CachePolicy.DISABLED) // Disable disk cache for security
            .logger(DebugLogger())
            .build()
    }
}
