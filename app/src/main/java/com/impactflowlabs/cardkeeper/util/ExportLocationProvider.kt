package com.impactflowlabs.cardkeeper.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * On-device, opt-in location provider for PDF export metadata (`KARDS-216`).
 * Never logs, caches, persists, or transmits coordinates over the network.
 */
object ExportLocationProvider {

    /** Required runtime permissions for optional location metadata. */
    val LOCATION_PERMISSIONS: Array<String> = arrayOf(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION
    )

    /** Returns `true` when either coarse or fine location permission is granted. */
    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    /**
     * Reads the most recent cached on-device fix from [LocationManager] when permission is granted.
     * Returns `null` cleanly if permission is denied, providers are disabled, or no fix exists.
     */
    @SuppressLint("MissingPermission")
    fun resolveLastKnownLocationLabel(context: Context): String? {
        if (!hasLocationPermission(context)) return null
        return try {
            val locationManager =
                context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var bestLocation: Location? = null
            for (provider in providers) {
                val candidate = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                    ?: continue
                if (bestLocation == null || candidate.time > bestLocation.time) {
                    bestLocation = candidate
                }
            }
            bestLocation?.let { formatLocationLabel(it.latitude, it.longitude) }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Formats coordinates to 4 decimal places (using `Locale.US` decimal point) and optionally
     * prefixes a non-blank [localityLabel]. Returns `null` for non-finite or out-of-range values.
     */
    fun formatLocationLabel(
        latitude: Double,
        longitude: Double,
        localityLabel: String? = null
    ): String? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val coords = String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
        val cleanLocality = localityLabel?.trim()?.takeIf { it.isNotEmpty() }
        return if (cleanLocality != null) "$cleanLocality ($coords)" else coords
    }
}
