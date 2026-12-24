package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.telephony.TelephonyManager
import com.impactflowlabs.cardkeeper.pack.RegionSuggestionResolver
import java.util.Locale

/**
 * Suggests a default Region Pack on first launch using SIM country ISO (no runtime permission)
 * falling back to device locale country ISO.
 */
object RegionDeviceHelper {
    fun suggestDefaultPackId(context: Context, availablePackIds: Set<String>): String? {
        val simCountry = try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.simCountryIso
        } catch (_: Exception) {
            null
        }
        val localeCountry = Locale.getDefault().country
        return RegionSuggestionResolver.suggestPackId(
            simCountryIso = simCountry,
            localeCountryIso = localeCountry,
            availablePackIds = availablePackIds
        )
    }
}
