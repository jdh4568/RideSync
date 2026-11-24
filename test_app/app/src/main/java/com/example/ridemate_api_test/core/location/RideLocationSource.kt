package com.example.ridemate_api_test.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat

enum class LocationAccess { PRECISE, APPROXIMATE, DENIED, DISABLED, UNAVAILABLE }
data class RideLocationFix(
    val latitude: Double, val longitude: Double, val elapsedMillis: Long,
    val accuracyMeters: Double, val speedMps: Double? = null,
)

interface RideLocationSource {
    fun access(): LocationAccess
    fun start(onFix: (RideLocationFix) -> Unit, onAccess: (LocationAccess) -> Unit): () -> Unit
}

/** Foreground GPS only. No activity, token or network dependency. */
class AndroidRideLocationSource(context: Context) : RideLocationSource {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(LocationManager::class.java)

    override fun access(): LocationAccess {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine) return if (coarse) LocationAccess.APPROXIMATE else LocationAccess.DENIED
        if (manager == null || LocationManager.GPS_PROVIDER !in manager.allProviders) return LocationAccess.UNAVAILABLE
        return if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationAccess.PRECISE else LocationAccess.DISABLED
    }

    override fun start(onFix: (RideLocationFix) -> Unit, onAccess: (LocationAccess) -> Unit): () -> Unit {
        val current = access()
        onAccess(current)
        if (current !in setOf(LocationAccess.PRECISE, LocationAccess.DISABLED)) return {}
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onFix(RideLocationFix(location.latitude, location.longitude, location.elapsedRealtimeNanos / 1_000_000,
                    if (location.hasAccuracy()) location.accuracy.toDouble() else Double.POSITIVE_INFINITY,
                    if (location.hasSpeed() && (!location.hasSpeedAccuracy() || location.speedAccuracyMetersPerSecond <= 2.5f))
                        location.speed.toDouble() else null))
            }
            override fun onProviderEnabled(provider: String) { onAccess(access()) }
            override fun onProviderDisabled(provider: String) { onAccess(access()) }
            @Deprecated("Legacy callback needed on Android 10")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        try {
            // Permission is checked above and SecurityException handles revocation between check and registration.
            @Suppress("MissingPermission")
            manager?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) { onAccess(access()) }
        catch (_: IllegalArgumentException) { onAccess(LocationAccess.UNAVAILABLE) }
        return { try { manager?.removeUpdates(listener) } catch (_: SecurityException) { } }
    }
}
