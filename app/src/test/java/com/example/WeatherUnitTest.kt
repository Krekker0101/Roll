package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.roll.core.GameLocation
import com.example.roll.core.QualityProfile
import com.example.roll.render.WeatherSystem
import com.example.roll.render.WeatherType
import com.example.roll.systems.SaveManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeatherUnitTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("roll_game_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun weatherType_mapsExpectedLocations() {
        assertEquals(WeatherType.DUST_STORM, WeatherType.forLocation(GameLocation.DESERT_DUNES))
        assertEquals(WeatherType.RAIN, WeatherType.forLocation(GameLocation.NIGHT_CITY))
        assertEquals(WeatherType.SNOW_DRIFT, WeatherType.forLocation(GameLocation.PAMIR_TAJIKISTAN))
        assertEquals(WeatherType.MIST, WeatherType.forLocation(GameLocation.NORDIC_MIST))
        assertEquals(WeatherType.QUARRY_DUST, WeatherType.forLocation(GameLocation.GOLDEN_QUARRY))
        assertEquals(WeatherType.DRIZZLE, WeatherType.forLocation(GameLocation.ALPINE_OBSIDIAN))
        assertEquals(WeatherType.NONE, WeatherType.forLocation(GameLocation.STUDIO_CONCRETE))
    }

    @Test
    fun qualityProfiles_scaleParticleCountsCleanly() {
        val weather = WeatherSystem()
        weather.configureFor(WeatherType.RAIN, QualityProfile.HIGH)
        val highCount = weather.activeCount
        weather.configureFor(WeatherType.RAIN, QualityProfile.MEDIUM)
        val medCount = weather.activeCount
        weather.configureFor(WeatherType.RAIN, QualityProfile.LOW)
        val lowCount = weather.activeCount

        assertTrue(highCount > medCount)
        assertTrue(medCount > lowCount)
        assertTrue(lowCount > 0)
    }

    @Test
    fun toggleOff_smoothlyFadesWeatherToInvisible() {
        val weather = WeatherSystem()
        repeat(30) {
            weather.update(
                dt = 0.03f,
                location = GameLocation.NIGHT_CITY,
                quality = QualityProfile.HIGH,
                enabled = true,
                ballX = 0f,
                ballY = 0.4f,
                ballZ = 0f,
                trackYaw = 0f,
                forwardSpeed = 8f,
            )
        }
        assertTrue(weather.isVisible())
        assertEquals(1f, weather.intensity, 0.01f)

        // Toggle off -> fades out smoothly over ~0.35s
        repeat(20) {
            weather.update(
                dt = 0.03f,
                location = GameLocation.NIGHT_CITY,
                quality = QualityProfile.HIGH,
                enabled = false,
                ballX = 0f,
                ballY = 0.4f,
                ballZ = 0f,
                trackYaw = 0f,
                forwardSpeed = 8f,
            )
        }
        assertFalse(weather.isVisible())
        assertEquals(0f, weather.intensity, 0.001f)
    }

    @Test
    fun desertDustStorm_keepsAllParticlesWrappedInsideVolume() {
        val weather = WeatherSystem()
        repeat(60) {
            weather.update(
                dt = 0.04f,
                location = GameLocation.DESERT_DUNES,
                quality = QualityProfile.HIGH,
                enabled = true,
                ballX = 12f,
                ballY = 0.5f,
                ballZ = 40f,
                trackYaw = 0.4f,
                forwardSpeed = 16f,
            )
        }
        assertEquals(WeatherType.DUST_STORM, weather.activeType)
        assertTrue(weather.isVisible())
        for (i in 0 until weather.activeCount) {
            assertTrue("lx out of bounds: ${weather.lx[i]}", weather.lx[i] in -12.6f..12.6f)
            assertTrue("ly out of bounds: ${weather.ly[i]}", weather.ly[i] in -0.4f..6.3f)
            assertTrue("lz out of bounds: ${weather.lz[i]}", weather.lz[i] in -3.6f..26.1f)
        }
    }

    @Test
    fun studioConcrete_remainsClearEvenWhenWeatherEnabled() {
        val weather = WeatherSystem()
        repeat(20) {
            weather.update(
                dt = 0.03f,
                location = GameLocation.STUDIO_CONCRETE,
                quality = QualityProfile.HIGH,
                enabled = true,
                ballX = 0f,
                ballY = 0.4f,
                ballZ = 0f,
                trackYaw = 0f,
                forwardSpeed = 5f,
            )
        }
        assertEquals(0, weather.activeCount)
        assertFalse(weather.isVisible())
    }

    @Test
    fun saveManager_persistsWeatherToggle() {
        val saveManager = SaveManager(context)
        assertTrue(saveManager.weatherEnabled)

        saveManager.weatherEnabled = false
        val reloaded = SaveManager(context)
        assertFalse(reloaded.weatherEnabled)

        reloaded.weatherEnabled = true
        assertTrue(SaveManager(context).weatherEnabled)
    }
}
