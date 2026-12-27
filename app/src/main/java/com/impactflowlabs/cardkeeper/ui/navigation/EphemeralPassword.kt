package com.impactflowlabs.cardkeeper.ui.navigation

/**
 * Short-lived holder for a backup password entered on a settings route. Keeps the characters
 * in a zeroable buffer and clears them when consumed or when the route leaves composition
 * (for example while an external document picker is open).
 */
internal class EphemeralPassword {
    private var chars: CharArray? = null

    fun store(value: String) {
        clear()
        chars = value.toCharArray()
    }

    /** Returns the stored password once and zeroes the buffer; returns null when empty. */
    fun take(): String? {
        val current = chars ?: return null
        chars = null
        return try {
            String(current)
        } finally {
            current.fill('\u0000')
        }
    }

    fun clear() {
        chars?.fill('\u0000')
        chars = null
    }
}
