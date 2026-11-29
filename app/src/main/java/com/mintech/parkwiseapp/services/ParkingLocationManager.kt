package com.mintech.parkwiseapp.services

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PinnedParkingLocation(
    val latitude: Double,
    val longitude: Double,
    val parkingDetails: String,
    val address: String,
    val timestamp: Long
)

object ParkingLocationManager {
    private const val PREFS_NAME = "AppPrefs"
    private const val KEY_EXISTS = "parking_pin_exists"
    private const val KEY_LAT = "parking_pin_lat"
    private const val KEY_LNG = "parking_pin_lng"
    private const val KEY_DETAILS = "parking_pin_details"
    private const val KEY_ADDRESS = "parking_pin_address"
    private const val KEY_TIMESTAMP = "parking_pin_timestamp"

    private val _pinnedLocation = MutableStateFlow<PinnedParkingLocation?>(null)
    val pinnedLocation: StateFlow<PinnedParkingLocation?> = _pinnedLocation.asStateFlow()

    private var isInitialized = false

    fun init(context: Context) {
        if (!isInitialized) {
            _pinnedLocation.value = loadFromPrefs(context)
            isInitialized = true
        }
    }

    fun getPinnedLocation(context: Context): PinnedParkingLocation? {
        init(context)
        return _pinnedLocation.value
    }

    private fun loadFromPrefs(context: Context): PinnedParkingLocation? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_EXISTS, false)) return null
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lng = prefs.getString(KEY_LNG, null)?.toDoubleOrNull() ?: return null
        val details = prefs.getString(KEY_DETAILS, "") ?: ""
        val address = prefs.getString(KEY_ADDRESS, "") ?: ""
        val timestamp = prefs.getLong(KEY_TIMESTAMP, 0L)
        return PinnedParkingLocation(lat, lng, details, address, timestamp)
    }

    fun savePinnedLocation(context: Context, location: PinnedParkingLocation) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_EXISTS, true)
            .putString(KEY_LAT, location.latitude.toString())
            .putString(KEY_LNG, location.longitude.toString())
            .putString(KEY_DETAILS, location.parkingDetails)
            .putString(KEY_ADDRESS, location.address)
            .putLong(KEY_TIMESTAMP, location.timestamp)
            .apply()
        _pinnedLocation.value = location
    }

    fun clearPinnedLocation(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_EXISTS)
            .remove(KEY_LAT)
            .remove(KEY_LNG)
            .remove(KEY_DETAILS)
            .remove(KEY_ADDRESS)
            .remove(KEY_TIMESTAMP)
            .apply()
        _pinnedLocation.value = null
    }

    fun formatPinnedTime(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val diff = System.currentTimeMillis() - timestamp
        return when {
            diff < 60_000L -> "Pinned just now"
            diff < 3600_000L -> "Pinned ${diff / 60_000L}m ago"
            diff < 86400_000L -> {
                val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
                "Pinned today at ${sdf.format(Date(timestamp))}"
            }
            else -> {
                val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                "Pinned on ${sdf.format(Date(timestamp))}"
            }
        }
    }

    suspend fun resolveAddress(context: Context, latitude: Double, longitude: Double): String {
        return withContext(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(context, Locale.getDefault())
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    val feature = addr.featureName
                    val thoroughfare = addr.thoroughfare
                    val subLocality = addr.subLocality
                    val locality = addr.locality

                    val parts = listOfNotNull(thoroughfare ?: feature, subLocality, locality)
                        .distinct()
                        .filter { it.isNotBlank() }

                    if (parts.isNotEmpty()) {
                        parts.joinToString(", ")
                    } else {
                        addr.getAddressLine(0) ?: String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
                    }
                } else {
                    String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
                }
            } catch (e: Exception) {
                String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
            }
        }
    }

    fun openDirections(context: Context, latitude: Double, longitude: Double) {
        try {
            val gmmIntentUri = Uri.parse("google.navigation:q=$latitude,$longitude")
            val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mapIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapIntent)
            } else {
                val fallbackUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude")
                val fallbackIntent = Intent(Intent.ACTION_VIEW, fallbackUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            }
        } catch (e: Exception) {
            try {
                val fallbackUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude")
                val fallbackIntent = Intent(Intent.ACTION_VIEW, fallbackUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            } catch (e2: Exception) {
                Toast.makeText(context, "Could not open directions app", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
