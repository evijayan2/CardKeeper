package com.impactflowlabs.cardkeeper.util

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SecureClipboardControllerTest {

    private class FakeClipboardBackend(var foreground: Boolean = true) : ClipboardBackend {
        var lastLabel: String? = null
        var lastText: String? = null
        var lastSensitive: Boolean? = null
        var clearCount: Int = 0
        var activeListeners: Int = 0
        val toasts = mutableListOf<String>()
        private var currentListener: (() -> Unit)? = null

        override fun setPrimaryClip(label: String, text: String, sensitive: Boolean) {
            lastLabel = label
            lastText = text
            lastSensitive = sensitive
            // Simulate Android synchronously firing OnPrimaryClipChangedListener for our own write
            currentListener?.invoke()
        }

        override fun clearPrimaryClip() {
            clearCount++
        }

        override fun registerClipChangedListener(listener: () -> Unit) {
            currentListener = listener
            activeListeners++
        }

        override fun unregisterClipChangedListener(listener: () -> Unit) {
            if (currentListener == listener) {
                currentListener = null
                activeListeners--
            }
        }

        override fun isAppInForeground(): Boolean = foreground

        override fun showToast(message: String) {
            toasts.add(message)
        }

        fun simulateExternalCopy() {
            currentListener?.invoke()
        }
    }

    @Test
    fun `clears clipboard at 30 seconds and shows toast only in foreground`() = runTest {
        val backend = FakeClipboardBackend(foreground = true)
        val controller = SecureClipboardController(backend, backgroundScope)

        controller.copy(label = "Card Number", text = "4111", sensitive = true)
        assertThat(backend.lastSensitive).isTrue()
        assertThat(backend.toasts).containsExactly("Card Number copied to clipboard")

        advanceTimeBy(29_999L)
        runCurrent()
        assertThat(backend.clearCount).isEqualTo(0)

        advanceTimeBy(1L)
        runCurrent()
        assertThat(backend.clearCount).isEqualTo(1)
        assertThat(backend.activeListeners).isEqualTo(0)
        assertThat(backend.toasts.last()).isEqualTo(SecureClipboardController.CLIPBOARD_CLEARED_MESSAGE)
    }

    @Test
    fun `suppresses cleared toast when app is in background`() = runTest {
        val backend = FakeClipboardBackend(foreground = false)
        val controller = SecureClipboardController(backend, backgroundScope)

        controller.copy(label = "CVV", text = "123")
        advanceTimeBy(30_000L)
        runCurrent()

        assertThat(backend.clearCount).isEqualTo(1)
        assertThat(backend.toasts).doesNotContain(SecureClipboardController.CLIPBOARD_CLEARED_MESSAGE)
    }

    @Test
    fun `external copy cancels auto-clear timer without reading primaryClip`() = runTest {
        val backend = FakeClipboardBackend(foreground = true)
        val controller = SecureClipboardController(backend, backgroundScope)

        controller.copy(label = "PAN", text = "ABCDE1234F")
        advanceTimeBy(10_000L)
        runCurrent()

        backend.simulateExternalCopy()
        assertThat(backend.activeListeners).isEqualTo(0)

        advanceTimeBy(30_000L)
        runCurrent()
        assertThat(backend.clearCount).isEqualTo(0)
    }

    @Test
    fun `consecutive copy resets the 30 second timer`() = runTest {
        val backend = FakeClipboardBackend(foreground = true)
        val controller = SecureClipboardController(backend, backgroundScope)

        controller.copy(label = "First", text = "111")
        advanceTimeBy(20_000L)
        runCurrent()

        controller.copy(label = "Second", text = "222")
        advanceTimeBy(20_000L)
        runCurrent()
        assertThat(backend.clearCount).isEqualTo(0)

        advanceTimeBy(10_000L)
        runCurrent()
        assertThat(backend.clearCount).isEqualTo(1)
    }
}
