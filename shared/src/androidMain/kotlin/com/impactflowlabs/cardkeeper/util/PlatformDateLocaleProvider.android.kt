package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.text.format.DateFormat
import java.util.Locale

/**
 * Android actual resolving locale dynamically via [Locale.getDefault] on every call
 * so runtime device locale changes take effect immediately without restarts.
 */
actual object PlatformDateLocaleProvider {
    actual fun currentLocaleTag(): String = Locale.getDefault().toLanguageTag()

    actual fun currentDateOrder(): DateOrder = dateOrderForLocale(currentLocaleTag())

    actual fun currentDatePattern(): String = displayPatternForLocale(currentLocaleTag())

    /** Optional Context-aware resolver honoring user's Android System Settings date format order. */
    fun dateOrderFromContext(context: Context): DateOrder {
        val order = DateFormat.getDateFormatOrder(context)
        return when {
            order.isEmpty() -> currentDateOrder()
            order[0] == 'y' -> DateOrder.YMD
            order[0] == 'M' -> DateOrder.MDY
            else -> DateOrder.DMY
        }
    }
}
