package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.os.SystemClock

/**
 * Stores the monotonic time when the app last left the foreground.
 * SharedPreferences is used so the auto-lock check survives activity recreation
 * (for example, returning to a finished activity while the process stays alive).
 */
object AutoLockTracker {
    private const val PREFS_NAME = "app_meta"
    private const val KEY_LAST_BACKGROUND_ELAPSED = "last_background_at_elapsed"

    fun recordBackground(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_BACKGROUND_ELAPSED, SystemClock.elapsedRealtime())
            .apply()
    }

    /** Last background timestamp on the monotonic clock, or null when none is recorded. */
    fun lastBackgroundAt(context: Context): Long? {
        val value = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_BACKGROUND_ELAPSED, 0L)
        return value.takeIf { it > 0L }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_BACKGROUND_ELAPSED)
            .apply()
    }
}
