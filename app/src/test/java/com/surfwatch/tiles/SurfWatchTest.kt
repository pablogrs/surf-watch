package com.seaside.surfwatch

import com.seaside.surfwatch.data.SettingsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfWatchTest {

    @Test
    fun testDefaultApiKeyConfigured() {
        assertNotNull(SettingsManager.DEFAULT_API_KEY)
    }

    @Test
    fun testPresetSpots() {
        val spots = SettingsManager.PRESET_SPOTS
        assertTrue(spots.isNotEmpty())
        val ponzos = spots.firstOrNull { it.id == "ponzos" }
        assertEquals("Ponzos", ponzos?.name)
        assertEquals(43.555, ponzos?.lat ?: 0.0, 0.001)
        assertEquals(-8.269, ponzos?.lng ?: 0.0, 0.001)
    }

    @Test
    fun testCardinalDirections() {
        val directions = arrayOf(
            "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
        )
        fun getCardinal(degrees: Float): String {
            val index = ((degrees + 11.25) / 22.5).toInt() % 16
            return directions[index]
        }

        assertEquals("N", getCardinal(0f))
        assertEquals("NE", getCardinal(45f))
        assertEquals("E", getCardinal(90f))
        assertEquals("SSE", getCardinal(164.69f))
        assertEquals("S", getCardinal(180f))
        assertEquals("W", getCardinal(270f))
        assertEquals("NW", getCardinal(315f))
    }
}
