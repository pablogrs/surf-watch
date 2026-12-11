package com.seaside.surfwatch.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

class StormglassRepo(
    private val context: Context,
    private val apiKey: String
) {
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    private val weatherFile = File(context.filesDir, "stormglass_weather.json")
    private val astronomyFile = File(context.filesDir, "stormglass_astronomy.json")
    private val tideFile = File(context.filesDir, "stormglass_tide.json")

    private fun loadSampleData(): StormglassSampleData? {
        val weatherSample: StormglassWeatherResponse? = try {
            context.assets.open("weather-sample.json").bufferedReader().use {
                json.decodeFromString<StormglassWeatherResponse>(it.readText())
            }
        } catch (e: Exception) {
            null
        }

        val bundledSample: StormglassSampleData? = try {
            context.assets.open("stormglass_sample.json").bufferedReader().use {
                json.decodeFromString<StormglassSampleData>(it.readText())
            }
        } catch (e: Exception) {
            null
        }

        val weather = weatherSample ?: bundledSample?.weather
        val tidesFromWeatherHours = weatherSample?.hours
            ?.filter { it.effectiveSeaLevel != null }
            ?.map {
                TideData(
                    time = it.time,
                    noaa = it.seaLevel?.get("noaa"),
                    sg = it.seaLevel?.get("sg"),
                    meto = it.seaLevel?.get("meto")
                )
            }
        val tides = if (!tidesFromWeatherHours.isNullOrEmpty()) {
            StormglassTideResponse(tidesFromWeatherHours)
        } else {
            bundledSample?.tides
        }

        return StormglassSampleData(
            weather = weather,
            tides = tides,
            astronomy = bundledSample?.astronomy
        )
    }

    suspend fun getWeatherData(lat: Double, lng: Double): StormglassWeatherResponse? = withContext(Dispatchers.IO) {
        if (weatherFile.exists()) {
            val content = weatherFile.readText()
            if (content.isNotEmpty()) {
                try {
                    val data = json.decodeFromString<StormglassWeatherResponse>(content)
                    // Check if cache is still valid (contains current or future data)
                    val lastHour = data.hours.lastOrNull()?.time?.let { Instant.parse(it) }
                    if (lastHour != null && lastHour.isAfter(Instant.now())) {
                        return@withContext data
                    }
                    weatherFile.delete()
                } catch (e: Exception) {
                    weatherFile.delete()
                }
            }
        }

        if (apiKey.isBlank()) {
            return@withContext loadSampleData()?.weather
        }

        val start = Instant.now().truncatedTo(ChronoUnit.HOURS).toString()
        val end = Instant.now().plus(24, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS).toString()
        val params = "swellHeight,swellPeriod,swellDirection,waveHeight,wavePeriod,waveDirection,windSpeed,windDirection,airTemperature,waterTemperature,seaLevel"
        
        val url = "https://api.stormglass.io/v2/weather/point?lat=$lat&lng=$lng&params=$params&start=$start&end=$end"
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", apiKey)
            .build()

        val response = try { client.newCall(request).execute() } catch (e: Exception) { null }
        if (response?.isSuccessful == true) {
            val body = response.body?.string() ?: return@withContext loadSampleData()?.weather
            if (body.contains("\"errors\":") || body.contains("\"error\":")) {
                // Stormglass sometimes returns 200 with error details in JSON
                return@withContext loadSampleData()?.weather
            }
            weatherFile.writeText(body)
            return@withContext json.decodeFromString<StormglassWeatherResponse>(body)
        }
        loadSampleData()?.weather
    }

    suspend fun getAstronomyData(lat: Double, lng: Double): StormglassAstronomyResponse? = withContext(Dispatchers.IO) {
        if (astronomyFile.exists()) {
            val content = astronomyFile.readText()
            if (content.isNotEmpty()) {
                try {
                    val data = json.decodeFromString<StormglassAstronomyResponse>(content)
                    val lastDate = data.data.lastOrNull()?.time?.let { Instant.parse(it) }
                    if (lastDate != null && lastDate.isAfter(Instant.now())) {
                        return@withContext data
                    }
                    astronomyFile.delete()
                } catch (e: Exception) {
                    astronomyFile.delete()
                }
            }
        }

        if (apiKey.isBlank()) {
            return@withContext loadSampleData()?.astronomy
        }

        val start = Instant.now().truncatedTo(ChronoUnit.HOURS).toString()
        val end = Instant.now().plus(48, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS).toString()
        
        val url = "https://api.stormglass.io/v2/astronomy/point?lat=$lat&lng=$lng&start=$start&end=$end"
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", apiKey)
            .build()

        val response = try { client.newCall(request).execute() } catch (e: Exception) { null }
        if (response?.isSuccessful == true) {
            val body = response.body?.string() ?: return@withContext loadSampleData()?.astronomy
            if (body.contains("\"errors\":") || body.contains("\"error\":")) {
                return@withContext loadSampleData()?.astronomy
            }
            astronomyFile.writeText(body)
            return@withContext json.decodeFromString<StormglassAstronomyResponse>(body)
        }
        loadSampleData()?.astronomy
    }

    suspend fun getTideData(lat: Double, lng: Double): StormglassTideResponse? = withContext(Dispatchers.IO) {
        if (tideFile.exists()) {
            val content = tideFile.readText()
            if (content.isNotEmpty()) {
                try {
                    val data = json.decodeFromString<StormglassTideResponse>(content)
                    val lastTide = data.data.lastOrNull()?.time?.let { Instant.parse(it) }
                    if (lastTide != null && lastTide.isAfter(Instant.now())) {
                        return@withContext data
                    }
                    tideFile.delete()
                } catch (e: Exception) {
                    tideFile.delete()
                }
            }
        }

        if (apiKey.isBlank()) {
            return@withContext loadSampleData()?.tides
        }

        val start = Instant.now().truncatedTo(ChronoUnit.HOURS).toString()
        val end = Instant.now().plus(48, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS).toString()
        
        val url = "https://api.stormglass.io/v2/tide/sea-level/point?lat=$lat&lng=$lng&start=$start&end=$end"
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", apiKey)
            .build()

        val response = try { client.newCall(request).execute() } catch (e: Exception) { null }
        if (response?.isSuccessful == true) {
            val body = response.body?.string() ?: return@withContext loadSampleData()?.tides
            if (body.contains("\"errors\":") || body.contains("\"error\":")) {
                return@withContext loadSampleData()?.tides
            }
            tideFile.writeText(body)
            return@withContext json.decodeFromString<StormglassTideResponse>(body)
        }
        loadSampleData()?.tides
    }

    // Call this to clear cache and force fresh API calls
    fun clearCache() {
        if (weatherFile.exists()) weatherFile.delete()
        if (astronomyFile.exists()) astronomyFile.delete()
        if (tideFile.exists()) tideFile.delete()
    }
}
