package com.impactflowlabs.cardkeeper.ui.notification

/** Persisted preference changes produced by a notification prompt transition. */
data class NotificationPromptUpdate(
    val markPromptShown: Boolean = false,
    val notificationsEnabled: Boolean? = null
)

/** Outcome of checking whether the one-time notification prompt should show on Home. */
data class NotificationPromptDecision(
    val showPrompt: Boolean,
    val update: NotificationPromptUpdate? = null
)

/**
 * Pure state-transition rules for the one-time POST_NOTIFICATIONS prompt.
 * Notifications default to enabled, so Android 13+ needs this prompt to ask once.
 */
object NotificationPromptPolicy {

    fun onStart(
        sdkAtLeastTiramisu: Boolean,
        permissionGranted: Boolean,
        promptAlreadyShown: Boolean,
        notificationsEnabled: Boolean
    ): NotificationPromptDecision {
        if (!sdkAtLeastTiramisu) return NotificationPromptDecision(showPrompt = false)
        if (permissionGranted) {
            // Permission came from system settings (or was already granted): never show the prompt.
            return NotificationPromptDecision(
                showPrompt = false,
                update = if (promptAlreadyShown) null else NotificationPromptUpdate(markPromptShown = true)
            )
        }
        return NotificationPromptDecision(
            showPrompt = !promptAlreadyShown && notificationsEnabled
        )
    }

    /** User tapped "Not now" or dismissed the explanation dialog. */
    fun onSkip(): NotificationPromptUpdate =
        NotificationPromptUpdate(markPromptShown = true, notificationsEnabled = false)

    /** User tapped "Turn on"; record the prompt before the system permission dialog opens. */
    fun onAllowRequested(): NotificationPromptUpdate =
        NotificationPromptUpdate(markPromptShown = true)

    /** Result of the system POST_NOTIFICATIONS request. */
    fun onPermissionResult(granted: Boolean): NotificationPromptUpdate =
        NotificationPromptUpdate(markPromptShown = true, notificationsEnabled = granted)
}
