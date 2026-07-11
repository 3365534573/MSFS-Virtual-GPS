package com.msfsgnss.virtualgps

import android.app.AppOpsManager
import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Process

/**
 * Injects received GNSS samples as Android mock locations.
 *
 * Requires the app to be selected as the "mock location app" in Developer Options,
 * which grants ACCESS_MOCK_LOCATION via AppOps. addTestProvider/setTestProviderLocation
 * throw SecurityException otherwise.
 */
class MockLocationProvider(private val context: Context) {

    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    private var providerReady = false

    /** Check via AppOpsManager — the authoritative way to verify mock-location allowance. */
    private fun isMockLocationApp(): Boolean {
        // OPSTR_MOCK_LOCATION requires API 29+; older versions rely on addTestProvider try/catch
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_MOCK_LOCATION,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    /** @return true if mock-location permission is granted and the test provider is registered. */
    fun isMockLocationAllowed(): Boolean {
        if (providerReady) return true
        if (!isMockLocationApp()) return false
        return try {
            registerTestProvider()
            lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            providerReady = true
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            // provider already exists; treat as ready
            try {
                lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
                providerReady = true
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun registerTestProvider() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // API 31+: use ProviderProperties builder
            val props = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .build()
            lm.addTestProvider(LocationManager.GPS_PROVIDER, props)
        } else {
            // API 26-30: deprecated 10-arg form
            @Suppress("DEPRECATION")
            lm.addTestProvider(
                LocationManager.GPS_PROVIDER,
                false, false, false, false,   // requires network/sat/cell/monetaryCost
                true, true, true,             // supports altitude/speed/bearing
                Criteria.POWER_LOW,
                0                             // updateInterval (ms); driven by incoming samples
            )
        }
    }

    fun setLocation(data: GnssData) {
        if (!providerReady && !isMockLocationAllowed()) return
        if (data.latitude.isNaN() || data.longitude.isNaN()) return
        val loc = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = data.latitude
            longitude = data.longitude
            if (!data.altitudeM.isNaN()) altitude = data.altitudeM
            // knots -> m/s
            if (!data.groundSpeedKt.isNaN()) speed = (data.groundSpeedKt * 0.5144444).toFloat()
            if (!data.trueTrackDeg.isNaN()) bearing = data.trueTrackDeg.toFloat()
            accuracy = 1.0f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = System.nanoTime()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                verticalAccuracyMeters = 2.0f
                speedAccuracyMetersPerSecond = 1.0f
                bearingAccuracyDegrees = 1.0f
            }
        }
        try {
            lm.setTestProviderLocation(LocationManager.GPS_PROVIDER, loc)
        } catch (_: SecurityException) {
            // permission revoked mid-run; next isMockLocationAllowed() will report false
        }
    }

    fun shutdown() {
        try {
            if (providerReady) {
                lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false)
                lm.clearTestProviderLocation(LocationManager.GPS_PROVIDER)
            }
        } catch (_: Exception) {
        }
        providerReady = false
    }
}
