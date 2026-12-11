package com.seaside.surfwatch

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CompactButton
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.seaside.surfwatch.data.SettingsManager
import com.seaside.surfwatch.data.SurfSpot
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SettingsApp(onFinish = { finish() })
            }
        }
    }
}

enum class SettingsScreen {
    MAIN,
    COORDINATE_ADJUSTER,
    API_KEY_EDITOR
}

@Composable
fun SettingsApp(onFinish: () -> Unit) {
    val context = LocalContext.current
    val settingsManager = remember { SettingsManager(context) }
    var currentScreen by remember { mutableStateOf(SettingsScreen.MAIN) }

    when (currentScreen) {
        SettingsScreen.MAIN -> {
            SettingsMainScreen(
                settingsManager = settingsManager,
                onOpenCoordinateAdjuster = { currentScreen = SettingsScreen.COORDINATE_ADJUSTER },
                onOpenApiKeyEditor = { currentScreen = SettingsScreen.API_KEY_EDITOR },
                onClose = onFinish
            )
        }
        SettingsScreen.COORDINATE_ADJUSTER -> {
            CoordinateAdjusterScreen(
                settingsManager = settingsManager,
                onBack = { currentScreen = SettingsScreen.MAIN }
            )
        }
        SettingsScreen.API_KEY_EDITOR -> {
            ApiKeyEditorScreen(
                settingsManager = settingsManager,
                onBack = { currentScreen = SettingsScreen.MAIN }
            )
        }
    }
}

@Composable
fun SettingsMainScreen(
    settingsManager: SettingsManager,
    onOpenCoordinateAdjuster: () -> Unit,
    onOpenApiKeyEditor: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberScalingLazyListState()

    var activeMode by remember { mutableStateOf(settingsManager.locationMode) }
    var activeSpotId by remember { mutableStateOf(settingsManager.selectedSpotId) }
    var activeName by remember { mutableStateOf(settingsManager.locationName) }
    var activeLat by remember { mutableDoubleStateOf(settingsManager.latitude) }
    var activeLng by remember { mutableDoubleStateOf(settingsManager.longitude) }
    var isLocating by remember { mutableStateOf(false) }

    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }

    fun refreshState() {
        activeMode = settingsManager.locationMode
        activeSpotId = settingsManager.selectedSpotId
        activeName = settingsManager.locationName
        activeLat = settingsManager.latitude
        activeLng = settingsManager.longitude
    }

    fun triggerGpsFetch() {
        isLocating = true
        coroutineScope.launch {
            try {
                val location = withContext(Dispatchers.IO) {
                    val task = fusedLocationClient.getCurrentLocation(
                        Priority.PRIORITY_HIGH_ACCURACY,
                        null
                    )
                    Tasks.await(task, 8, TimeUnit.SECONDS)
                }
                if (location != null && location.latitude != 0.0) {
                    settingsManager.setGpsLocation(location.latitude, location.longitude)
                    refreshState()
                    Toast.makeText(context, "GPS Location Updated!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not acquire GPS fix", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "GPS Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isLocating = false
            }
        }
    }

    val requestLocationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            triggerGpsFetch()
        } else {
            Toast.makeText(context, "Location permission required for GPS", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleGpsClick() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            triggerGpsFetch()
        } else {
            requestLocationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) }
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Title Header
            item {
                Text(
                    text = "SURF SETTINGS",
                    style = MaterialTheme.typography.title3.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colors.primary
                    ),
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                )
            }

            // Current Active Spot Info Card
            item {
                ActiveSpotCard(
                    mode = activeMode,
                    name = activeName,
                    lat = activeLat,
                    lng = activeLng
                )
            }

            // Section: GPS
            item {
                SectionHeader(title = "CURRENT LOCATION")
            }

            item {
                Chip(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    label = {
                        Text(
                            text = if (isLocating) "Acquiring GPS..." else "Use Watch GPS",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    secondaryLabel = {
                        Text(
                            text = if (activeMode == SettingsManager.MODE_GPS) "Currently Active" else "Detect coordinates",
                            color = if (activeMode == SettingsManager.MODE_GPS) MaterialTheme.colors.primary else Color.LightGray
                        )
                    },
                    icon = {
                        Text(text = "📍", fontSize = 16.sp)
                    },
                    colors = if (activeMode == SettingsManager.MODE_GPS) {
                        ChipDefaults.primaryChipColors()
                    } else {
                        ChipDefaults.secondaryChipColors()
                    },
                    onClick = { handleGpsClick() }
                )
            }

            // Section: Preset Marine Spots
            item {
                SectionHeader(title = "PRESET SURF SPOTS")
            }

            items(SettingsManager.PRESET_SPOTS) { spot ->
                val isSelected = activeMode == SettingsManager.MODE_PRESET && activeSpotId == spot.id
                SpotChip(
                    spot = spot,
                    isSelected = isSelected,
                    onClick = {
                        settingsManager.setPresetSpot(spot)
                        refreshState()
                        Toast.makeText(context, "${spot.name} Selected", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            // Section: Manual Coordinates
            item {
                SectionHeader(title = "CUSTOM COORDINATES")
            }

            item {
                Chip(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    label = { Text("Adjust Coordinates") },
                    secondaryLabel = {
                        Text(
                            text = String.format(java.util.Locale.US, "%.3f, %.3f", activeLat, activeLng),
                            color = if (activeMode == SettingsManager.MODE_CUSTOM) MaterialTheme.colors.primary else Color.LightGray
                        )
                    },
                    icon = { Text(text = "🧭", fontSize = 16.sp) },
                    colors = if (activeMode == SettingsManager.MODE_CUSTOM) {
                        ChipDefaults.primaryChipColors()
                    } else {
                        ChipDefaults.secondaryChipColors()
                    },
                    onClick = onOpenCoordinateAdjuster
                )
            }

            // Section: Stormglass API Key
            item {
                SectionHeader(title = "STORMGLASS API")
            }

            item {
                val isDefault = settingsManager.isDefaultApiKey
                Chip(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    label = { Text("API Key Settings") },
                    secondaryLabel = {
                        Text(
                            text = if (isDefault) "Default Key (Active)" else "Custom Key",
                            color = if (isDefault) Color.LightGray else MaterialTheme.colors.primary
                        )
                    },
                    icon = { Text(text = "🔑", fontSize = 16.sp) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onOpenApiKeyEditor
                )
            }

            // Refresh & Close Actions
            item {
                SectionHeader(title = "ACTIONS")
            }

            item {
                CompactChip(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    label = { Text("Force Refresh Tile", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = {
                        settingsManager.onSettingsChanged()
                        Toast.makeText(context, "Tile Cache Cleared & Refreshed", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            item {
                CompactChip(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    label = { Text("Close", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    colors = ChipDefaults.primaryChipColors(),
                    onClick = onClose
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun ActiveSpotCard(
    mode: String,
    name: String,
    lat: Double,
    lng: Double
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(
                color = Color(0xFF1E2630),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
            )
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(Color(0xFF4CAF50), shape = androidx.compose.foundation.shape.CircleShape)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "ACTIVE: $name",
                    style = MaterialTheme.typography.caption1.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 11.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = String.format(java.util.Locale.US, "%.3f°N, %.3f°W  [%s]", lat, -lng, mode),
                style = MaterialTheme.typography.caption2.copy(
                    color = MaterialTheme.colors.primary,
                    fontSize = 9.sp
                )
            )
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.caption3.copy(
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFAAAAAA)
        ),
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}

@Composable
fun SpotChip(
    spot: SurfSpot,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Chip(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        label = {
            Text(
                text = spot.name,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        secondaryLabel = {
            Text(
                text = spot.region,
                fontSize = 9.sp,
                color = if (isSelected) MaterialTheme.colors.primary else Color.LightGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        icon = {
            Text(text = if (isSelected) "✓" else "🌊", fontSize = 14.sp)
        },
        colors = if (isSelected) {
            ChipDefaults.primaryChipColors()
        } else {
            ChipDefaults.secondaryChipColors()
        },
        onClick = onClick
    )
}

@Composable
fun CoordinateAdjusterScreen(
    settingsManager: SettingsManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var lat by remember { mutableDoubleStateOf(settingsManager.latitude) }
    var lng by remember { mutableDoubleStateOf(settingsManager.longitude) }

    Scaffold(
        timeText = { TimeText() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "COORDINATES",
                style = MaterialTheme.typography.title3.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colors.primary
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Latitude Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CompactButton(
                    onClick = { lat -= 0.05 },
                    colors = ButtonDefaults.secondaryButtonColors()
                ) { Text("-", fontSize = 14.sp) }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LAT", fontSize = 8.sp, color = Color.Gray)
                    Text(
                        text = String.format(java.util.Locale.US, "%.3f°", lat),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                CompactButton(
                    onClick = { lat += 0.05 },
                    colors = ButtonDefaults.secondaryButtonColors()
                ) { Text("+", fontSize = 14.sp) }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Longitude Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CompactButton(
                    onClick = { lng -= 0.05 },
                    colors = ButtonDefaults.secondaryButtonColors()
                ) { Text("-", fontSize = 14.sp) }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LNG", fontSize = 8.sp, color = Color.Gray)
                    Text(
                        text = String.format(java.util.Locale.US, "%.3f°", lng),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                CompactButton(
                    onClick = { lng += 0.05 },
                    colors = ButtonDefaults.secondaryButtonColors()
                ) { Text("+", fontSize = 14.sp) }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Save & Back Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                CompactChip(
                    label = { Text("Save") },
                    colors = ChipDefaults.primaryChipColors(),
                    onClick = {
                        settingsManager.setCustomCoordinates(lat, lng, "Custom Spot")
                        Toast.makeText(context, "Coordinates Saved & Tile Updated", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                )
                CompactChip(
                    label = { Text("Cancel") },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onBack
                )
            }
        }
    }
}

@Composable
fun ApiKeyEditorScreen(
    settingsManager: SettingsManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(settingsManager.isDefaultApiKey) }

    Scaffold(
        timeText = { TimeText() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "API KEY CONFIG",
                style = MaterialTheme.typography.title3.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colors.primary
                )
            )

            Spacer(modifier = Modifier.height(6.dp))

            val statusText = when {
                !isDefault -> "Using Custom API Key"
                settingsManager.apiKey.isNotBlank() -> "Using Build Key (local.properties)"
                else -> "No Key (Offline Fallback Active)"
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.caption2.copy(fontSize = 10.sp),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (!isDefault) {
                CompactChip(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    label = { Text("Reset to Default Key", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = {
                        settingsManager.resetApiKey()
                        isDefault = true
                        Toast.makeText(context, "Reset to Default Key", Toast.LENGTH_SHORT).show()
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            CompactChip(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                label = { Text("Done", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                colors = ChipDefaults.primaryChipColors(),
                onClick = onBack
            )
        }
    }
}
