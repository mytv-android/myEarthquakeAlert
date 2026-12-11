package com.github.mytv.myearthquakealert.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.github.mytv.myearthquakealert.data.api.WolfxApi
import com.github.mytv.myearthquakealert.data.model.LocationMode
import com.github.mytv.myearthquakealert.data.model.UserLocation
import com.github.mytv.myearthquakealert.data.repository.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Resolves the user's location (design 设置 › 位置 › 位置来源):
 * - MANUAL: the coordinates picked in settings (TVs have no GPS).
 * - AUTO: the best recent last-known fix of the device; when it is older than the caller
 *   allows, a single fresh GPS/network fix; then the Wolfx GeoIP lookup; finally the last
 *   good result, mirrored in device-protected storage so it is available before the first
 *   unlock.
 */
class LocationProvider(
    private val context: Context,
    private val api: WolfxApi,
    private val settings: Flow<UserSettings>? = null,
) {
    /** Current location honouring the location mode; never throws. */
    suspend fun getLocation(): UserLocation {
        val current = try {
            settings?.first()
        } catch (e: Exception) {
            null
        }
        // A last-known fix from an earlier trip would otherwise be reported as "current"
        // forever; ask for one fresh fix once it gets old.
        return resolve(current, maxFixAgeMs = UI_MAX_FIX_AGE_MS)
    }

    /**
     * Resolves the location for [settings] (AUTO when null). With [maxFixAgeMs], a device fix
     * older than that triggers one active fix request, bounded by [GPS_COLD_FIX_TIMEOUT_MS]
     * or [GPS_WARM_FIX_TIMEOUT_MS] plus the network fallback.
     */
    suspend fun resolve(settings: UserSettings?, maxFixAgeMs: Long? = null): UserLocation {
        if (settings != null && settings.locationMode == LocationMode.MANUAL &&
            settings.manualLatitude != null && settings.manualLongitude != null
        ) {
            return UserLocation(
                latitude = settings.manualLatitude,
                longitude = settings.manualLongitude,
                source = UserLocation.SOURCE_MANUAL,
                name = settings.manualLocationName,
            ).also(::remember)
        }
        val now = System.currentTimeMillis()
        val lastKnown = lastKnownDeviceFix()
        val lastKnownAge = lastKnown?.ageMs(now)
        val lastKnownUsable = lastKnown != null &&
            (maxFixAgeMs == null || (lastKnownAge ?: Long.MAX_VALUE) <= maxFixAgeMs)
        // A network/passive fix is not good enough to skip GPS: on ROMs without Google's
        // network-location service it is a cell-tower fix kilometres off, and the system
        // keeps refreshing it, so waiting for "no recent fix at all" would never try GPS.
        val gpsWanted = canUseGps() &&
            (lastKnown == null || lastKnown.source != UserLocation.SOURCE_GPS || !lastKnownUsable)
        // A usable last-known fix (GPS or network) is better than a new cell-tower request.
        val networkWanted = !lastKnownUsable
        if (gpsWanted || networkWanted) {
            val fresh = freshDeviceFix(
                // With nothing cached the GPS has to start cold; give it time to fix. When a
                // usable network fix is already at hand a short GPS attempt is enough.
                gpsTimeoutMs = if (lastKnown == null) GPS_COLD_FIX_TIMEOUT_MS else GPS_WARM_FIX_TIMEOUT_MS,
                includeNetwork = networkWanted,
            )
            if (fresh != null && !keepLastKnownGps(lastKnown, lastKnownAge, fresh)) {
                return fresh.also(::remember)
            }
        }
        lastKnown?.let { return it.also(::remember) }
        ipLocation()?.let { return it.also(::remember) }
        return cached() ?: UserLocation(0.0, 0.0, UserLocation.SOURCE_NONE)
    }

    /** The last location resolved by any caller, from device-protected storage. */
    fun cached(): UserLocation? {
        val p = prefs()
        if (!p.contains(KEY_LAT)) return null
        return UserLocation(
            latitude = Double.fromBits(p.getLong(KEY_LAT, 0L)),
            longitude = Double.fromBits(p.getLong(KEY_LON, 0L)),
            source = p.getString(KEY_SOURCE, UserLocation.SOURCE_NONE) ?: UserLocation.SOURCE_NONE,
            accuracyM = if (p.contains(KEY_ACCURACY)) p.getFloat(KEY_ACCURACY, 0f) else null,
            fixTime = if (p.contains(KEY_TIME)) p.getLong(KEY_TIME, 0L) else null,
            name = p.getString(KEY_NAME, "") ?: "",
        )
    }

    private fun hasPermission(): Boolean = context.hasLocationPermission()

    private fun locationManager(): LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    /** GPS is only usable with precise location; "approximate" grants ACCURATE_LOCATION only. */
    private fun canUseGps(): Boolean {
        if (!context.hasFineLocationPermission()) return false
        val manager = locationManager() ?: return false
        return try {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (e: Exception) {
            false
        }
    }

    /** A working GPS fix beats a fresh cell-tower fix; keep it while it is still plausible. */
    private fun keepLastKnownGps(
        lastKnown: UserLocation?,
        lastKnownAge: Long?,
        fresh: UserLocation,
    ): Boolean =
        lastKnown != null &&
            lastKnown.source == UserLocation.SOURCE_GPS &&
            fresh.source != UserLocation.SOURCE_GPS &&
            (lastKnownAge ?: Long.MAX_VALUE) <= GPS_KEEP_MS

    @SuppressLint("MissingPermission") // checked by hasPermission()
    private fun lastKnownDeviceFix(): UserLocation? {
        if (!hasPermission()) return null
        val manager = locationManager() ?: return null
        val providers = buildList {
            if (context.hasFineLocationPermission()) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val fixes = providers.mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (e: SecurityException) {
                null
            } catch (e: IllegalArgumentException) {
                null // provider absent on this device (e.g. no GPS on TVs)
            }
        }
        if (fixes.isEmpty()) return null
        val now = System.currentTimeMillis()
        val recent = fixes.filter { (now - it.time) in 0..LAST_KNOWN_FRESH_MS }
        // Among recent fixes prefer the most accurate: a fresh cell-tower fix is often
        // kilometres off while a minutes-old GPS fix is not. With nothing recent the newest
        // one is still better than nothing.
        val best = if (recent.isNotEmpty()) {
            recent.minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
        } else {
            fixes.maxByOrNull { it.time }
        } ?: return null
        return best.toUserLocation()
    }

    @SuppressLint("MissingPermission") // checked by hasPermission()
    private suspend fun freshDeviceFix(gpsTimeoutMs: Long, includeNetwork: Boolean): UserLocation? {
        if (!hasPermission()) return null
        val manager = locationManager() ?: return null
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null
        if (!context.hasFineLocationPermission()) {
            Log.w(TAG, "Only approximate location is granted; GPS is unavailable")
        }
        // GPS, then network. Asking the network provider first (as this used to do) hands
        // the monitor a cell-tower fix kilometres off on ROMs without Google's network
        // location service — the common case on mainland-China phones — even when GPS is
        // available. Each provider gets its own timeout so an indoor GPS attempt still
        // leaves room for the network fallback within the overall budget.
        val providers = buildList {
            if (context.hasFineLocationPermission() && providerEnabled(manager, LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER to gpsTimeoutMs)
            }
            if (includeNetwork && providerEnabled(manager, LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER to NETWORK_FIX_TIMEOUT_MS)
            }
        }
        for ((provider, timeout) in providers) {
            val fix = requestFix(manager, provider, timeout)
            if (fix != null) return fix.toUserLocation()
        }
        return null
    }

    private fun providerEnabled(manager: LocationManager, provider: String): Boolean =
        try {
            manager.isProviderEnabled(provider)
        } catch (e: Exception) {
            false
        }

    /**
     * One high-accuracy fix. `getCurrentLocation(provider)` lets the platform pick the
     * request quality and some ROMs log/treat it as BALANCED, which does not wake the GPS
     * engine; an explicit QUALITY_HIGH_ACCURACY request does. The first fix wins, then the
     * listener is removed (also on timeout).
     */
    @SuppressLint("MissingPermission") // checked by hasPermission()
    private suspend fun requestFix(
        manager: LocationManager,
        provider: String,
        timeoutMs: Long,
    ): Location? {
        var listener: LocationListenerCompat? = null
        try {
            return withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    val request = LocationRequestCompat.Builder(0L)
                        .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(0L)
                        .setMaxUpdates(1)
                        .setDurationMillis(timeoutMs)
                        .build()
                    val l = object : LocationListenerCompat {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                        }
                    }
                    listener = l
                    try {
                        LocationManagerCompat.requestLocationUpdates(
                            manager, provider, request, ContextCompat.getMainExecutor(context), l,
                        )
                    } catch (e: Exception) {
                        // SecurityException when background location is not allowed.
                        Log.w(TAG, "Active location fix unavailable: ${e.message}")
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } finally {
            listener?.let {
                try {
                    manager.removeUpdates(it)
                } catch (e: Exception) {
                    // Permission lost while the request was pending.
                }
            }
        }
    }

    private fun Location.toUserLocation() = UserLocation(
        latitude = latitude,
        longitude = longitude,
        source = if (provider == LocationManager.GPS_PROVIDER) UserLocation.SOURCE_GPS else UserLocation.SOURCE_NETWORK,
        accuracyM = if (hasAccuracy()) accuracy else null,
        fixTime = time,
    )

    private suspend fun ipLocation(): UserLocation? {
        val response = try {
            api.getGeoIp()
        } catch (e: Exception) {
            Log.w(TAG, "IP location failed: ${e.message}")
            return null
        }
        val lat = response.latitude ?: return null
        val lon = response.longitude ?: return null
        if (lat == 0.0 && lon == 0.0) return null
        return UserLocation(lat, lon, UserLocation.SOURCE_IP, fixTime = System.currentTimeMillis())
    }

    private fun remember(location: UserLocation) {
        if (!location.isKnown) return
        Log.i(
            TAG,
            "location: ${location.source} ${location.latitude},${location.longitude}" +
                " accuracy=${location.accuracyM ?: "-"} ageMs=${location.ageMs()}",
        )
        val editor = prefs().edit()
            .putLong(KEY_LAT, location.latitude.toRawBits())
            .putLong(KEY_LON, location.longitude.toRawBits())
            .putString(KEY_SOURCE, location.source)
            .putString(KEY_NAME, location.name)
        if (location.accuracyM != null) editor.putFloat(KEY_ACCURACY, location.accuracyM) else editor.remove(KEY_ACCURACY)
        if (location.fixTime != null) editor.putLong(KEY_TIME, location.fixTime) else editor.remove(KEY_TIME)
        editor.apply()
    }

    private fun prefs(): SharedPreferences =
        context.deviceProtectedContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    companion object {
        private const val TAG = "LocationProvider"
        private const val PREFS = "last_location"
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val KEY_SOURCE = "source"
        private const val KEY_ACCURACY = "accuracy"
        private const val KEY_TIME = "time"
        private const val KEY_NAME = "name"
        private const val GPS_COLD_FIX_TIMEOUT_MS = 25_000L
        private const val GPS_WARM_FIX_TIMEOUT_MS = 10_000L
        private const val NETWORK_FIX_TIMEOUT_MS = 8_000L
        private const val LAST_KNOWN_FRESH_MS = 10 * 60_000L
        private const val GPS_KEEP_MS = 30 * 60_000L
        private const val UI_MAX_FIX_AGE_MS = 10 * 60_000L
    }
}

fun Context.hasFineLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

fun Context.hasLocationPermission(): Boolean =
    hasFineLocationPermission() ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

fun Context.canDrawOverlays(): Boolean {
    return Settings.canDrawOverlays(this)
}

fun Context.openOverlaySettings() {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:$packageName")
    )
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}
