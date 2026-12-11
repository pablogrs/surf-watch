package com.seaside.surfwatch.data

import kotlinx.serialization.Serializable

@Serializable
data class StormglassWeatherResponse(
    val hours: List<WeatherHour> = emptyList()
)

@Serializable
data class WeatherHour(
    val time: String,
    val swellHeight: Map<String, Float>? = null,
    val swellPeriod: Map<String, Float>? = null,
    val swellDirection: Map<String, Float>? = null,
    val waveHeight: Map<String, Float>? = null,
    val wavePeriod: Map<String, Float>? = null,
    val waveDirection: Map<String, Float>? = null,
    val windSpeed: Map<String, Float>? = null,
    val windDirection: Map<String, Float>? = null,
    val airTemperature: Map<String, Float>? = null,
    val waterTemperature: Map<String, Float>? = null,
    val seaLevel: Map<String, Float>? = null
) {
    /** Prefer NOAA values first, falling back to SG, ECMWF, METEO, DWD, METO, etc. */
    val effectiveAirTemperature: Float?
        get() = airTemperature?.get("noaa")
            ?: airTemperature?.get("sg")
            ?: airTemperature?.values?.firstOrNull()

    val effectiveWaterTemperature: Float?
        get() = waterTemperature?.get("noaa")
            ?: waterTemperature?.get("sg")
            ?: waterTemperature?.values?.firstOrNull()

    val effectiveWindSpeed: Float?
        get() = windSpeed?.get("noaa")
            ?: windSpeed?.get("sg")
            ?: windSpeed?.values?.firstOrNull()

    val effectiveWindDirection: Float?
        get() = windDirection?.get("noaa")
            ?: windDirection?.get("sg")
            ?: windDirection?.values?.firstOrNull()

    val effectiveSwellHeight: Float?
        get() = swellHeight?.get("noaa")
            ?: waveHeight?.get("noaa")
            ?: swellHeight?.get("sg")
            ?: waveHeight?.get("sg")
            ?: swellHeight?.values?.firstOrNull()
            ?: waveHeight?.values?.firstOrNull()

    val effectiveSwellPeriod: Float?
        get() = swellPeriod?.get("noaa")
            ?: wavePeriod?.get("noaa")
            ?: swellPeriod?.get("sg")
            ?: wavePeriod?.get("sg")
            ?: swellPeriod?.values?.firstOrNull()
            ?: wavePeriod?.values?.firstOrNull()

    val effectiveSwellDirection: Float?
        get() = swellDirection?.get("noaa")
            ?: waveDirection?.get("noaa")
            ?: windDirection?.get("noaa")
            ?: swellDirection?.get("sg")
            ?: waveDirection?.get("sg")
            ?: windDirection?.get("sg")
            ?: swellDirection?.values?.firstOrNull()
            ?: waveDirection?.values?.firstOrNull()

    val effectiveSeaLevel: Float?
        get() = seaLevel?.get("noaa")
            ?: seaLevel?.get("sg")
            ?: seaLevel?.get("meto")
            ?: seaLevel?.values?.firstOrNull()
}

@Serializable
data class StormglassAstronomyResponse(
    val data: List<AstronomyData> = emptyList()
)

@Serializable
data class AstronomyData(
    val time: String,
    val sunrise: String? = null,
    val sunset: String? = null,
    val moonPhase: MoonPhase? = null
)

@Serializable
data class MoonPhase(
    val current: MoonPhaseCurrent? = null
)

@Serializable
data class MoonPhaseCurrent(
    val value: Float? = null,
    val text: String? = null
)

@Serializable
data class StormglassTideResponse(
    val data: List<TideData> = emptyList()
)

@Serializable
data class StormglassSampleData(
    val weather: StormglassWeatherResponse? = null,
    val tides: StormglassTideResponse? = null,
    val astronomy: StormglassAstronomyResponse? = null,
    val hours: List<WeatherHour>? = null
)

@Serializable
data class TideData(
    val time: String,
    val height: Float? = null,
    val type: String? = null,
    val sg: Float? = null,
    val noaa: Float? = null,
    val meto: Float? = null
) {
    val displayHeight: Float
        get() = noaa ?: sg ?: height ?: meto ?: 0f
}
