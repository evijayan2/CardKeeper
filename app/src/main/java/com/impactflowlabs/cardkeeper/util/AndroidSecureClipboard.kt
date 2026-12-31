package com.impactflowlabs.cardkeeper.util

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import com.impactflowlabs.cardkeeper.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Application-scoped entry point for sensitive clipboard copies across Kards.
 * Marks clips with `EXTRA_IS_SENSITIVE` on API 33+ and clears after 30 seconds.
 */
object SecureClipboardHelper {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var controller: SecureClipboardController? = null

    fun copy(
        context: Context,
        label: String,
        text: String,
        sensitive: Boolean = true,
        showCopiedToast: Boolean = true
    ) {
        val activeController = controller ?: synchronized(this) {
            val appContext = context.applicationContext
            controller ?: SecureClipboardController(
                backend = AndroidClipboardBackend(appContext),
                scope = appScope,
                clearedMessage = appContext.getString(R.string.ui_clipboard_cleared),
                copiedMessage = { label -> appContext.getString(R.string.ui_clipboard_copied, label) }
            ).also { controller = it }
        }
        activeController.copy(
            label = label,
            text = text,
            sensitive = sensitive,
            showCopiedToast = showCopiedToast
        )
    }

    private class AndroidClipboardBackend(
        private val appContext: Context
    ) : ClipboardBackend {
        private val clipboard: ClipboardManager
            get() = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        private val listenerMap = mutableMapOf<() -> Unit, ClipboardManager.OnPrimaryClipChangedListener>()

        override fun setPrimaryClip(label: String, text: String, sensitive: Boolean) {
            val clip = ClipData.newPlainText(label, text)
            if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
            clipboard.setPrimaryClip(clip)
        }

        override fun clearPrimaryClip() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }

        override fun registerClipChangedListener(listener: () -> Unit) {
            val androidListener = ClipboardManager.OnPrimaryClipChangedListener { listener() }
            listenerMap[listener] = androidListener
            clipboard.addPrimaryClipChangedListener(androidListener)
        }

        override fun unregisterClipChangedListener(listener: () -> Unit) {
            val androidListener = listenerMap.remove(listener) ?: return
            clipboard.removePrimaryClipChangedListener(androidListener)
        }

        override fun isAppInForeground(): Boolean {
            val info = ActivityManager.RunningAppProcessInfo()
            ActivityManager.getMyMemoryState(info)
            return info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }

        override fun showToast(message: String) {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        }
    }
}
