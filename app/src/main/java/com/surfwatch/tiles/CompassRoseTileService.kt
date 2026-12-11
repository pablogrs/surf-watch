package com.seaside.surfwatch

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Colors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Image
import com.seaside.surfwatch.R
import com.seaside.surfwatch.data.AstronomyData
import com.seaside.surfwatch.data.SettingsManager
import com.seaside.surfwatch.data.StormglassAstronomyResponse
import com.seaside.surfwatch.data.StormglassRepo
import com.seaside.surfwatch.data.StormglassTideResponse
import com.seaside.surfwatch.data.StormglassWeatherResponse
import com.seaside.surfwatch.data.TideData
import com.seaside.surfwatch.data.WeatherHour
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Tasks
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.tiles.SuspendingTileService
import com.google.android.horologist.tiles.images.drawableResToImageResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val RESOURCES_VERSION = "4"
private const val ID_IC_MOON_NEW = "ic_moon_new"
private const val ID_IC_MOON_WAXING_CRESCENT = "ic_moon_waxing_crescent"
private const val ID_IC_MOON_FIRST_QUARTER = "ic_moon_first_quarter"
private const val ID_IC_MOON_WAXING_GIBBOUS = "ic_moon_waxing_gibbous"
private const val ID_IC_MOON_FULL = "ic_moon_full"
private const val ID_IC_MOON_WANING_GIBBOUS = "ic_moon_waning_gibbous"
private const val ID_IC_MOON_LAST_QUARTER = "ic_moon_last_quarter"
private const val ID_IC_MOON_WANING_CRESCENT = "ic_moon_waning_crescent"

// Swell / wave forecast window: 24h full-day cycle with 1 bar per hour → 25 bars
private const val SWELL_FORECAST_HOURS = 24
private const val SWELL_SAMPLE_STEP_H = 1
private const val SWELL_BAR_COUNT = SWELL_FORECAST_HOURS / SWELL_SAMPLE_STEP_H + 1 // 25

// Tide forecast window: 24h full-day cycle with 1 bar per hour → 25 bars
private const val TIDE_FORECAST_HOURS = 24
private const val TIDE_SAMPLE_STEP_H = 1
private const val TIDE_BAR_COUNT = TIDE_FORECAST_HOURS / TIDE_SAMPLE_STEP_H + 1 // 25

@OptIn(ExperimentalHorologistApi::class)
class CompassRoseTileService : SuspendingTileService() {

    private lateinit var settingsManager: SettingsManager
    private lateinit var repo: StormglassRepo

    override fun onCreate() {
        super.onCreate()
        settingsManager = SettingsManager(this)
        repo = StormglassRepo(this, settingsManager.apiKey)
    }

    private suspend fun getLocation(): android.location.Location? = withContext(Dispatchers.IO) {
        val fusedLocationClient =
            LocationServices.getFusedLocationProviderClient(this@CompassRoseTileService)
        try {
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                return@withContext null
            }
            val task =
                fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
            Tasks.await(task, 5, TimeUnit.SECONDS)
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun resourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ResourceBuilders.Resources {
        return ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .addIdToImageMapping(ID_IC_MOON_NEW, drawableResToImageResource(R.drawable.ic_moon_new))
            .addIdToImageMapping(
                ID_IC_MOON_WAXING_CRESCENT,
                drawableResToImageResource(R.drawable.ic_moon_waxing_crescent)
            )
            .addIdToImageMapping(
                ID_IC_MOON_FIRST_QUARTER,
                drawableResToImageResource(R.drawable.ic_moon_first_quarter)
            )
            .addIdToImageMapping(
                ID_IC_MOON_WAXING_GIBBOUS,
                drawableResToImageResource(R.drawable.ic_moon_waxing_gibbous)
            )
            .addIdToImageMapping(ID_IC_MOON_FULL, drawableResToImageResource(R.drawable.ic_moon_full))
            .addIdToImageMapping(
                ID_IC_MOON_WANING_GIBBOUS,
                drawableResToImageResource(R.drawable.ic_moon_waning_gibbous)
            )
            .addIdToImageMapping(
                ID_IC_MOON_LAST_QUARTER,
                drawableResToImageResource(R.drawable.ic_moon_last_quarter)
            )
            .addIdToImageMapping(
                ID_IC_MOON_WANING_CRESCENT,
                drawableResToImageResource(R.drawable.ic_moon_waning_crescent)
            )
            .build()
    }

    override suspend fun tileRequest(
        requestParams: RequestBuilders.TileRequest
    ): TileBuilders.Tile {
        if (!::settingsManager.isInitialized) {
            settingsManager = SettingsManager(this)
        }
        repo = StormglassRepo(this, settingsManager.apiKey)

        val (lat, lng) = when (settingsManager.locationMode) {
            SettingsManager.MODE_GPS -> {
                val location = getLocation()
                if (location != null && location.latitude != 0.0) {
                    settingsManager.latitude = location.latitude
                    settingsManager.longitude = location.longitude
                    Pair(location.latitude, location.longitude)
                } else {
                    Pair(settingsManager.latitude, settingsManager.longitude)
                }
            }
            else -> {
                Pair(settingsManager.latitude, settingsManager.longitude)
            }
        }

        android.util.Log.d("Stormglass", "Fetching data for mode=${settingsManager.locationMode}, spot=${settingsManager.locationName}, lat=$lat, lng=$lng")

        val weather = repo.getWeatherData(lat, lng)
        val astronomy = repo.getAstronomyData(lat, lng)
        val tides = repo.getTideData(lat, lng)

        val deviceParams = requestParams.deviceConfiguration
        val singleTileTimeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder()
                            .setRoot(mainLayout(deviceParams, this, weather, astronomy, tides))
                            .build()
                    )
                    .build()
            )
            .build()

        return TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(singleTileTimeline)
            .build()
    }

    private fun mainLayout(
        deviceParameters: DeviceParameters,
        context: Context,
        weather: StormglassWeatherResponse?,
        astronomy: StormglassAstronomyResponse?,
        tides: StormglassTideResponse?
    ): LayoutElement {
        val colors = Colors.DEFAULT
        val dividerColor = argb(0x33FFFFFF.toInt())
        val dividerThickness = dp(0.5f)
        // Round watch bezel: keep content inside the circle (top/bottom clip hardest)
        val sidePad = dp(18f)
        val topBottomPad = dp(14f)

        fun divider(): LayoutElement =
            Box.Builder()
                .setWidth(expand())
                .setHeight(dividerThickness)
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setPadding(
                            ModifiersBuilders.Padding.Builder()
                                .setStart(sidePad)
                                .setEnd(sidePad)
                                .build()
                        )
                        .setBackground(
                            ModifiersBuilders.Background.Builder().setColor(dividerColor).build()
                        )
                        .build()
                )
                .build()

        fun panelRow(
            content: LayoutElement,
            extraTop: Float = 0f,
            extraBottom: Float = 0f
        ): LayoutElement =
            Box.Builder()
                .setWidth(expand())
                .setHeight(expand())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setPadding(
                            ModifiersBuilders.Padding.Builder()
                                .setStart(sidePad)
                                .setEnd(sidePad)
                                .setTop(dp(extraTop))
                                .setBottom(dp(extraBottom))
                                .build()
                        )
                        .build()
                )
                .addContent(content)
                .build()

        val launchSettings = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(context.packageName)
                    .setClassName("com.seaside.surfwatch.SettingsActivity")
                    .build()
            )
            .build()

        val settingsClickable = ModifiersBuilders.Clickable.Builder()
            .setId("open_surf_settings")
            .setOnClick(launchSettings)
            .build()

        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setTop(topBottomPad)
                            .setBottom(topBottomPad)
                            .build()
                    )
                    .setClickable(settingsClickable)
                    .build()
            )
            .addContent(
                Column.Builder()
                    .setWidth(expand())
                    .setHeight(expand())
                    .addContent(panelRow(windLayout(deviceParameters, context, weather), extraTop = 2f))
                    .addContent(divider())
                    .addContent(panelRow(swellLayout(deviceParameters, context, weather)))
                    .addContent(divider())
                    .addContent(panelRow(tidesLayout(deviceParameters, context, tides)))
                    .addContent(divider())
                    .addContent(
                        panelRow(
                            sunMoonLayout(deviceParameters, context, astronomy, weather),
                            extraBottom = 2f
                        )
                    )
                    .build()
            )
            .build()
    }

    private fun getCardinalDirection(degrees: Float): String {
        val directions = arrayOf(
            "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
        )
        val index = ((degrees + 11.25) / 22.5).toInt() % 16
        return directions[index]
    }

    /** Compact left stack used on every Garmin-like panel. */
    private fun panelMeta(
        context: Context,
        colors: Colors,
        title: String,
        line1: String,
        line2: String? = null,
        widthDp: Float = 48f
    ): LayoutElement {
        val col = Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(title)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(7f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
                            .setColor(argb(colors.onSurface))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(line1)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(11f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(colors.primary))
                            .build()
                    )
                    .build()
            )
        if (line2 != null) {
            col.addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(line2)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(8f))
                            .setColor(argb(colors.primary))
                            .build()
                    )
                    .build()
            )
        }
        return Box.Builder()
            .setWidth(dp(widthDp))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
            .addContent(col.build())
            .build()
    }

    private fun directionArrow(context: Context, colors: Colors, directionDeg: Float): LayoutElement {
        return Text.Builder(context, "↑")
            .setTypography(Typography.TYPOGRAPHY_CAPTION1)
            .setColor(argb(colors.primary))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setTransformation(
                        ModifiersBuilders.Transformation.Builder()
                            .setRotation(degrees(directionDeg))
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun windLayout(
        deviceParameters: DeviceParameters,
        context: Context,
        weather: StormglassWeatherResponse?
    ): LayoutElement {
        val colors = Colors.DEFAULT
        val currentHour = weather?.hours?.firstOrNull()
        val windSpeedMs = currentHour?.effectiveWindSpeed ?: 0f
        val windSpeedKmh = Math.round(windSpeedMs * 3.6f)
        val windDir = currentHour?.effectiveWindDirection ?: 0f
        val windDirCard = getCardinalDirection(windDir)
        val temp = currentHour?.effectiveAirTemperature?.let { Math.round(it) } ?: 0
        val waterTemp = currentHour?.effectiveWaterTemperature?.let { Math.round(it) } ?: 0

        // Wind + temps on top; thin vertical divider with real padding (empty width-only
        // spacers can collapse in ProtoLayout rows).
        // Top-align so TEMP title sits on the same line as WIND (and other panel titles).
        val vDividerColor = argb(0x33FFFFFF.toInt())
        val clusterPad = dp(18f)
        return Box.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(
                Row.Builder()
                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_TOP)
                    .addContent(
                        Column.Builder()
                            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
                            .setModifiers(
                                ModifiersBuilders.Modifiers.Builder()
                                    .setPadding(
                                        ModifiersBuilders.Padding.Builder()
                                            .setEnd(clusterPad)
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("WIND")
                                    .setFontStyle(
                                        LayoutElementBuilders.FontStyle.Builder()
                                            .setSize(sp(7f))
                                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
                                            .setColor(argb(colors.onSurface))
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("$windSpeedKmh km/h")
                                    .setFontStyle(
                                        LayoutElementBuilders.FontStyle.Builder()
                                            .setSize(sp(9f))
                                            .setColor(argb(colors.primary))
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                Row.Builder()
                                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                                    .addContent(
                                        LayoutElementBuilders.Text.Builder()
                                            .setText(windDirCard)
                                            .setFontStyle(
                                                LayoutElementBuilders.FontStyle.Builder()
                                                    .setSize(sp(9f))
                                                    .setColor(argb(colors.primary))
                                                    .build()
                                            )
                                            .build()
                                    )
                                    .addContent(Box.Builder().setWidth(dp(3f)).build())
                                    .addContent(directionArrow(context, colors, windDir))
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        Box.Builder()
                            .setWidth(dp(0.5f))
                            .setHeight(dp(30f))
                            .setModifiers(
                                ModifiersBuilders.Modifiers.Builder()
                                    .setBackground(
                                        ModifiersBuilders.Background.Builder()
                                            .setColor(vDividerColor)
                                            .build()
                                    )
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        Column.Builder()
                            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
                            .setModifiers(
                                ModifiersBuilders.Modifiers.Builder()
                                    .setPadding(
                                        ModifiersBuilders.Padding.Builder()
                                            .setStart(clusterPad)
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("TEMP")
                                    .setFontStyle(
                                        LayoutElementBuilders.FontStyle.Builder()
                                            .setSize(sp(7f))
                                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
                                            .setColor(argb(colors.onSurface))
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("Air $temp°")
                                    .setFontStyle(
                                        LayoutElementBuilders.FontStyle.Builder()
                                            .setSize(sp(9f))
                                            .setColor(argb(colors.primary))
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("Sea $waterTemp°")
                                    .setFontStyle(
                                        LayoutElementBuilders.FontStyle.Builder()
                                            .setSize(sp(9f))
                                            .setColor(argb(colors.primary))
                                            .build()
                                    )
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
    }

    private fun swellLayout(
        deviceParameters: DeviceParameters,
        context: Context,
        weather: StormglassWeatherResponse?
    ): LayoutElement {
        val colors = Colors.DEFAULT
        val hours = weather?.hours ?: emptyList()
        val currentHour = hours.firstOrNull()
        val height = currentHour?.effectiveSwellHeight ?: 0f
        val period = currentHour?.effectiveSwellPeriod ?: 0f
        val direction = currentHour?.effectiveSwellDirection ?: 0f

        val forecast = (0 until SWELL_BAR_COUNT).map { i ->
            val hourIdx = i * SWELL_SAMPLE_STEP_H
            if (hourIdx < hours.size) hours[hourIdx].effectiveSwellHeight ?: 0f else 0f
        }

        val swellLabels = extractHourlyTimeLabels(hours, SWELL_BAR_COUNT)
        val swellHighlightIndex = findCurrentHourIndex(hours.take(SWELL_BAR_COUNT).map { it.time })
        val swellDirCard = getCardinalDirection(direction)
        val valueStyle = LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(9f))
            .setColor(argb(colors.primary))
            .build()

        // Left meta: height + period with direction (cardinal + arrow) beside the period.
        val swellMeta = Box.Builder()
            .setWidth(dp(48f))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
            .addContent(
                Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText("SWELL")
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(7f))
                                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
                                    .setColor(argb(colors.onSurface))
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(String.format(java.util.Locale.US, "%.1fm", height))
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(11f))
                                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                                    .setColor(argb(colors.primary))
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        Row.Builder()
                            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText(String.format(java.util.Locale.US, "%.0fs ", period))
                                    .setFontStyle(valueStyle)
                                    .build()
                            )
                            .addContent(Box.Builder().setWidth(dp(3f)).build())
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText(swellDirCard)
                                    .setFontStyle(valueStyle)
                                    .build()
                            )
                            .addContent(Box.Builder().setWidth(dp(2f)).build())
                            .addContent(directionArrow(context, colors, direction))
                            .build()
                    )
                    .build()
            )
            .build()

        return Row.Builder()
            .setWidth(expand())
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(swellMeta)
            .addContent(Box.Builder().setWidth(dp(2f)).build())
            .addContent(
                Box.Builder()
                    .setWidth(expand())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        barChart(
                            colors = colors,
                            values = forecast,
                            forecastHours = SWELL_FORECAST_HOURS,
                            maxBarHeight = 16f,
                            showTimeAxis = true,
                            timeLabels = swellLabels,
                            highlightIndex = swellHighlightIndex
                        )
                    )
                    .build()
            )
            .build()
    }

    private fun tidesLayout(
        deviceParameters: DeviceParameters,
        context: Context,
        tides: StormglassTideResponse?
    ): LayoutElement {
        val colors = Colors.DEFAULT
        val data = tides?.data ?: emptyList()

        val now = java.time.Instant.now()
        val nextWindow = now.plus((TIDE_FORECAST_HOURS + 1).toLong(), java.time.temporal.ChronoUnit.HOURS)
        var forecastData = data.filter {
            val time = try {
                java.time.Instant.parse(it.time)
            } catch (e: Exception) {
                null
            }
            time != null && time.isAfter(now.minusSeconds(3600)) && time.isBefore(nextWindow)
        }.sortedBy { it.time }

        // Fallback for bundled sample data outside "now"
        if (forecastData.isEmpty() && data.isNotEmpty()) {
            forecastData = data.take(TIDE_FORECAST_HOURS + 1)
        }

        val sampledData = (0 until TIDE_BAR_COUNT).map { i ->
            val idx = i * TIDE_SAMPLE_STEP_H
            if (idx < forecastData.size) forecastData[idx] else null
        }

        val rawForecast = sampledData.map { it?.displayHeight ?: 0f }
        val minVal = if (rawForecast.isNotEmpty()) rawForecast.minOrNull() ?: 0f else 0f
        val maxVal = if (rawForecast.isNotEmpty()) rawForecast.maxOrNull() ?: 0f else 0f

        // Shift by logical zero (Chart Datum / Lowest Astronomical Tide)
        val baseline = minVal
        val shiftedForecast = rawForecast.map { (it - baseline).coerceAtLeast(0f) }
        val currentShifted = ((rawForecast.firstOrNull() ?: 0f) - baseline).coerceAtLeast(0f)
        val maxShifted = (maxVal - baseline).coerceAtLeast(0f)

        val tideLabels = extractTideExtremaLabels(shiftedForecast, sampledData)
        val tideHighlightIndex = findCurrentHourIndex(sampledData.map { it?.time })

        val tideMeta = Box.Builder()
            .setWidth(dp(30f))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
            .addContent(
                Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText("TIDE")
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(7f))
                                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
                                    .setColor(argb(colors.onSurface))
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(String.format(java.util.Locale.US, "%.1fm", maxShifted))
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(8f))
                                    .setColor(argb(colors.primary))
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText("0m")
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(8f))
                                    .setColor(argb(colors.onSurface))
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()

        return Row.Builder()
            .setWidth(expand())
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(tideMeta)
            .addContent(Box.Builder().setWidth(dp(2f)).build())
            .addContent(
                Box.Builder()
                    .setWidth(expand())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        barChart(
                            colors = colors,
                            values = shiftedForecast,
                            forecastHours = TIDE_FORECAST_HOURS,
                            maxBarHeight = 16f,
                            isCentered = false,
                            showTimeAxis = true,
                            timeLabels = tideLabels,
                            highlightIndex = tideHighlightIndex
                        )
                    )
                    .build()
            )
            .build()
    }

    /**
     * Finds peaks (high tide) and troughs (low tide) across the 24h sampled dataset,
     * formatting their times in 24h format (e.g. "00", "06", "12", "18") returning exactly 4 times.
     */
    private fun extractTideExtremaLabels(
        forecast: List<Float>,
        sampledData: List<TideData?>
    ): List<String> {
        if (forecast.size < 3) return listOf("00", "06", "12", "18")

        val extremaIndices = mutableListOf<Int>()

        for (i in forecast.indices) {
            val curr = forecast[i]
            val prev = if (i > 0) forecast[i - 1] else null
            val next = if (i < forecast.size - 1) forecast[i + 1] else null

            val isMax = when {
                prev != null && next != null -> curr > prev && curr >= next
                prev == null && next != null -> curr > next
                prev != null && next == null -> curr > prev
                else -> false
            }

            val isMin = when {
                prev != null && next != null -> curr < prev && curr <= next
                prev == null && next != null -> curr < next
                prev != null && next == null -> curr < prev
                else -> false
            }

            if (isMax || isMin) {
                // Ensure at least 3 hours spacing from previous extremum to avoid noise
                if (extremaIndices.isEmpty() || (i - extremaIndices.last()) >= 3) {
                    extremaIndices.add(i)
                }
            }
        }

        // Display at most 4 times in 24h format across the 24-hour cycle
        val selectedIndices = if (extremaIndices.size >= 4) {
            extremaIndices.take(4)
        } else if (extremaIndices.isNotEmpty()) {
            val res = extremaIndices.toMutableList()
            val step = (forecast.size - 1) / 3
            for (fallback in listOf(0, step, step * 2, forecast.size - 1)) {
                if (res.size < 4 && !res.contains(fallback)) {
                    res.add(fallback)
                }
            }
            res.sorted().take(4)
        } else {
            val step = (forecast.size - 1) / 3
            listOf(0, step, step * 2, (forecast.size - 1) * 3 / 4).filter { it < forecast.size }
        }

        return selectedIndices.map { idx ->
            val item = sampledData.getOrNull(idx)
            val timeStr = item?.time
            if (timeStr != null) {
                try {
                    val instant = java.time.Instant.parse(timeStr)
                    val zdt = instant.atZone(java.time.ZoneId.systemDefault())
                    String.format(java.util.Locale.US, "%02d", zdt.hour)
                } catch (e: Exception) {
                    String.format(java.util.Locale.US, "%02d", idx)
                }
            } else {
                val zdt = java.time.Instant.now().plus(idx.toLong(), java.time.temporal.ChronoUnit.HOURS)
                    .atZone(java.time.ZoneId.systemDefault())
                String.format(java.util.Locale.US, "%02d", zdt.hour)
            }
        }
    }

    private fun extractHourlyTimeLabels(
        hours: List<WeatherHour>,
        barCount: Int
    ): List<String> {
        val targetIndices = listOf(0, (barCount - 1) / 4, (barCount - 1) / 2, (barCount - 1) * 3 / 4)
        return targetIndices.map { idx ->
            val item = hours.getOrNull(idx)
            val timeStr = item?.time
            if (timeStr != null) {
                try {
                    val instant = java.time.Instant.parse(timeStr)
                    val zdt = instant.atZone(java.time.ZoneId.systemDefault())
                    String.format(java.util.Locale.US, "%02d", zdt.hour)
                } catch (e: Exception) {
                    String.format(java.util.Locale.US, "%02d", idx)
                }
            } else {
                val zdt = java.time.Instant.now().plus(idx.toLong(), java.time.temporal.ChronoUnit.HOURS)
                    .atZone(java.time.ZoneId.systemDefault())
                String.format(java.util.Locale.US, "%02d", zdt.hour)
            }
        }
    }

    private fun findCurrentHourIndex(
        sampledTimes: List<String?>
    ): Int {
        val now = java.time.Instant.now()
        val nowZdt = now.atZone(java.time.ZoneId.systemDefault())
        val nowHour = nowZdt.hour

        // 1. Try finding closest timestamp within 1 hour of now
        var bestIndex = -1
        var minDiffSeconds = Long.MAX_VALUE
        for (i in sampledTimes.indices) {
            val timeStr = sampledTimes[i] ?: continue
            try {
                val instant = java.time.Instant.parse(timeStr)
                val diff = Math.abs(instant.epochSecond - now.epochSecond)
                if (diff < minDiffSeconds && diff <= 3600) {
                    minDiffSeconds = diff
                    bestIndex = i
                }
            } catch (e: Exception) {}
        }
        if (bestIndex != -1) return bestIndex

        // 2. If timestamps are from sample data on another day, match by hour of day (0..23)
        for (i in sampledTimes.indices) {
            val timeStr = sampledTimes[i] ?: continue
            try {
                val instant = java.time.Instant.parse(timeStr)
                val zdt = instant.atZone(java.time.ZoneId.systemDefault())
                if (zdt.hour == nowHour) {
                    return i
                }
            } catch (e: Exception) {}
        }

        // 3. Default to first bar (0)
        return 0
    }

    /** Stormglass moonPhase value is 0..1 (0 new, 0.25 first quarter, 0.5 full, 0.75 last). */
    private fun moonPhaseResourceId(value: Float?): String {
        val v = ((value ?: 0f) % 1f + 1f) % 1f
        return when {
            v < 0.0625f || v >= 0.9375f -> ID_IC_MOON_NEW
            v < 0.1875f -> ID_IC_MOON_WAXING_CRESCENT
            v < 0.3125f -> ID_IC_MOON_FIRST_QUARTER
            v < 0.4375f -> ID_IC_MOON_WAXING_GIBBOUS
            v < 0.5625f -> ID_IC_MOON_FULL
            v < 0.6875f -> ID_IC_MOON_WANING_GIBBOUS
            v < 0.8125f -> ID_IC_MOON_LAST_QUARTER
            else -> ID_IC_MOON_WANING_CRESCENT
        }
    }

    /**
     * Two short lines for the moon label (e.g. "First" / "Quarter").
     * First Quarter is NOT Waxing Crescent: crescent is a thin sliver (~0.125),
     * first quarter is half-lit (~0.25).
     */
    private fun moonPhaseLines(value: Float?, fallbackText: String?): Pair<String, String?> {
        if (value != null) {
            val v = ((value % 1f) + 1f) % 1f
            return when {
                v < 0.0625f || v >= 0.9375f -> "New" to "Moon"
                v < 0.1875f -> "Waxing" to "Crescent"
                v < 0.3125f -> "First" to "Quarter"
                v < 0.4375f -> "Waxing" to "Gibbous"
                v < 0.5625f -> "Full" to "Moon"
                v < 0.6875f -> "Waning" to "Gibbous"
                v < 0.8125f -> "Last" to "Quarter"
                else -> "Waning" to "Crescent"
            }
        }
        val text = fallbackText?.takeIf { it.isNotBlank() } ?: "—"
        val parts = text.trim().split(Regex("\\s+"), limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else text to null
    }

    private fun formatTime24(isoString: String?): String {
        if (isoString == null) return "--:--"
        return try {
            val instant = java.time.Instant.parse(isoString)
            val zdt = instant.atZone(java.time.ZoneId.systemDefault())
            String.format(java.util.Locale.US, "%02d:%02d", zdt.hour, zdt.minute)
        } catch (e: Exception) {
            isoString.substringAfter("T").substring(0, 5)
        }
    }

    private fun sunMoonLayout(
        deviceParameters: DeviceParameters,
        context: Context,
        astronomy: StormglassAstronomyResponse?,
        @Suppress("UNUSED_PARAMETER") weather: StormglassWeatherResponse?
    ): LayoutElement {
        val colors = Colors.DEFAULT
        val data = astronomy?.data?.firstOrNull()
        val sunrise = formatTime24(data?.sunrise)
        val sunset = formatTime24(data?.sunset)
        val moonValue = data?.moonPhase?.current?.value
        val (moonLine1, moonLine2) = moonPhaseLines(moonValue, data?.moonPhase?.current?.text)
        val moonIconId = moonPhaseResourceId(moonValue)

        // Match top wind/temp panel: two titled clusters + hairline divider + real padding.
        val vDividerColor = argb(0x33FFFFFF.toInt())
        val clusterPad = dp(18f)
        val valueStyle = LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(9f))
            .setColor(argb(colors.primary))
            .build()
        val titleStyle = LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(7f))
            .setWeight(LayoutElementBuilders.FONT_WEIGHT_MEDIUM)
            .setColor(argb(colors.onSurface))
            .build()

        return Box.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(
                Row.Builder()
                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_TOP)
                    .addContent(
                        Column.Builder()
                            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
                            .setModifiers(
                                ModifiersBuilders.Modifiers.Builder()
                                    .setPadding(
                                        ModifiersBuilders.Padding.Builder()
                                            .setEnd(clusterPad)
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("SUN")
                                    .setFontStyle(titleStyle)
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("Rise $sunrise")
                                    .setFontStyle(valueStyle)
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("Set $sunset")
                                    .setFontStyle(valueStyle)
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        Box.Builder()
                            .setWidth(dp(0.5f))
                            .setHeight(dp(30f))
                            .setModifiers(
                                ModifiersBuilders.Modifiers.Builder()
                                    .setBackground(
                                        ModifiersBuilders.Background.Builder()
                                            .setColor(vDividerColor)
                                            .build()
                                    )
                                    .build()
                            )
                            .build()
                    )
                    .addContent(
                        Column.Builder()
                            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
                            .setModifiers(
                                ModifiersBuilders.Modifiers.Builder()
                                    .setPadding(
                                        ModifiersBuilders.Padding.Builder()
                                            .setStart(clusterPad)
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText("MOON")
                                    .setFontStyle(titleStyle)
                                    .build()
                            )
                            .addContent(
                                Row.Builder()
                                    .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                                    .addContent(
                                        Image.Builder()
                                            .setResourceId(moonIconId)
                                            .setWidth(dp(12f))
                                            .setHeight(dp(12f))
                                            .build()
                                    )
                                    .addContent(Box.Builder().setWidth(dp(4f)).build())
                                    .addContent(
                                        LayoutElementBuilders.Text.Builder()
                                            .setText(moonLine1)
                                            .setFontStyle(valueStyle)
                                            .build()
                                    )
                                    .build()
                            )
                            .addContent(
                                LayoutElementBuilders.Text.Builder()
                                    .setText(moonLine2 ?: " ")
                                    .setFontStyle(valueStyle)
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
    }

    /** Arrow with cardinal label underneath (e.g. swell direction). */
    /**
     * 4-point 24h time axis distributed across the full sparkline width.
     */
    private fun barAlignedTimeLabels(
        colors: Colors,
        labels: List<String>
    ): LayoutElement {
        val labelRow = Row.Builder()
            .setWidth(expand())
        for (label in labels) {
            labelRow.addContent(
                Box.Builder()
                    .setWidth(expand())
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(label)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(7f))
                                    .setColor(argb(colors.onSurface))
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
        }
        return labelRow.build()
    }

    private fun filledBar(
        colors: Colors,
        value: Float,
        height: Float,
        sidePaddingDp: Float = 1f,
        isHighlighted: Boolean = false,
        highlightColor: Int? = null
    ): LayoutElement {
        val barColor = if (isHighlighted) {
            highlightColor ?: 0xFFFFFFFF.toInt()
        } else {
            if (value >= 0) colors.primary
            else colors.onSurface
        }

        // expand width + small side padding → bar fills most of its cell
        return Box.Builder()
            .setWidth(expand())
            .setHeight(dp(height.coerceAtLeast(1f)))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(sidePaddingDp))
                            .setEnd(dp(sidePaddingDp))
                            .build()
                    )
                    .build()
            )
            .addContent(
                Box.Builder()
                    .setWidth(expand())
                    .setHeight(dp(height.coerceAtLeast(1f)))
                    .setModifiers(
                        ModifiersBuilders.Modifiers.Builder()
                            .setBackground(
                                ModifiersBuilders.Background.Builder()
                                    .setColor(argb(barColor))
                                    .setCorner(
                                        ModifiersBuilders.Corner.Builder().setRadius(dp(1f)).build()
                                    )
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
    }

    /**
     * Full-width sparkline: equal expand() cells so bars stretch across the panel.
     * Each bar itself also expands within its cell (with side inset).
     */
    private fun barChart(
        colors: Colors,
        values: List<Float>,
        forecastHours: Int = SWELL_FORECAST_HOURS,
        maxBarHeight: Float = 15f,
        isCentered: Boolean = false,
        showTimeAxis: Boolean = false,
        timeLabels: List<String>? = null,
        highlightIndex: Int? = null,
        highlightColor: Int? = null
    ): LayoutElement {
        val column = Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)

        val barRowBox = Box.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)

        val barRow = Row.Builder()
            .setWidth(expand())
            .setVerticalAlignment(
                if (isCentered) LayoutElementBuilders.VERTICAL_ALIGN_CENTER
                else LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM
            )

        val maxAbsVal = values.map { Math.abs(it) }.maxOrNull()?.coerceAtLeast(0.1f) ?: 1f
        val barPaddingDp = if (values.size > 15) 0.5f else 1f

        values.forEachIndexed { index, value ->
            val normalizedHeight = (Math.abs(value) / maxAbsVal) * maxBarHeight
            val isHighlighted = (highlightIndex != null && index == highlightIndex)

            // Equal-width cell so bars are spaced across the full chart width
            val cell = Box.Builder()
                .setWidth(expand())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(
                    if (isCentered) LayoutElementBuilders.VERTICAL_ALIGN_CENTER
                    else LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM
                )

            if (isCentered) {
                val barColumn = Column.Builder()
                    .setWidth(expand())
                    .setHeight(dp(maxBarHeight * 2))

                if (value >= 0) {
                    barColumn.addContent(
                        Box.Builder().setWidth(expand())
                            .setHeight(dp(maxBarHeight - normalizedHeight)).build()
                    )
                    barColumn.addContent(
                        filledBar(colors, value, normalizedHeight, barPaddingDp, isHighlighted, highlightColor)
                    )
                    barColumn.addContent(
                        Box.Builder().setWidth(expand()).setHeight(dp(maxBarHeight)).build()
                    )
                } else {
                    barColumn.addContent(
                        Box.Builder().setWidth(expand()).setHeight(dp(maxBarHeight)).build()
                    )
                    barColumn.addContent(
                        filledBar(colors, value, normalizedHeight, barPaddingDp, isHighlighted, highlightColor)
                    )
                    barColumn.addContent(
                        Box.Builder().setWidth(expand())
                            .setHeight(dp(maxBarHeight - normalizedHeight)).build()
                    )
                }
                cell.addContent(barColumn.build())
            } else {
                val barColumn = Column.Builder()
                    .setWidth(expand())
                    .setHeight(dp(maxBarHeight))
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                barColumn.addContent(
                    Box.Builder()
                        .setWidth(expand())
                        .setHeight(dp((maxBarHeight - normalizedHeight).coerceAtLeast(0f)))
                        .build()
                )
                barColumn.addContent(
                    filledBar(colors, value, normalizedHeight, barPaddingDp, isHighlighted, highlightColor)
                )
                cell.addContent(barColumn.build())
            }

            barRow.addContent(cell.build())
        }

        barRowBox.addContent(barRow.build())

        if (isCentered) {
            barRowBox.addContent(
                Box.Builder()
                    .setWidth(expand())
                    .setHeight(dp(0.5f))
                    .setModifiers(
                        ModifiersBuilders.Modifiers.Builder()
                            .setBackground(
                                ModifiersBuilders.Background.Builder()
                                    .setColor(argb(0x66FFFFFF.toInt()))
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
        }

        column.addContent(barRowBox.build())

        if (showTimeAxis && values.isNotEmpty()) {
            column.addContent(Box.Builder().setHeight(dp(1f)).build())
            val labels = timeLabels ?: listOf("00", "06", "12", "18")
            column.addContent(
                barAlignedTimeLabels(
                    colors = colors,
                    labels = labels
                )
            )
        }

        return column.build()
    }
}
