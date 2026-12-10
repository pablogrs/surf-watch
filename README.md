# Surf Watch (Wear OS Tile)

Surf Watch is a high-density, real-time marine forecast tile and configuration app for Wear OS devices.

## Features

- **Wind Panel**: Real-time wind speed (km/h), cardinal direction indicator with rotated arrow, air temperature, and sea temperature.
- **Swell Panel**: Current swell height (m), swell period (s), swell direction, and 24-hour hourly wave height sparkline.
- **Tide Panel**: 24-hour hourly tide sparkline calibrated to Chart Datum / tidal range, high/low range metrics, active current-hour highlight marker, and high/low tide peak time markers.
- **Sun & Moon Panel**: Sunrise and sunset 24-hour timestamps alongside dynamic 8-phase moon icon and text description.
- **Wear OS Settings**: One-tap GPS acquisition, surf spot presets (Ponzos, Pantín, Doniños, Salinas, Mundaka, Supertubos, etc.), manual coordinate adjustment, and Stormglass API key management.
- **Offline & Fallback Support**: Bundled sample datasets ensuring continuous tile display when offline or API quotas are exhausted.

## Stormglass API & Personal Access Token (PAT)

Surf Watch fetches live, high-resolution marine weather, swell, tide, and astronomy forecasts from the [Stormglass API](https://stormglass.io/).

### Getting an API Key
1. Sign up for an account at [https://stormglass.io/](https://stormglass.io/).
2. Navigate to your dashboard and copy your **Personal Access Token (PAT) / API Key**.
3. Free developer accounts include 10 daily API requests—sufficient for personal daily surf sessions.

### Build Configuration (`local.properties`)
To keep your credentials private and prevent them from ever being committed to version control:

1. Copy `local.properties.example` to `local.properties` (or edit your existing `local.properties`):
   ```properties
   stormglass.apiKey=your_stormglass_api_key_here
   ```
2. Build and install the app. Gradle automatically injects this value into `BuildConfig.STORMGLASS_API_KEY`.
3. Alternatively, you can pass the key as an environment variable during build time:
   ```bash
   export STORMGLASS_API_KEY="your_stormglass_api_key_here"
   ```

> **Offline Fallback Support**: If no API key is provided, Surf Watch automatically falls back to bundled sample forecasts (`weather-sample.json` and `stormglass_sample.json`). The app and Wear OS tile compile, run, and display complete forecast panels out of the box without requiring an active API key.

## In-App Configuration & Settings Storage

Tapping anywhere on the Wear OS surf report tile launches the configuration screen (`SettingsActivity`).

### Configuration Options
- **Surf Spot Presets**: Quick one-tap presets for major European surf breaks (Ponzos, Pantín, Doniños, Campelo, Salinas, Mundaka, Zarautz, Hossegor, Supertubos, Ribeira d'Ilhas).
- **One-Tap GPS**: Uses Google Play Services `FusedLocationProviderClient` to lock your current seaside coordinates directly from the watch.
- **Coordinate Adjuster**: Fine-tune latitude and longitude in increments of ±0.05° to pinpoint any custom surf spot.
- **API Key Status**: Displays whether the build-time key (`local.properties`), custom key, or offline fallback sample data is currently active.

### Storage & Persistence
- **Persistent Settings**: User settings are saved in private Android `SharedPreferences` (`compass_rose_surf_settings`).
  - Held settings include:
    - `key_stormglass_api_key`: Custom API key override (if set; otherwise defaults to `BuildConfig.STORMGLASS_API_KEY`).
    - `key_location_mode`: Current active mode (`PRESET`, `GPS`, or `CUSTOM`).
    - `key_selected_spot_id`: Identifier of the selected preset surf spot.
    - `key_selected_name`: Location display name shown on the tile header.
    - `key_latitude` / `key_longitude`: Geographic coordinates stored with double precision.
- **Forecast Disk Cache**: API responses are cached as local JSON files in the app's internal files directory (`stormglass_weather.json`, `stormglass_astronomy.json`, and `stormglass_tide.json`). These files prevent redundant network requests as long as their forecast timestamps remain valid for the current time.
- **Immediate Tile Refresh**: Whenever any setting is changed, `SettingsManager` clears the cached JSON files and triggers `TileService.getUpdater(context).requestUpdate(...)`, causing Wear OS to immediately reload and redraw the tile with the new coordinates and forecast.
