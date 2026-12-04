package br.edu.utfpr.roadifylogger.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import android.util.Log
import br.edu.utfpr.roadifylogger.data.model.GpsSample
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class LocationRepository(private val context: Context) {
    private val TAG = "LocationRepository"
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    fun hasLocationPermission(): Boolean {
        return listOf(android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION).any { permission ->
            androidx.core.content.ContextCompat.checkSelfPermission(context, permission) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun observe(updateIntervalMs: Long = 1000L): Flow<GpsSample> = callbackFlow {
        val intervalMs = updateIntervalMs.coerceAtLeast(100L)

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            intervalMs
        ).apply {
            setMinUpdateIntervalMillis(intervalMs)
            setWaitForAccurateLocation(false)
            setMinUpdateDistanceMeters(0f)
        }.build()


        val speedFilter = GpsSpeedFilter()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { location ->
                    val sample = GpsSample(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
                        speedMps = speedFilter.update(
                            if (location.hasSpeed()) location.speed else null,
                            if (location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else null,
                        ),
                        timestampMs = location.time
                    )
                    trySend(sample)
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { error ->
                    Log.e(TAG, "Location subscription failed", error)
                    close(error)
                }
        } catch (e: SecurityException) {
            close(e)
            Log.e(TAG, "Permissão de localização negada", e)
        }

        awaitClose {
            fusedLocationClient.removeLocationUpdates(callback)
        }
    }
}
