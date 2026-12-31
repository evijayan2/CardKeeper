package com.impactflowlabs.cardkeeper.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Abstraction over Android's `ClipboardManager` so auto-clear and listener logic
 * remain unit-testable without Robolectric or background `primaryClip` reads.
 */
interface ClipboardBackend {
    fun setPrimaryClip(label: String, text: String, sensitive: Boolean)
    fun clearPrimaryClip()
    fun registerClipChangedListener(listener: () -> Unit)
    fun unregisterClipChangedListener(listener: () -> Unit)
    fun isAppInForeground(): Boolean
    fun showToast(message: String)
}

/**
 * Enforces 30-second auto-clear for copied values using an external-copy listener guard
 * that never reads `primaryClip` (safe under Android 10+ background restrictions).
 */
class SecureClipboardController(
    private val backend: ClipboardBackend,
    private val scope: CoroutineScope,
    private val autoClearDelayMs: Long = DEFAULT_AUTO_CLEAR_DELAY_MS,
    private val clearedMessage: String = CLIPBOARD_CLEARED_MESSAGE,
    private val copiedMessage: (String) -> String = { "$it copied to clipboard" }
) {
    private var clearJob: Job? = null
    private var activeListener: (() -> Unit)? = null
    private var ignoreNextClipChange: Boolean = false

    fun copy(
        label: String,
        text: String,
        sensitive: Boolean = true,
        showCopiedToast: Boolean = true
    ) {
        cancelPendingClear()

        val listener = {
            if (ignoreNextClipChange) {
                ignoreNextClipChange = false
            } else {
                // External copy occurred before timeout: cancel without reading primaryClip.
                cancelPendingClear()
            }
        }
        activeListener = listener
        backend.registerClipChangedListener(listener)

        ignoreNextClipChange = true
        backend.setPrimaryClip(label = label, text = text, sensitive = sensitive)
        ignoreNextClipChange = false

        if (showCopiedToast) {
            backend.showToast(copiedMessage(label))
        }

        clearJob = scope.launch {
            delay(autoClearDelayMs)
            activeListener?.let(backend::unregisterClipChangedListener)
            activeListener = null
            clearJob = null
            backend.clearPrimaryClip()
            if (backend.isAppInForeground()) {
                backend.showToast(clearedMessage)
            }
        }
    }

    fun cancelPendingClear() {
        clearJob?.cancel()
        clearJob = null
        activeListener?.let(backend::unregisterClipChangedListener)
        activeListener = null
        ignoreNextClipChange = false
    }

    companion object {
        const val DEFAULT_AUTO_CLEAR_DELAY_MS: Long = 30_000L
        const val CLIPBOARD_CLEARED_MESSAGE: String = "Clipboard cleared"
    }
}
