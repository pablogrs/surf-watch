package com.seaside.surfwatch.data

import android.content.Context
import android.content.SharedPreferences
import androidx.wear.tiles.TileService
import com.seaside.surfwatch.BuildConfig
import com.seaside.surfwatch.CompassRoseTileService

data class SurfSpot(
    val id: String,
    val name: String,
    val region: String,
    val lat: Double,
    val lng: Double
)

class SettingsManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "compass_rose_surf_settings"
        val DEFAULT_API_KEY: String = BuildConfig.STORMGLASS_API_KEY

        const val MODE_PRESET = "PRESET"
        const val MODE_GPS = "GPS"
        const val MODE_CUSTOM = "CUSTOM"

        private const val KEY_API_KEY = "key_stormglass_api_key"
        private const val KEY_LOCATION_MODE = "key_location_mode"
        private const val KEY_SELECTED_SPOT_ID = "key_selected_spot_id"
        private const val KEY_SELECTED_NAME = "key_selected_name"
        private const val KEY_LATITUDE = "key_latitude"
        private const val KEY_LONGITUDE = "key_longitude"

        val PRESET_SPOTS = listOf(
            SurfSpot("ponzos", "Ponzos", "Ferrol, Galicia", 43.555, -8.269),
            SurfSpot("pantin", "Pantín", "Valdoviño, Galicia", 43.640, -8.113),
            SurfSpot("doninos", "Doniños", "Ferrol, Galicia", 43.498, -8.324),
            SurfSpot("campelo", "Campelo", "Valdoviño, Galicia", 43.585, -8.204),
            SurfSpot("salinas", "Salinas", "Asturias", 43.578, -5.962),
            SurfSpot("mundaka", "Mundaka", "Basque Country", 43.407, -2.698),
            SurfSpot("zarautz", "Zarautz", "Basque Country", 43.287, -2.170),
            SurfSpot("hossegor", "Hossegor", "Landes, France", 43.666, -1.442),
            SurfSpot("supertubos", "Supertubos", "Peniche, Portugal", 39.345, -9.362),
            SurfSpot("ericeira", "Ribeira d'Ilhas", "Ericeira, Portugal", 38.987, -9.419)
        )
    }

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_API_KEY
        set(value) {
            prefs.edit().putString(KEY_API_KEY, value.trim()).apply()
        }

    val isDefaultApiKey: Boolean
        get() = prefs.getString(KEY_API_KEY, null).isNullOrBlank() || apiKey == DEFAULT_API_KEY

    fun resetApiKey() {
        prefs.edit().remove(KEY_API_KEY).apply()
    }

    var locationMode: String
        get() = prefs.getString(KEY_LOCATION_MODE, MODE_PRESET) ?: MODE_PRESET
        set(value) {
            prefs.edit().putString(KEY_LOCATION_MODE, value).apply()
        }

    var selectedSpotId: String
        get() = prefs.getString(KEY_SELECTED_SPOT_ID, "ponzos") ?: "ponzos"
        set(value) {
            prefs.edit().putString(KEY_SELECTED_SPOT_ID, value).apply()
        }

    var locationName: String
        get() = prefs.getString(KEY_SELECTED_NAME, "Ponzos") ?: "Ponzos"
        set(value) {
            prefs.edit().putString(KEY_SELECTED_NAME, value).apply()
        }

    var latitude: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LATITUDE, java.lang.Double.doubleToRawLongBits(43.555))
        )
        set(value) {
            prefs.edit().putLong(KEY_LATITUDE, java.lang.Double.doubleToRawLongBits(value)).apply()
        }

    var longitude: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LONGITUDE, java.lang.Double.doubleToRawLongBits(-8.269))
        )
        set(value) {
            prefs.edit().putLong(KEY_LONGITUDE, java.lang.Double.doubleToRawLongBits(value)).apply()
        }

    fun setPresetSpot(spot: SurfSpot) {
        locationMode = MODE_PRESET
        selectedSpotId = spot.id
        locationName = spot.name
        latitude = spot.lat
        longitude = spot.lng
        onSettingsChanged()
    }

    fun setGpsLocation(lat: Double, lng: Double) {
        locationMode = MODE_GPS
        locationName = String.format(java.util.Locale.US, "GPS (%.3f, %.3f)", lat, lng)
        latitude = lat
        longitude = lng
        onSettingsChanged()
    }

    fun setCustomCoordinates(lat: Double, lng: Double, name: String = "Custom") {
        locationMode = MODE_CUSTOM
        locationName = name
        latitude = lat
        longitude = lng
        onSettingsChanged()
    }

    fun onSettingsChanged() {
        // Clear cached JSON files so the tile immediately queries/loads for the new location/key
        StormglassRepo(context, apiKey).clearCache()
        // Notify Wear OS Tile manager to refresh the tile immediately
        try {
            TileService.getUpdater(context).requestUpdate(CompassRoseTileService::class.java)
        } catch (e: Exception) {
            // In unit test or non-tile environment
        }
    }
}
