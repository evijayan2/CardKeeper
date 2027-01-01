package com.impactflowlabs.cardkeeper.util

/**
 * Pure decision logic for the Settings "Security & Auto-Lock" timeout.
 * Timeout values: -1 = never, 0 = immediately after the app was backgrounded,
 * positive = number of minutes after backgrounding.
 */
object AutoLockPolicy {
    const val NEVER_MINUTES = -1
    const val IMMEDIATELY_MINUTES = 0

    private const val MILLIS_PER_MINUTE = 60_000L

    /**
     * Returns true when the vault must lock because the app returned to the foreground
     * after the configured timeout.
     *
     * A null or non-positive [lastBackgroundAtMs] means there was no background event in
     * this session (fresh unlock or a pure config change), so it never locks. This also
     * keeps "Immediately" from locking the user right after authenticating.
     * A future timestamp (monotonic clock reset after reboot) is ignored.
     */
    fun shouldLock(timeoutMinutes: Int, lastBackgroundAtMs: Long?, nowMs: Long): Boolean {
        if (timeoutMinutes == NEVER_MINUTES) return false
        if (lastBackgroundAtMs == null || lastBackgroundAtMs <= 0L) return false
        if (nowMs < lastBackgroundAtMs) return false
        if (timeoutMinutes == IMMEDIATELY_MINUTES) return true
        return nowMs - lastBackgroundAtMs >= timeoutMinutes * MILLIS_PER_MINUTE
    }
}
