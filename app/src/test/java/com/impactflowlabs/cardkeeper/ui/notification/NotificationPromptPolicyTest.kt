package com.impactflowlabs.cardkeeper.ui.notification

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class NotificationPromptPolicyTest {

    @Test
    fun `fresh install on Android 13 shows the prompt once`() {
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = false,
            promptAlreadyShown = false,
            notificationsEnabled = true
        )

        assertThat(decision.showPrompt).isTrue()
        assertThat(decision.update).isNull()
    }

    @Test
    fun `Android versions before 13 never show the prompt`() {
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = false,
            permissionGranted = false,
            promptAlreadyShown = false,
            notificationsEnabled = true
        )

        assertThat(decision.showPrompt).isFalse()
        assertThat(decision.update).isNull()
    }

    @Test
    fun `prompt does not show again after it was marked shown`() {
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = false,
            promptAlreadyShown = true,
            notificationsEnabled = true
        )

        assertThat(decision.showPrompt).isFalse()
        assertThat(decision.update).isNull()
    }

    @Test
    fun `prompt does not show when notifications are turned off`() {
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = false,
            promptAlreadyShown = false,
            notificationsEnabled = false
        )

        assertThat(decision.showPrompt).isFalse()
        assertThat(decision.update).isNull()
    }

    @Test
    fun `already granted permission skips prompt and marks it shown`() {
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = true,
            promptAlreadyShown = false,
            notificationsEnabled = true
        )

        assertThat(decision.showPrompt).isFalse()
        assertThat(decision.update).isEqualTo(NotificationPromptUpdate(markPromptShown = true))
    }

    @Test
    fun `already granted and already shown makes no changes`() {
        val decision = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = true,
            promptAlreadyShown = true,
            notificationsEnabled = false
        )

        assertThat(decision.showPrompt).isFalse()
        assertThat(decision.update).isNull()
    }

    @Test
    fun `skip marks prompt shown and turns notifications off`() {
        val update = NotificationPromptPolicy.onSkip()

        assertThat(update).isEqualTo(
            NotificationPromptUpdate(markPromptShown = true, notificationsEnabled = false)
        )
        val nextStart = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = false,
            promptAlreadyShown = update.markPromptShown,
            notificationsEnabled = update.notificationsEnabled!!
        )
        assertThat(nextStart.showPrompt).isFalse()
    }

    @Test
    fun `allow request marks prompt shown before the system result`() {
        val update = NotificationPromptPolicy.onAllowRequested()

        assertThat(update).isEqualTo(
            NotificationPromptUpdate(markPromptShown = true, notificationsEnabled = null)
        )
    }

    @Test
    fun `allow result keeps notifications on and prevents a later prompt`() {
        val update = NotificationPromptPolicy.onPermissionResult(granted = true)

        assertThat(update).isEqualTo(
            NotificationPromptUpdate(markPromptShown = true, notificationsEnabled = true)
        )
        val nextStart = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = true,
            promptAlreadyShown = update.markPromptShown,
            notificationsEnabled = update.notificationsEnabled!!
        )
        assertThat(nextStart.showPrompt).isFalse()
    }

    @Test
    fun `deny result turns notifications off and prevents a later prompt`() {
        val update = NotificationPromptPolicy.onPermissionResult(granted = false)

        assertThat(update).isEqualTo(
            NotificationPromptUpdate(markPromptShown = true, notificationsEnabled = false)
        )
        val nextStart = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = false,
            promptAlreadyShown = update.markPromptShown,
            notificationsEnabled = update.notificationsEnabled!!
        )
        assertThat(nextStart.showPrompt).isFalse()
    }

    @Test
    fun `grant in system settings marks prompt shown so it never appears later`() {
        val grantedStart = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = true,
            promptAlreadyShown = false,
            notificationsEnabled = true
        )

        assertThat(grantedStart.showPrompt).isFalse()
        assertThat(grantedStart.update).isEqualTo(NotificationPromptUpdate(markPromptShown = true))

        // Even if the permission is later revoked, the prompt stays dismissed.
        val laterStart = NotificationPromptPolicy.onStart(
            sdkAtLeastTiramisu = true,
            permissionGranted = false,
            promptAlreadyShown = grantedStart.update!!.markPromptShown,
            notificationsEnabled = true
        )
        assertThat(laterStart.showPrompt).isFalse()
    }
}
