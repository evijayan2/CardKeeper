package com.impactflowlabs.cardkeeper.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class ExportLocationProviderTest {

    @AfterEach
    fun tearDown() {
        unmockkStatic(ContextCompat::class)
    }

    @Test
    fun `formatLocationLabel formats valid coordinates with four decimal places`() {
        assertThat(ExportLocationProvider.formatLocationLabel(40.71281, -74.00604))
            .isEqualTo("40.7128, -74.0060")
    }

    @Test
    fun `formatLocationLabel prefixes non-blank locality and ignores blank locality`() {
        assertThat(ExportLocationProvider.formatLocationLabel(40.7128, -74.0060, "  New York, US  "))
            .isEqualTo("New York, US (40.7128, -74.0060)")
        assertThat(ExportLocationProvider.formatLocationLabel(40.7128, -74.0060, "   "))
            .isEqualTo("40.7128, -74.0060")
    }

    @Test
    fun `formatLocationLabel rejects non-finite and out-of-range coordinates`() {
        assertThat(ExportLocationProvider.formatLocationLabel(Double.NaN, 0.0)).isNull()
        assertThat(ExportLocationProvider.formatLocationLabel(0.0, Double.POSITIVE_INFINITY)).isNull()
        assertThat(ExportLocationProvider.formatLocationLabel(91.0, 0.0)).isNull()
        assertThat(ExportLocationProvider.formatLocationLabel(-91.0, 0.0)).isNull()
        assertThat(ExportLocationProvider.formatLocationLabel(0.0, 181.0)).isNull()
        assertThat(ExportLocationProvider.formatLocationLabel(0.0, -181.0)).isNull()
    }

    @Test
    fun `resolveLastKnownLocationLabel returns null when permission is denied`() {
        mockkStatic(ContextCompat::class)
        val context = mockk<Context>()
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        } returns PackageManager.PERMISSION_DENIED
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        } returns PackageManager.PERMISSION_DENIED

        assertThat(ExportLocationProvider.hasLocationPermission(context)).isFalse()
        assertThat(ExportLocationProvider.resolveLastKnownLocationLabel(context)).isNull()
    }

    @Test
    fun `resolveLastKnownLocationLabel returns newest fix when permission is granted`() {
        mockkStatic(ContextCompat::class)
        val context = mockk<Context>()
        val locationManager = mockk<LocationManager>()
        val olderFix = mockk<Location> {
            every { time } returns 1_000L
            every { latitude } returns 10.0
            every { longitude } returns 20.0
        }
        val newerFix = mockk<Location> {
            every { time } returns 5_000L
            every { latitude } returns 40.7128
            every { longitude } returns -74.0060
        }
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        } returns PackageManager.PERMISSION_GRANTED
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        } returns PackageManager.PERMISSION_DENIED
        every { context.getSystemService(Context.LOCATION_SERVICE) } returns locationManager
        every { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) } returns olderFix
        every { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } returns newerFix
        every { locationManager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) } returns null

        assertThat(ExportLocationProvider.hasLocationPermission(context)).isTrue()
        assertThat(ExportLocationProvider.resolveLastKnownLocationLabel(context))
            .isEqualTo("40.7128, -74.0060")
    }

    @Test
    fun `resolveLastKnownLocationLabel returns null when no providers have a fix`() {
        mockkStatic(ContextCompat::class)
        val context = mockk<Context>()
        val locationManager = mockk<LocationManager>()
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        } returns PackageManager.PERMISSION_GRANTED
        every {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        } returns PackageManager.PERMISSION_DENIED
        every { context.getSystemService(Context.LOCATION_SERVICE) } returns locationManager
        every { locationManager.getLastKnownLocation(any()) } returns null

        assertThat(ExportLocationProvider.resolveLastKnownLocationLabel(context)).isNull()
    }
}
